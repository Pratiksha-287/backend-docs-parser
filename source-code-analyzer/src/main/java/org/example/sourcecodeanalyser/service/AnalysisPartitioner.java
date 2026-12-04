
package org.example.sourcecodeanalyser.service;

import org.example.sourcecodeanalyser.model.FileDiscoveryResult;
import org.example.sourcecodeanalyser.model.JavaAnalysisResult;
import org.example.sourcecodeanalyser.model.JavaClassInfo;
import org.example.sourcecodeanalyser.model.RepositoryAnalysisResult;
import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionAnalysis;
import org.example.sourcecodeanalyser.model.clientextension.FrontendFileAnalysis;
import org.example.sourcecodeanalyser.model.compact.CompactJavaAnalysis;
import org.example.sourcecodeanalyser.model.compact.CompactJavaClass;
import org.example.sourcecodeanalyser.model.configuration.ConfigurationFileAnalysis;
import org.example.sourcecodeanalyser.model.frontend.FragmentHierarchy;
import org.example.sourcecodeanalyser.model.liferay.JspFileAnalysis;
import org.example.sourcecodeanalyser.model.liferay.LanguageFileAnalysis;
import org.example.sourcecodeanalyser.model.liferay.LiferayAssets;
import org.example.sourcecodeanalyser.model.liferay.RestApiAnalysis;
import org.example.sourcecodeanalyser.model.liferay.ServiceBuilderAnalysis;
import org.example.sourcecodeanalyser.model.frontend.ModuleAnalysis;
import org.example.sourcecodeanalyser.model.module.GradleAnalysisResult;
import org.example.sourcecodeanalyser.model.module.GradleInfo;
import org.example.sourcecodeanalyser.model.module.ModuleInfo;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Splits an already complete RepositoryAnalysisResult by folder.
 * No scanning or analysis is performed again.
 *
 * Every analysis item is matched through its repository-relative path.
 * An item belongs to the group with the longest configured path that
 * equals it or contains it.
 */
@Component
public class AnalysisPartitioner {

    /**
     * A configured group with validated, normalized repository-relative paths.
     */
    public record Group(
            String name,
            String outputFile,
            String description,
            List<String> paths) {
    }

    public record Part(
            Group group,
            RepositoryAnalysisResult result,
            Map<String, Integer> summary) {
    }

    /**
     * Parts only contains groups that received something.
     */
    public record Partition(
            RepositoryAnalysisResult main,
            List<Part> parts) {
    }

    private record Rule(String path, int group) {
    }

