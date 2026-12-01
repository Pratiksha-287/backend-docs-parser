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
 * Splits an already complete {@link RepositoryAnalysisResult} by folder. Pure: nothing is scanned or analyzed again,
 * the existing section objects are moved, never copied or modified.
 *
 * <p>Every analysis item is matched through the repository-relative path it already carries (Java class:
 * {@code fileMetadata.relativePath}; Gradle: {@code buildFilePath}; module: {@code modulePath}; frontend file and
 * configuration file: {@code filePath}; client extension: its directory, see
 * {@link RepositoryAnalysisResult#getClientExtensionPaths()}; frontend module: {@code modulePath}). An item belongs
 * to the group with the <b>longest</b> configured path that equals it or contains it, so overlapping selections are
 * deterministic (modules/employee beats modules) and every item has exactly one output location. Items that match no
 * group stay in the main result, as does everything repository-wide (repository info, whole-repository file counts,
 * the workspace Gradle file unless it is selected).</p>
 */
@Component
public class AnalysisPartitioner {

    /** A configured group with validated, normalized repository-relative paths. */
    public record Group(String name, String outputFile, String description, List<String> paths) {
    }

    public record Part(Group group, RepositoryAnalysisResult result, Map<String, Integer> summary) {
    }

    /** {@code parts} only holds groups that received something; the others are left out entirely. */
    public record Partition(RepositoryAnalysisResult main, List<Part> parts) {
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
        rules.sort(Comparator.comparingInt((Rule r) -> r.path().length()).reversed());
        int mainIndex = groups.size();
        int buckets = mainIndex + 1;

        Function<String, Integer> owner = path -> {
            String normalized = normalize(path);
            for (Rule rule : rules) {
                if (normalized.equals(rule.path()) || normalized.startsWith(rule.path() + "/")) {
                    return rule.group();
                }
            }
            return mainIndex;
        };

        List<List<CompactJavaClass>> compactClasses = split(compactClasses(full), buckets,
                c -> path(c.fileMetadata() == null ? null : c.fileMetadata().getRelativePath()), owner);
        List<List<JavaClassInfo>> rawClasses = split(rawClasses(full), buckets,
                c -> path(c.getFileMetadata() == null ? null : c.getFileMetadata().getRelativePath()), owner);
        List<List<FrontendFileAnalysis>> frontend = split(full.getFrontendAnalysis(), buckets,
                f -> f.filePath(), owner);
        List<List<ModuleInfo>> modules = split(full.getModules(), buckets,
                m -> path(m.getModulePath()), owner);
        List<List<ClientExtensionAnalysis>> extensions = split(full.getClientExtensions(), buckets,
                e -> full.getClientExtensionPaths().get(e), owner);
        List<List<ConfigurationFileAnalysis>> configs = split(full.getConfigurationFiles(), buckets,
                c -> c.getFilePath(), owner);
        List<List<ModuleAnalysis>> moduleAnalysis = split(full.getModuleAnalysis(), buckets,
                m -> m.modulePath(), owner);
        GradleAnalysisResult gradle = full.getGradleAnalysis();
        List<List<GradleInfo>> workspaceGradle = split(gradle == null ? List.of() : gradle.getWorkspaceGradleFiles(),
                buckets, g -> path(g.getBuildFilePath()), owner);
        List<List<GradleInfo>> moduleGradle = split(gradle == null ? List.of() : gradle.getModuleGradleFiles(),
                buckets, g -> path(g.getBuildFilePath()), owner);
        List<FileDiscoveryResult> discovery = splitFiles(full.getFileDiscovery(), buckets, owner);

        int totalJavaFiles = full.getJavaAnalysis() == null ? 0 : full.getJavaAnalysis().getTotalJavaFiles();
        int[] javaFiles = new int[buckets];
        int assignedJavaFiles = 0;
        for (int b = 0; b < mainIndex; b++) {
            javaFiles[b] = distinctFiles(compactClasses.get(b), rawClasses.get(b));
            assignedJavaFiles += javaFiles[b];
        }
        javaFiles[mainIndex] = Math.max(0, totalJavaFiles - assignedJavaFiles);

        List<Part> parts = new ArrayList<>();
        for (int b = 0; b < mainIndex; b++) {
            Map<String, Integer> summary = new LinkedHashMap<>();
            summary.put("javaClasses", compactClasses.get(b).size());
            summary.put("modules", modules.get(b).size());
            summary.put("gradleBuildFiles", workspaceGradle.get(b).size() + moduleGradle.get(b).size());
            summary.put("clientExtensions", extensions.get(b).size());
            summary.put("frontendFiles", frontend.get(b).size());
            summary.put("frontendModules", moduleAnalysis.get(b).size());
            summary.put("configurationFiles", configs.get(b).size());
            summary.values().removeIf(count -> count == 0);
            if (summary.isEmpty() && discovery.get(b).getTotalFiles() == 0) {
                continue; // nothing in this group: no empty file, no reference
            }
            parts.add(new Part(groups.get(b), build(full, discovery.get(b), javaFiles[b], compactClasses.get(b),
                    rawClasses.get(b), frontend.get(b), workspaceGradle.get(b), moduleGradle.get(b),
                    gradle != null, modules.get(b), extensions.get(b), configs.get(b), moduleAnalysis.get(b), false),
                    summary));
        }

        RepositoryAnalysisResult main = build(full, full.getFileDiscovery(), javaFiles[mainIndex],
                compactClasses.get(mainIndex), rawClasses.get(mainIndex), frontend.get(mainIndex),
                workspaceGradle.get(mainIndex), moduleGradle.get(mainIndex), gradle != null, modules.get(mainIndex),
                extensions.get(mainIndex), configs.get(mainIndex), moduleAnalysis.get(mainIndex), true);
        return new Partition(main, parts);
    }

    private RepositoryAnalysisResult build(
            RepositoryAnalysisResult full, FileDiscoveryResult discovery, int javaFiles,
            List<CompactJavaClass> compact, List<JavaClassInfo> raw, List<FrontendFileAnalysis> frontend,
            List<GradleInfo> workspaceGradle, List<GradleInfo> moduleGradle, boolean hadGradle,
            List<ModuleInfo> modules, List<ClientExtensionAnalysis> extensions,
            List<ConfigurationFileAnalysis> configs, List<ModuleAnalysis> moduleAnalysis, boolean isMain) {

        CompactJavaAnalysis fullCompact = full.getCompactJavaAnalysis();
        boolean hasJava = isMain ? fullCompact != null : !compact.isEmpty();
        boolean hasGradle = hadGradle && (isMain || !workspaceGradle.isEmpty() || !moduleGradle.isEmpty());
        return new RepositoryAnalysisResult(
                full.getRepositoryInfo(),
                discovery,
                full.getJavaAnalysis() == null ? null : new JavaAnalysisResult(javaFiles, raw),
                hasJava ? new CompactJavaAnalysis(javaFiles, compact, compact.size()) : null,
                frontend,
                hasGradle ? new GradleAnalysisResult(workspaceGradle, moduleGradle) : null,
                modules, extensions, configs, moduleAnalysis
        ).withClientExtensionPaths(Map.of());
    }

    private static List<CompactJavaClass> compactClasses(RepositoryAnalysisResult full) {
        CompactJavaAnalysis java = full.getCompactJavaAnalysis();
        return java == null || java.classes() == null ? List.of() : java.classes();
    }

    private static List<JavaClassInfo> rawClasses(RepositoryAnalysisResult full) {
        JavaAnalysisResult java = full.getJavaAnalysis();
        return java == null || java.getClasses() == null ? List.of() : java.getClasses();
    }

    private static int distinctFiles(List<CompactJavaClass> compact, List<JavaClassInfo> raw) {
        Set<String> files = new HashSet<>();
        compact.forEach(c -> files.add(path(c.fileMetadata() == null ? null : c.fileMetadata().getRelativePath())));
        raw.forEach(c -> files.add(path(c.getFileMetadata() == null ? null : c.getFileMetadata().getRelativePath())));
        return files.size();
    }

    /** Distributes items into buckets, keeping the original order inside each bucket. */
    private static <T> List<List<T>> split(List<T> items, int buckets, Function<T, String> pathOf,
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

    /** Per-bucket file inventory; the main bucket is rebuilt separately by the caller with the whole inventory. */
    private static List<FileDiscoveryResult> splitFiles(FileDiscoveryResult discovery, int buckets,
                                                        Function<String, Integer> owner) {
        List<Map<String, List<Path>>> maps = new ArrayList<>();
        for (int i = 0; i < buckets; i++) {
            maps.add(new LinkedHashMap<>());
        }
        Path root = discovery.getRepositoryPath();
        discovery.getCategorizedFiles().forEach((type, files) -> {
            for (Path file : files) {
                String relative = path(root.relativize(file.toAbsolutePath().normalize()));
                maps.get(owner.apply(relative)).computeIfAbsent(type, t -> new ArrayList<>()).add(file);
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
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized.equals(".") ? "" : normalized;
    }
}
