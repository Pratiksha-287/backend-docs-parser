package org.example.sourcecodeanalyser.service;

import org.example.sourcecodeanalyser.config.SplitJsonProperties;
import org.example.sourcecodeanalyser.model.FileAnalysisMetadata;
import org.example.sourcecodeanalyser.model.FileDiscoveryResult;
import org.example.sourcecodeanalyser.model.JavaAnalysisResult;
import org.example.sourcecodeanalyser.model.JavaClassInfo;
import org.example.sourcecodeanalyser.model.RepositoryAnalysisResult;
import org.example.sourcecodeanalyser.model.SplitJsonDocument;
import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionAnalysis;
import org.example.sourcecodeanalyser.model.clientextension.FrontendFileAnalysis;
import org.example.sourcecodeanalyser.model.common.RepositoryInfo;
import org.example.sourcecodeanalyser.model.configuration.ConfigurationFileAnalysis;
import org.example.sourcecodeanalyser.model.frontend.ModuleAnalysis;
import org.example.sourcecodeanalyser.model.module.GradleAnalysisResult;
import org.example.sourcecodeanalyser.model.module.GradleInfo;
import org.example.sourcecodeanalyser.model.module.ModuleInfo;
import org.example.sourcecodeanalyser.service.AnalysisPartitioner.Group;
import org.example.sourcecodeanalyser.service.AnalysisPartitioner.Partition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** No Spring context: the split works on an already built result, so a hand-built one is enough. */
class SplitJsonOutputTest {

    @TempDir
    Path temp;

    Path repo;
    RepositoryAnalysisResult full;
    final AnalysisPartitioner partitioner = new AnalysisPartitioner();

    @BeforeEach
    void buildRepository() throws IOException {
        repo = temp.resolve("repo").toAbsolutePath().normalize();
        String[] folders = {"modules/employee", "modules/user", "modules/payment", "client-extensions/dashboard",
                "client-extensions/theme-css", "fragments/home", "themes/t", "configs"};
        for (String folder : folders) {
            Files.createDirectories(repo.resolve(folder));
        }
        Map<String, List<Path>> files = new LinkedHashMap<>();
        for (String file : List.of("modules/employee/E.java", "modules/user/U.java", "modules/payment/P.java",
                "modules/employee/build.gradle", "build.gradle")) {
            files.computeIfAbsent(file.endsWith(".java") ? "JAVA" : "GRADLE", k -> new ArrayList<>()).add(repo.resolve(file));
        }
        files.put("JAVASCRIPT", List.of(repo.resolve("fragments/home/h.js"), repo.resolve("client-extensions/dashboard/index.js")));
        files.put("CSS", List.of(repo.resolve("themes/t/x.css")));
        files.put("PROPERTIES", List.of(repo.resolve("configs/portal.properties"), repo.resolve("gradle.properties")));

        List<JavaClassInfo> classes = List.of(javaClass("Employee", "modules/employee/E.java"),
                javaClass("User", "modules/user/U.java"), javaClass("Payment", "modules/payment/P.java"));
        List<ModuleInfo> modules = List.of(
                new ModuleInfo("employee", Path.of("modules", "employee"),
                        Path.of("modules", "employee", "build.gradle"), Path.of("modules", "employee", "bnd.bnd")),
                module("user"), module("payment"));
        GradleAnalysisResult gradle = new GradleAnalysisResult(List.of(gradle("build.gradle")),
                List.of(gradle("modules/employee/build.gradle")));
        ClientExtensionAnalysis dashboard = new ClientExtensionAnalysis("dashboard", List.of(), List.of(),
                List.of(new FrontendFileAnalysis("index.js", true, null, null, null, null)));
        ClientExtensionAnalysis themeCss = new ClientExtensionAnalysis("theme-css", List.of(), List.of(), List.of());

        full = new RepositoryAnalysisResult(
                new RepositoryInfo("sample", Path.of("."), Path.of("modules"), Path.of("client-extensions"),
                        Path.of("configs"), Path.of("themes"), null, true),
                new FileDiscoveryResult(repo, files),
                new JavaAnalysisResult(3, classes),
                List.of(new FrontendFileAnalysis("fragments/home/h.js", true, null, null, null, null)),
                gradle, modules, List.of(dashboard, themeCss),
                List.of(new ConfigurationFileAnalysis("configs/portal.properties", "PROPERTIES", List.of()),
                        new ConfigurationFileAnalysis("gradle.properties", "PROPERTIES", List.of())),
                List.of(frontendModule("fragments/home"), frontendModule("client-extensions/dashboard")))
                .withClientExtensionPaths(Map.of(dashboard, "client-extensions/dashboard",
                        themeCss, "client-extensions/theme-css"));
    }

