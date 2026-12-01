package org.example.sourcecodeanalyser.service;

import org.example.sourcecodeanalyser.analyzer.frontend.ModuleAnalyzer.RootHint;
import org.example.sourcecodeanalyser.model.FileDiscoveryResult;
import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionInfo;
import org.springframework.stereotype.Service;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Collects configuration evidence for frontend module roots: Client Extension directories,
 * {@code package.json} (including declared entry points), and Gradle / bnd project files.
 */
@Service
public class FrontendModuleHintService {

    private static final List<String> ENTRY_KEYS = List.of("main", "module", "source", "browser");

    public List<RootHint> collect(Path repositoryRoot,
                                  FileDiscoveryResult fileDiscovery,
                                  List<ClientExtensionInfo> extensions) {

        Map<String, List<String>> evidence = new LinkedHashMap<>();
        Map<String, List<String>> entries = new LinkedHashMap<>();

        for (ClientExtensionInfo extension : extensions) {
            if (extension.getExtensionPath() != null) {
                add(evidence, relativeDir(repositoryRoot, extension.getExtensionPath()), "client-extension.yaml");
            }
        }

        for (Map.Entry<String, List<Path>> category : fileDiscovery.getCategorizedFiles().entrySet()) {
            for (Path file : category.getValue()) {

                String name = file.getFileName().toString();
                String dir = relativeDir(repositoryRoot, file.getParent());

                if ("JSON".equals(category.getKey()) && name.equals("package.json")) {
                    add(evidence, dir, "package.json");
                    entries.computeIfAbsent(dir, key -> new ArrayList<>()).addAll(declaredEntries(file));
                } else if (("GRADLE".equals(category.getKey()) || "GRADLE_KOTLIN".equals(category.getKey()))
                        && name.startsWith("build.gradle")) {
                    add(evidence, dir, "build.gradle");
                } else if ("BND".equals(category.getKey()) && name.equals("bnd.bnd")) {
                    add(evidence, dir, "bnd.bnd");
                }
            }
        }

        List<RootHint> hints = new ArrayList<>();
        evidence.forEach((dir, sources) -> hints.add(new RootHint(
                dir, String.join(", ", sources), entries.getOrDefault(dir, List.of()))));
        return hints;
    }

    private void add(Map<String, List<String>> evidence, String dir, String source) {
        List<String> sources = evidence.computeIfAbsent(dir, key -> new ArrayList<>());
        if (!sources.contains(source)) {
            sources.add(source);
        }
    }

    private String relativeDir(Path root, Path dir) {
        String relative = root.toAbsolutePath().normalize()
                .relativize(dir.toAbsolutePath().normalize()).toString().replace('\\', '/');
        return relative;
    }

    /** Entry points declared by package.json; unreadable or unusual files simply yield no declared entry. */
    @SuppressWarnings("unchecked")
    List<String> declaredEntries(Path packageJson) {
        List<String> entries = new ArrayList<>();
        try {
            // JSON is a subset of YAML, so the YAML parser already on the classpath reads package.json.
            Object parsed = new Yaml().load(Files.readString(packageJson, StandardCharsets.UTF_8));
            if (parsed instanceof Map<?, ?> map) {
                for (String key : ENTRY_KEYS) {
                    if (map.get(key) instanceof String value && !value.isBlank()) {
                        entries.add(value);
                    }
                }
                Object exports = map.get("exports");
                if (exports instanceof String value) {
                    entries.add(value);
                } else if (exports instanceof Map<?, ?> exportMap) {
                    Object root = exportMap.get(".");
                    if (root instanceof String value) {
                        entries.add(value);
                    } else if (root instanceof Map<?, ?> conditions) {
                        for (String condition : List.of("import", "default", "require")) {
                            if (conditions.get(condition) instanceof String value) {
                                entries.add(value);
                            }
                        }
                    }
                }
            }
        } catch (IOException | RuntimeException exception) {
            // not parseable: no declared entry points
        }
        return entries;
    }
}
