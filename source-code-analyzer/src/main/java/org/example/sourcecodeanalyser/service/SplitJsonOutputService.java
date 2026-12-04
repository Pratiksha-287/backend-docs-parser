package org.example.sourcecodeanalyser.service;

import org.example.sourcecodeanalyser.config.SplitJsonProperties;
import org.example.sourcecodeanalyser.model.RepositoryAnalysisResult;
import org.example.sourcecodeanalyser.model.SplitJsonDocument;
import org.example.sourcecodeanalyser.model.SplitJsonDocument.Reference;
import org.example.sourcecodeanalyser.service.AnalysisPartitioner.Group;
import org.example.sourcecodeanalyser.service.AnalysisPartitioner.Part;
import org.example.sourcecodeanalyser.service.AnalysisPartitioner.Partition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Split-output mode: validates the configured groups, partitions the one complete analysis result and publishes
 * the main file and one detailed file per group. Does not run any analysis.
 */
@Service
public class SplitJsonOutputService {

    private static final Logger log = LoggerFactory.getLogger(SplitJsonOutputService.class);
    private static final Pattern FILE_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*\\.json");

    private final SplitJsonProperties properties;
    private final AnalysisPartitioner partitioner;
    private final SplitJsonWriter writer;

    public SplitJsonOutputService(SplitJsonProperties properties, AnalysisPartitioner partitioner,
                                  SplitJsonWriter writer) {
        this.properties = properties;
        this.partitioner = partitioner;
        this.writer = writer;
    }

    public boolean isEnabled() {
        return properties.isEnabled();
    }

    /**
     * Writes the split output for an already complete analysis result and returns the main document.
     */
    public SplitJsonDocument generate(RepositoryAnalysisResult full) {
        Path root = full.getFileDiscovery().getRepositoryPath();
        String mainFile = properties.getMainOutputFile();
        if (mainFile == null || !FILE_NAME.matcher(mainFile).matches()) {
            throw new IllegalStateException("analyzer.output.split-json.main-output-file is not a valid .json file name: "
                    + mainFile);
        }
        List<Group> groups = new ArrayList<>(resolveGroups(root, mainFile));
        int resolvedGroupCount = groups.size();

        while (true) {
            Partition partition = partitioner.partition(full, groups);
            List<Reference> references = new ArrayList<>();
            Map<String, byte[]> details = new LinkedHashMap<>();
            Group failed = null;
            for (Part part : partition.parts()) {
                Group group = part.group();
                Reference reference = new Reference(group.name(), group.outputFile(), group.outputFile(), group.paths(),
                        group.description(), part.summary(),
                        part.result().getFileDiscovery().getFileCountsByType());
                try {
                    details.put(group.outputFile(),
                            writer.serialize(SplitJsonDocument.detail(part.result(), reference, mainFile)));
                    references.add(reference);
                } catch (IllegalStateException exception) {
                    log.error("Detailed JSON for group '{}' could not be generated; its analysis stays in {}",
                            group.name(), mainFile, exception);
                    failed = group;
                    break;
                }
            }
            if (failed != null) {
                groups.remove(failed); // retry: that group's content falls back into the main file, nothing is lost
                continue;
            }
            SplitJsonDocument main = SplitJsonDocument.main(
                    // Only trim the overview when every group got its own file; otherwise the main file is the
                    // only place that still holds the complete analysis and must stay untouched.
                    !references.isEmpty() && groups.size() == resolvedGroupCount
                            ? overview(partition.main()) : partition.main(),
                    references);
            try {
                writer.publish(Path.of(properties.getOutputDirectory()), mainFile, writer.serialize(main), details);
            } catch (IOException exception) {
                throw new UncheckedIOException("Could not write the split JSON output to "
                        + properties.getOutputDirectory(), exception);
            }
            references.forEach(reference -> log.info("Generated {} for group '{}' (source folders {})",
                    reference.outputFile(), reference.groupName(), reference.sourceFolders()));
            log.info("Generated {} with {} detailed reference(s)", mainFile, references.size());
            return main;
        }
    }