    @Test
    void everyItemHasExactlyOneOutputLocation() {
        Partition partition = partitioner.partition(full, List.of(group("modules", "modules"),
                group("client-extensions", "client-extensions"), group("fragments", "fragments")));

        assertEquals(3, partition.parts().size());
        List<RepositoryAnalysisResult> all = new ArrayList<>(partition.parts().stream().map(p -> p.result()).toList());
        all.add(partition.main());

        assertSameItems(full.getModules(), all.stream().flatMap(r -> r.getModules().stream()).toList());
        assertSameItems(full.getClientExtensions(), all.stream().flatMap(r -> r.getClientExtensions().stream()).toList());
        assertSameItems(full.getFrontendAnalysis(), all.stream().flatMap(r -> r.getFrontendAnalysis().stream()).toList());
        assertSameItems(full.getConfigurationFiles(), all.stream().flatMap(r -> r.getConfigurationFiles().stream()).toList());
        assertSameItems(full.getModuleAnalysis(), all.stream().flatMap(r -> r.getModuleAnalysis().stream()).toList());
        assertSameItems(full.getJavaAnalysis().getClasses(), all.stream().flatMap(r -> r.getJavaAnalysis().getClasses().stream()).toList());
        assertSameItems(full.getCompactJavaAnalysis().classes(), all.stream()
                .flatMap(r -> r.getCompactJavaAnalysis() == null ? java.util.stream.Stream.empty() : r.getCompactJavaAnalysis().classes().stream()).toList());
        assertSameItems(full.getGradleAnalysis().getModuleGradleFiles(), all.stream()
                .flatMap(r -> r.getGradleAnalysis() == null ? java.util.stream.Stream.empty() : r.getGradleAnalysis().getModuleGradleFiles().stream()).toList());
        assertEquals(3, all.stream().mapToInt(r -> r.getJavaAnalysis().getTotalJavaFiles()).sum());

        // stays in main: the root Gradle file and the configuration files of the unselected folders (configs, root)
        assertEquals(1, partition.main().getGradleAnalysis().getWorkspaceGradleFiles().size());
        assertEquals(0, partition.main().getGradleAnalysis().getModuleGradleFiles().size());
        assertEquals(List.of("configs/portal.properties", "gradle.properties"),
                partition.main().getConfigurationFiles().stream().map(c -> c.getFilePath()).toList());
        assertEquals(0, partition.main().getModules().size());
        // repository-wide counts stay complete in main
        assertEquals(full.getFileDiscovery().getFileCountsByType(), partition.main().getFileDiscovery().getFileCountsByType());
    }

    @Test
    void architectureSummaryCountsModulesAndOsgiCandidatesWithoutFileInventoryNoise() {
        Partition partition = partitioner.partition(full, List.of(group("modules", "modules")));

        Map<String, Integer> summary = partition.parts().get(0).summary();
        assertEquals(3, summary.get("totalModules"));
        assertEquals(1, summary.get("osgiModules"));
        assertFalse(summary.containsKey("javaClasses"));
        assertFalse(summary.containsKey("gradleBuildFiles"));
        assertFalse(summary.containsKey("configurationFiles"));
    }

    @Test
    void individualSubfoldersAndMostSpecificPathWins() {
        Partition selected = partitioner.partition(full, List.of(group("selected", "modules/employee", "modules/payment")));
        assertEquals(2, selected.parts().get(0).result().getModules().size());
        assertEquals(List.of("user"), selected.main().getModules().stream().map(m -> m.getModuleName()).toList());

        Partition overlapping = partitioner.partition(full, List.of(group("all", "modules"), group("one", "modules/employee")));
        assertEquals(List.of("employee"), overlapping.parts().get(1).result().getModules().stream().map(m -> m.getModuleName()).toList());
        assertEquals(2, overlapping.parts().get(0).result().getModules().size());
    }

    @Test
    void groupWithoutContentProducesNoPart() {
        Partition partition = partitioner.partition(full, List.of(group("wars", "wars"), group("modules", "modules")));
        assertEquals(List.of("modules"), partition.parts().stream().map(p -> p.group().name()).toList());
    }

    @Test
    void noGroupsKeepsEverythingInMain() {
        Partition partition = partitioner.partition(full, List.of());
        assertTrue(partition.parts().isEmpty());
        assertEquals(3, partition.main().getModules().size());
        assertEquals(2, partition.main().getClientExtensions().size());
        assertEquals(3, partition.main().getJavaAnalysis().getTotalJavaFiles());
    }

    @Test
    void invalidConfigurationIsSkippedWithoutFailing() {
        SplitJsonProperties properties = new SplitJsonProperties();
        properties.setGroups(List.of(
                propertiesGroup("", "a.json", "modules"),
                propertiesGroup("ok", "ok.json", "modules", "missing-folder", "../outside", "/abs/path", "."),
                propertiesGroup("dupFile", "ok.json", "fragments"),
                propertiesGroup("badFile", "../x.json", "fragments"),
                propertiesGroup("sameMain", "repository-analysis.json", "fragments"),
                propertiesGroup("again", "again.json", "modules"),
                propertiesGroup("good", "good.json", "fragments")));
        List<Group> groups = new SplitJsonOutputService(properties, partitioner, null)
                .resolveGroups(repo, "repository-analysis.json");

        assertEquals(List.of("ok", "good"), groups.stream().map(Group::name).toList());
        assertEquals(List.of("modules"), groups.get(0).paths());
    }

