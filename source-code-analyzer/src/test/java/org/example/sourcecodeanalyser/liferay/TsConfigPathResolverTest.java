package org.example.sourcecodeanalyser.liferay;

import org.example.sourcecodeanalyser.analyzer.frontend.ModuleAnalyzer;
import org.example.sourcecodeanalyser.analyzer.frontend.TsConfigPathResolver;
import org.example.sourcecodeanalyser.analyzer.frontend.TsConfigPathResolver.PathConfig;
import org.example.sourcecodeanalyser.model.clientextension.FrontendFileAnalysis;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis.ImportInfo;
import org.example.sourcecodeanalyser.model.frontend.ModuleAnalysis;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TsConfigPathResolverTest {

    private static Map<String, Map<String, Object>> files(Object... pairs) {
        Map<String, Map<String, Object>> files = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            @SuppressWarnings("unchecked")
            Map<String, Object> config = (Map<String, Object>) pairs[i + 1];
            files.put((String) pairs[i], config);
        }
        return files;
    }

    @Test
    void pathsAreRelativeToBaseUrlAndTheNearestConfigWins() {
        Map<String, Map<String, Object>> files = files(
                "client-extensions/app/tsconfig.json", Map.of("compilerOptions", Map.of(
                        "baseUrl", "src",
                        "paths", Map.of("@/*", List.of("*"), "@components/*", List.of("components/*")))));

        PathConfig config = TsConfigPathResolver.load("client-extensions/app/tsconfig.json", files::get);

        assertEquals("client-extensions/app", config.dir());
        assertEquals("client-extensions/app/src", config.baseDir());
        assertEquals("client-extensions/app/src", config.pathsBase());

        List<String> candidates = TsConfigPathResolver.candidates(List.of(config),
                "client-extensions/app/src/pages/Home.tsx", "@components/Button");
        assertEquals("client-extensions/app/src/components/Button", candidates.get(0));
        // plain baseUrl import
        assertTrue(candidates.contains("client-extensions/app/src/@components/Button"));
        // file outside the config folder is not affected
        assertTrue(TsConfigPathResolver.candidates(List.of(config), "other/x.ts", "@/a").isEmpty());
        // relative imports are never aliases
        assertTrue(TsConfigPathResolver.candidates(List.of(config),
                "client-extensions/app/src/a.ts", "./b").isEmpty());
    }

    @Test
    void pathsWithoutBaseUrlAreRelativeToTheConfigAndExtendsIsFollowed() {
        Map<String, Map<String, Object>> files = files(
                "app/tsconfig.base.json", Map.of("compilerOptions", Map.of(
                        "paths", Map.of("~/*", List.of("./lib/*")))),
                "app/tsconfig.json", Map.of("extends", "./tsconfig.base"));

        PathConfig config = TsConfigPathResolver.load("app/tsconfig.json", files::get);

        assertNull(config.baseDir());
        assertEquals("app", config.pathsBase());
        assertEquals(List.of("app/lib/util"),
                TsConfigPathResolver.candidates(List.of(config), "app/src/a.ts", "~/util"));
    }

    @Test
    void theLongestPatternWinsAndAnExactAliasMatches() {
        Map<String, Map<String, Object>> files = files(
                "tsconfig.json", Map.of("compilerOptions", Map.of("paths", Map.of(
                        "@app/*", List.of("src/app/*"),
                        "@app/shared/*", List.of("src/shared/*"),
                        "config", List.of("src/config/index")))));

        PathConfig config = TsConfigPathResolver.load("tsconfig.json", files::get);

        assertEquals(List.of("src/shared/x"), TsConfigPathResolver.candidates(List.of(config), "a.ts", "@app/shared/x"));
        assertEquals(List.of("src/app/y"), TsConfigPathResolver.candidates(List.of(config), "a.ts", "@app/y"));
        assertEquals(List.of("src/config/index"), TsConfigPathResolver.candidates(List.of(config), "a.ts", "config"));
    }

    @Test
    void aMissingConfigGivesNull() {
        assertNull(TsConfigPathResolver.load("nope.json", path -> null));
    }

    // ---------------------------------------------------------------- through ModuleAnalyzer

    private static FrontendFileAnalysis file(String path, String... imports) {
        List<ImportInfo> list = java.util.Arrays.stream(imports).map(i -> new ImportInfo(i, List.of(), false)).toList();
        return new FrontendFileAnalysis(path, true, null, new ImportExportAnalysis(list, List.of()), null, null);
    }

    @Test
    void anAliasedImportBecomesAnInternalRelationship() {
        List<ModuleAnalyzer.SourceSet> sets = List.of(new ModuleAnalyzer.SourceSet("client-extensions/app", List.of(
                file("src/pages/Home.tsx", "@/components/Button", "react"),
                file("src/components/Button.tsx"))));
        List<ModuleAnalyzer.RootHint> hints = List.of(
                new ModuleAnalyzer.RootHint("client-extensions/app", "package.json", List.of()));
        PathConfig config = new PathConfig("client-extensions/app", "client-extensions/app/src",
                Map.of("@/*", List.of("*")), "client-extensions/app/src");

        ModuleAnalyzer analyzer = new ModuleAnalyzer();
        ModuleAnalysis without = analyzer.analyze(sets, hints).get(0);
        ModuleAnalysis with = analyzer.analyze(sets, hints, List.of(config)).get(0);

        assertTrue(without.unresolvedImports().contains("@/components/Button"));
        assertTrue(with.unresolvedImports() == null || !with.unresolvedImports().contains("@/components/Button"));
        assertTrue(with.relationships().stream().anyMatch(r ->
                r.type().equals("IMPORTS")
                        && r.from().endsWith("Home.tsx") && r.to().endsWith("Button.tsx")));
    }
}