    /**
     * The main file is the repository overview. Its leftover Java (tools/), Gradle and configuration sections are
     * supporting files, so they are not written there; they stay in the complete analysis and in the detail files
     * of the folders they belong to. fileDiscovery (all file-type counts, including JAVA, GRADLE and BND) is kept.
     */
    private RepositoryAnalysisResult overview(RepositoryAnalysisResult main) {
        return new RepositoryAnalysisResult(
                main.getRepositoryInfo(),
                main.getFileDiscovery(),
                null,
                null,
                main.getFrontendAnalysis(),
                null,
                main.getModules(),
                main.getClientExtensions(),
                List.of(),
                main.getModuleAnalysis(),
                main.getFragmentHierarchy()).withLiferayAssets(main.getLiferayAssets());
    }

    /** Applies the validation rules; invalid groups or paths are skipped with a warning, never fatal. */
    List<Group> resolveGroups(Path root, String mainFile) {
        List<Group> result = new ArrayList<>();
        Set<String> names = new HashSet<>();
        Set<String> files = new HashSet<>(Set.of(mainFile.toLowerCase(Locale.ROOT)));
        Set<String> claimedPaths = new HashSet<>();
        List<SplitJsonProperties.Group> configured = properties.getGroups();
        for (int i = 0; i < configured.size(); i++) {
            SplitJsonProperties.Group group = configured.get(i);
            String name = group == null || group.getName() == null ? "" : group.getName().trim();
            if (name.isEmpty()) {
                log.warn("Split JSON group #{} has no name and is skipped", i + 1);
                continue;
            }
            if (!names.add(name.toLowerCase(Locale.ROOT))) {
                log.warn("Split JSON group '{}' is defined more than once; the later definition is skipped", name);
                continue;
            }
            String file = group.getOutputFile() == null || group.getOutputFile().isBlank()
                    ? name + "-analysis.json" : group.getOutputFile().trim();
            if (!FILE_NAME.matcher(file).matches()) {
                log.warn("Split JSON group '{}' is skipped: '{}' is not a valid output file name "
                        + "(plain name ending in .json, no directories)", name, file);
                continue;
            }
            if (!files.add(file.toLowerCase(Locale.ROOT))) {
                log.warn("Split JSON group '{}' is skipped: output file '{}' is already used by another group or by "
                        + "the main file", name, file);
                continue;
            }
            Set<String> paths = new LinkedHashSet<>();
            for (String raw : group.getPaths()) {
                String path = validPath(root, raw, name);
                if (path == null) {
                    continue;
                }
                if (!claimedPaths.add(path)) {
                    log.warn("Split JSON group '{}': path '{}' is already selected by an earlier group and is ignored",
                            name, path);
                    continue;
                }
                paths.add(path);
            }
            if (paths.isEmpty()) {
                log.warn("Split JSON group '{}' has no valid path; no file is generated for it", name);
                continue;
            }
            String description = group.getDescription() == null || group.getDescription().isBlank()
                    ? "Detailed analysis of " + String.join(", ", paths) : group.getDescription().trim();
            result.add(new Group(name, file, description, List.copyOf(paths)));
        }
        if (result.isEmpty()) {
            log.info("Split JSON mode without usable groups: the main file keeps the complete analysis");
        }
        return result;
    }

    private String validPath(Path root, String raw, String group) {
        if (raw == null || raw.isBlank()) {
            log.warn("Split JSON group '{}': blank path ignored", group);
            return null;
        }
        try {
            Path configured = Path.of(raw.trim());
            if (configured.isAbsolute()) {
                log.warn("Split JSON group '{}': path '{}' must be relative to the repository root", group, raw);
                return null;
            }
            Path normalized = configured.normalize();
            String relative = normalized.toString().replace('\\', '/');
            if (relative.isEmpty() || relative.equals(".")) {
                log.warn("Split JSON group '{}': path '{}' is the whole repository; select its folders instead",
                        group, raw);
                return null;
            }
            Path resolved = root.resolve(normalized).normalize();
            if (relative.equals("..") || relative.startsWith("../") || !resolved.startsWith(root)) {
                log.warn("Split JSON group '{}': path '{}' is outside the repository", group, raw);
                return null;
            }
            if (!Files.exists(resolved)) {
                log.warn("Split JSON group '{}': path '{}' does not exist in the repository and is ignored", group, raw);
                return null;
            }
            if (!resolved.toRealPath().startsWith(root.toRealPath())) {
                log.warn("Split JSON group '{}': path '{}' resolves outside the repository", group, raw);
                return null;
            }
            return relative;
        } catch (InvalidPathException | IOException exception) {
            log.warn("Split JSON group '{}': path '{}' is invalid ({})", group, raw, exception.getMessage());
            return null;
        }
    }
}