    public Partition partition(RepositoryAnalysisResult full, List<Group> groups) {

        List<Rule> rules = new ArrayList<>();

        for (int i = 0; i < groups.size(); i++) {
            for (String path : groups.get(i).paths()) {
                rules.add(new Rule(path, i));
            }
        }

        rules.sort(
                Comparator.comparingInt((Rule rule) -> rule.path().length())
                        .reversed()
        );

        int mainIndex = groups.size();
        int buckets = mainIndex + 1;

        Function<String, Integer> owner = path -> {
            String normalized = normalize(path);

            for (Rule rule : rules) {
                if (normalized.equals(rule.path())
                        || normalized.startsWith(rule.path() + "/")) {
                    return rule.group();
                }
            }

            return mainIndex;
        };

        List<List<CompactJavaClass>> compactClasses =
                split(compactClasses(full), buckets,
                        c -> path(c.fileMetadata() == null
                                ? null
                                : c.fileMetadata().getRelativePath()),
                        owner);

        List<List<JavaClassInfo>> rawClasses =
                split(rawClasses(full), buckets,
                        c -> path(c.getFileMetadata() == null
                                ? null
                                : c.getFileMetadata().getRelativePath()),
                        owner);

        List<List<FrontendFileAnalysis>> frontend =
                split(full.getFrontendAnalysis(), buckets,
                        FrontendFileAnalysis::filePath,
                        owner);

        List<List<ModuleInfo>> modules =
                split(full.getModules(), buckets,
                        m -> path(m.getModulePath()),
                        owner);

        List<List<ClientExtensionAnalysis>> extensions =
                split(full.getClientExtensions(), buckets,
                        e -> full.getClientExtensionPaths().get(e),
                        owner);

        List<List<ConfigurationFileAnalysis>> configs =
                split(full.getConfigurationFiles(), buckets,
                        ConfigurationFileAnalysis::getFilePath,
                        owner);

        List<List<ModuleAnalysis>> moduleAnalysis =
                split(full.getModuleAnalysis(), buckets,
                        ModuleAnalysis::modulePath,
                        owner);

        // Each fragment collection goes to the output file that owns its folder,
        // so the tree is not repeated in every file.
        List<List<FragmentHierarchy>> fragmentHierarchy =
                split(full.getFragmentHierarchy(), buckets,
                        FragmentHierarchy::path,
                        owner);

        // Liferay specific files (service.xml, REST Builder, language bundles, JSPs) follow their folder.
        LiferayAssets assets = full.getLiferayAssets();
        List<List<ServiceBuilderAnalysis>> serviceBuilder = split(
                assets == null ? null : assets.serviceBuilder(), buckets, a -> a.filePath(), owner);
        List<List<RestApiAnalysis>> restApis = split(
                assets == null ? null : assets.restApis(), buckets, a -> a.filePath(), owner);
        List<List<LanguageFileAnalysis>> languageBundles = split(
                assets == null ? null : assets.languageBundles(), buckets, a -> a.filePath(), owner);
        List<List<JspFileAnalysis>> jspFiles = split(
                assets == null ? null : assets.jspFiles(), buckets, a -> a.filePath(), owner);

        GradleAnalysisResult gradle = full.getGradleAnalysis();

        List<List<GradleInfo>> workspaceGradle =
                split(
                        gradle == null
                                ? List.of()
                                : gradle.getWorkspaceGradleFiles(),
                        buckets,
                        g -> path(g.getBuildFilePath()),
                        owner
                );

        List<List<GradleInfo>> moduleGradle =
                split(
                        gradle == null
                                ? List.of()
                                : gradle.getModuleGradleFiles(),
                        buckets,
                        g -> path(g.getBuildFilePath()),
                        owner
                );

        List<FileDiscoveryResult> discovery =
                splitFiles(full.getFileDiscovery(), buckets, owner);

        int totalJavaFiles = full.getJavaAnalysis() == null
                ? 0
                : full.getJavaAnalysis().getTotalJavaFiles();

        int[] javaFiles = new int[buckets];
        int assignedJavaFiles = 0;

        for (int b = 0; b < mainIndex; b++) {
            javaFiles[b] = distinctFiles(
                    compactClasses.get(b),
                    rawClasses.get(b)
            );

            assignedJavaFiles += javaFiles[b];
        }

        javaFiles[mainIndex] =
                Math.max(0, totalJavaFiles - assignedJavaFiles);

        List<Part> parts = new ArrayList<>();

        for (int b = 0; b < mainIndex; b++) {

            Map<String, Integer> summary = new LinkedHashMap<>();

            // Keep the summary focused on architectural components.
            if (!modules.get(b).isEmpty()) {
                summary.put("totalModules", modules.get(b).size());

                // Explicit zero distinguishes none found from not measured.
                summary.put("osgiModules", countOsgiModules(modules.get(b)));
            }

            summary.put("clientExtensions", extensions.get(b).size());
            summary.put("frontendModules", moduleAnalysis.get(b).size());
            summary.put("frontendFiles", frontend.get(b).size());
            summary.put("serviceBuilderFiles", serviceBuilder.get(b).size());
            summary.put("restApiFiles", restApis.get(b).size());
            summary.put("languageBundles", languageBundles.get(b).size());
            summary.put("jspFiles", jspFiles.get(b).size());
            summary.put("fragmentCollections", fragmentHierarchy.get(b).size());

            summary.values().removeIf(count -> count == 0);

            if (summary.isEmpty()
                    && discovery.get(b).getTotalFiles() == 0) {
                continue;
            }

            RepositoryAnalysisResult partResult = build(
                    full,
                    discovery.get(b),
                    javaFiles[b],
                    compactClasses.get(b),
                    rawClasses.get(b),
                    frontend.get(b),
                    workspaceGradle.get(b),
                    moduleGradle.get(b),
                    gradle != null,
                    modules.get(b),
                    extensions.get(b),
                    configs.get(b),
                    moduleAnalysis.get(b),
                    fragmentHierarchy.get(b),
                    false
            ).withLiferayAssets(LiferayAssets.of(
                    serviceBuilder.get(b), restApis.get(b), languageBundles.get(b), jspFiles.get(b)));

            parts.add(new Part(
                    groups.get(b),
                    partResult,
                    summary
            ));
        }

        RepositoryAnalysisResult main = build(
                full,
                full.getFileDiscovery(),
                javaFiles[mainIndex],
                compactClasses.get(mainIndex),
                rawClasses.get(mainIndex),
                frontend.get(mainIndex),
                workspaceGradle.get(mainIndex),
                moduleGradle.get(mainIndex),
                gradle != null,
                modules.get(mainIndex),
                extensions.get(mainIndex),
                configs.get(mainIndex),
                moduleAnalysis.get(mainIndex),
                fragmentHierarchy.get(mainIndex),
                true
        ).withLiferayAssets(LiferayAssets.of(
                serviceBuilder.get(mainIndex), restApis.get(mainIndex), languageBundles.get(mainIndex),
                jspFiles.get(mainIndex)));

        return new Partition(main, parts);
    }