    @Test
    void writesMainAndDetailFilesAndRemovesStaleOnes() throws IOException {
        Path out = temp.resolve("output");
        Path unrelated = Files.createDirectories(out).resolve("keep-me.json");
        Files.writeString(unrelated, "{}");
        SplitJsonProperties properties = new SplitJsonProperties();
        properties.setEnabled(true);
        properties.setOutputDirectory(out.toString());
        SplitJsonOutputService service = new SplitJsonOutputService(properties, partitioner,
                new SplitJsonWriter(JsonMapper.builder().build()));

        properties.setGroups(List.of(propertiesGroup("modules", "modules-analysis.json", "modules"),
                propertiesGroup("fragments", "fragments-analysis.json", "fragments"),
                propertiesGroup("missing", "missing-analysis.json", "does-not-exist")));
        SplitJsonDocument main = service.generate(full);
        assertEquals(List.of("modules", "fragments"), main.getDetailedAnalysisReferences().stream().map(r -> r.groupName()).toList());
        assertTrue(Files.exists(out.resolve("modules-analysis.json")));
        assertTrue(Files.exists(out.resolve("fragments-analysis.json")));
        assertFalse(Files.exists(out.resolve("missing-analysis.json")));

        String mainJson = Files.readString(out.resolve("repository-analysis.json"));
        assertTrue(mainJson.contains("\"relativePath\" : \"modules-analysis.json\""));
        assertFalse(mainJson.contains("\"className\" : \"Employee\""), "detail must not be repeated in main");
        // overview file: repository-wide summary and no leftover supporting sections (fileDiscovery keeps all types)
        assertTrue(mainJson.contains("\"repositorySummary\""), "main must carry the repository-wide summary");
        assertTrue(mainJson.contains("\"totalFiles\" :"), "repositorySummary must include totalFiles");
        assertFalse(mainJson.contains("\"javaAnalysis\""), "main must not carry leftover Java analysis");
        assertFalse(mainJson.contains("\"gradleAnalysis\""), "main must not carry leftover Gradle analysis");
        assertFalse(mainJson.contains("\"configurationFiles\""), "main must not carry leftover config files");
        assertTrue(Files.readString(out.resolve("modules-analysis.json")).contains("\"className\" : \"Employee\""));
        for (String file : List.of("repository-analysis.json", "modules-analysis.json", "fragments-analysis.json")) {
            String json = Files.readString(out.resolve(file));
            assertFalse(json.contains("file:/"), file + " contains an absolute path");
            assertFalse(json.contains(temp.toString()), file + " contains a local path");
        }

        // second run with other groups: the old fragments file must not survive, unrelated files stay
        properties.setGroups(List.of(propertiesGroup("modules", "modules-analysis.json", "modules")));
        service.generate(full);
        assertFalse(Files.exists(out.resolve("fragments-analysis.json")));
        assertTrue(Files.exists(unrelated));
        assertFalse(Files.readString(out.resolve("repository-analysis.json")).contains("fragments-analysis.json"));
        try (var leftovers = Files.list(out)) {
            assertTrue(leftovers.noneMatch(p -> p.getFileName().toString().endsWith(".tmp")));
        }
    }

    // ---- helpers

    private static <T> void assertSameItems(List<T> expected, List<T> actual) {
        assertEquals(expected.size(), actual.size(), "item lost or duplicated");
        IdentityHashMap<T, Boolean> seen = new IdentityHashMap<>();
        actual.forEach(item -> assertTrue(seen.put(item, true) == null, "item written twice"));
        expected.forEach(item -> assertTrue(seen.containsKey(item), "item lost"));
    }

    private static Group group(String name, String... paths) {
        return new Group(name, name + "-analysis.json", "d", List.of(paths));
    }

    private static SplitJsonProperties.Group propertiesGroup(String name, String file, String... paths) {
        SplitJsonProperties.Group group = new SplitJsonProperties.Group();
        group.setName(name);
        group.setOutputFile(file);
        group.setPaths(List.of(paths));
        return group;
    }

    private static JavaClassInfo javaClass(String name, String path) {
        return new JavaClassInfo("p", name, "CLASS", List.of(), new FileAnalysisMetadata(name + ".java", path, "JAVA"),
                List.of(), List.of(), List.of(), null, List.of(), List.of(), List.of(), List.of(), null);
    }

    private static ModuleInfo module(String name) {
        return new ModuleInfo(name, Path.of("modules", name), Path.of("modules", name, "build.gradle"), null);
    }

    private static GradleInfo gradle(String file) {
        return new GradleInfo("m", Path.of(file), null, List.of(), List.of(), List.of());
    }

    private static ModuleAnalysis frontendModule(String path) {
        return new ModuleAnalysis(path, "package.json", List.of(), List.of("a.js"), Map.of(), List.of(), List.of(),
                List.of(), List.of());
    }
}