    /**
     * Builds a partitioned RepositoryAnalysisResult.
     *
     * IMPORTANT:
     * fragmentHierarchy holds only the collections that belong to this output.
     */
    private RepositoryAnalysisResult build(
            RepositoryAnalysisResult full,
            FileDiscoveryResult discovery,
            int javaFiles,
            List<CompactJavaClass> compact,
            List<JavaClassInfo> raw,
            List<FrontendFileAnalysis> frontend,
            List<GradleInfo> workspaceGradle,
            List<GradleInfo> moduleGradle,
            boolean hadGradle,
            List<ModuleInfo> modules,
            List<ClientExtensionAnalysis> extensions,
            List<ConfigurationFileAnalysis> configs,
            List<ModuleAnalysis> moduleAnalysis,
            List<FragmentHierarchy> fragmentHierarchy,
            boolean isMain) {

        CompactJavaAnalysis fullCompact = full.getCompactJavaAnalysis();

        boolean hasJava = isMain
                ? fullCompact != null
                : !compact.isEmpty();

        boolean hasGradle = hadGradle
                && (isMain
                || !workspaceGradle.isEmpty()
                || !moduleGradle.isEmpty());

        return new RepositoryAnalysisResult(
                full.getRepositoryInfo(),
                discovery,
                full.getJavaAnalysis() == null
                        ? null
                        : new JavaAnalysisResult(javaFiles, raw),
                hasJava
                        ? new CompactJavaAnalysis(
                                javaFiles,
                                compact,
                                compact.size()
                        )
                        : null,
                frontend,
                hasGradle
                        ? new GradleAnalysisResult(
                                workspaceGradle,
                                moduleGradle
                        )
                        : null,
                modules,
                extensions,
                configs,
                moduleAnalysis,
                fragmentHierarchy
        ).withClientExtensionPaths(Map.of());
    }

    private static List<CompactJavaClass> compactClasses(
            RepositoryAnalysisResult full) {

        CompactJavaAnalysis java = full.getCompactJavaAnalysis();

        return java == null || java.classes() == null
                ? List.of()
                : java.classes();
    }

    private static List<JavaClassInfo> rawClasses(
            RepositoryAnalysisResult full) {

        JavaAnalysisResult java = full.getJavaAnalysis();

        return java == null || java.getClasses() == null
                ? List.of()
                : java.getClasses();
    }

    private static int countOsgiModules(List<ModuleInfo> modules) {

        return (int) modules.stream()
                .filter(module -> module.getBndFile() != null)
                .count();
    }

    private static int distinctFiles(
            List<CompactJavaClass> compact,
            List<JavaClassInfo> raw) {

        Set<String> files = new HashSet<>();

        compact.forEach(c ->
                files.add(path(
                        c.fileMetadata() == null
                                ? null
                                : c.fileMetadata().getRelativePath()
                ))
        );

        raw.forEach(c ->
                files.add(path(
                        c.getFileMetadata() == null
                                ? null
                                : c.getFileMetadata().getRelativePath()
                ))
        );

        return files.size();
    }

    /**
     * Distributes items into buckets, preserving their original order.
     */
    private static <T> List<List<T>> split(
            List<T> items,
            int buckets,
            Function<T, String> pathOf,
            Function<String, Integer> owner) {

        List<List<T>> result = new ArrayList<>();

        for (int i = 0; i < buckets; i++) {
            result.add(new ArrayList<>());
        }

        for (T item : items == null ? List.<T>of() : items) {
            result.get(owner.apply(pathOf.apply(item))).add(item);
        }

        return result;
    }

    /**
     * Creates per-bucket file inventories.
     */
    private static List<FileDiscoveryResult> splitFiles(
            FileDiscoveryResult discovery,
            int buckets,
            Function<String, Integer> owner) {

        List<Map<String, List<Path>>> maps = new ArrayList<>();

        for (int i = 0; i < buckets; i++) {
            maps.add(new LinkedHashMap<>());
        }

        Path root = discovery.getRepositoryPath();

        discovery.getCategorizedFiles().forEach((type, files) -> {
            for (Path file : files) {

                String relative = path(
                        root.relativize(
                                file.toAbsolutePath().normalize()
                        )
                );

                maps.get(owner.apply(relative))
                        .computeIfAbsent(type, t -> new ArrayList<>())
                        .add(file);
            }
        });

        List<FileDiscoveryResult> results = new ArrayList<>();

        for (Map<String, List<Path>> map : maps) {
            results.add(new FileDiscoveryResult(root, map));
        }

        return results;
    }

    private static String path(Path path) {
        return path == null ? "" : path(path.toString());
    }

    private static String path(String path) {
        return normalize(path);
    }

    static String normalize(String path) {

        if (path == null) {
            return "";
        }

        String normalized = path.replace('\\', '/');

        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }

        while (normalized.endsWith("/")) {
            normalized = normalized.substring(
                    0,
                    normalized.length() - 1
            );
        }

        return normalized.equals(".") ? "" : normalized;
    }
}
