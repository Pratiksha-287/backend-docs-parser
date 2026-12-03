
package org.example.sourcecodeanalyser.frontend;

import org.example.sourcecodeanalyser.analyzer.frontend.FunctionAnalyzer;
import org.example.sourcecodeanalyser.analyzer.frontend.FunctionIndex;
import org.example.sourcecodeanalyser.analyzer.frontend.ImportExportAnalyzer;
import org.example.sourcecodeanalyser.analyzer.frontend.ModuleAnalyzer;
import org.example.sourcecodeanalyser.analyzer.frontend.ModuleAnalyzer.RootHint;
import org.example.sourcecodeanalyser.analyzer.frontend.ModuleAnalyzer.SourceSet;
import org.example.sourcecodeanalyser.analyzer.frontend.ReactAnalyzer;
import org.example.sourcecodeanalyser.model.clientextension.FrontendFileAnalysis;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis.ExportInfo;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis.ImportInfo;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis.ImportSpecifierInfo;
import org.example.sourcecodeanalyser.model.frontend.ModuleAnalysis;
import org.example.sourcecodeanalyser.model.frontend.ModuleAnalysis.Relationship;
import org.example.sourcecodeanalyser.model.frontend.ReactAnalysis;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleAnalyzerTest {

    private static final Path FIXTURE =
            Path.of("src/test/resources/fixtures/customer-management");

    // ================================================================
    // Real multi-file module tests
    // ================================================================

    private List<FrontendFileAnalysis> analyzeFixture() throws IOException {

        List<Path> files;

        try (Stream<Path> walk = Files.walk(FIXTURE)) {
            files = walk
                    .filter(p -> p.toString().matches(".*\\.(jsx?|tsx?)$"))
                    .sorted()
                    .toList();
        }

        ImportExportAnalyzer importExport = new ImportExportAnalyzer();
        FunctionAnalyzer functions = new FunctionAnalyzer();
        ReactAnalyzer react = new ReactAnalyzer(importExport);

        List<FrontendFileAnalysis> result = new ArrayList<>();

        for (Path file : files) {

            var output = FrontendTestSupport.parse(
                    Files.readString(file),
                    file.getFileName().toString()
            );

            FunctionIndex index = functions.index(output);

            ReactAnalysis reactAnalysis = react.analyze(output, index);

            result.add(
                    new FrontendFileAnalysis(
                            FIXTURE.relativize(file).toString().replace('\\', '/'),
                            true,
                            null,
                            importExport.analyze(output),
                            functions.analyze(index),
                            reactAnalysis
                    )
            );
        }

        return result;
    }

    private static List<String> edges(ModuleAnalysis module, String type) {

        return module.relationships()
                .stream()
                .filter(r -> r.type().equals(type))
                .map(r -> r.from() + " -> " + r.to())
                .collect(Collectors.toList());
    }

    @Test
    void multiFileModuleProducesArchitectureRelationships() throws IOException {

        List<ModuleAnalysis> modules = new ModuleAnalyzer().analyze(
                List.of(
                        new SourceSet("customer-management", analyzeFixture())
                ),
                List.of(
                        new RootHint(
                                "customer-management",
                                "package.json",
                                List.of("src/index.jsx")
                        )
                )
        );

        assertEquals(1, modules.size());

        ModuleAnalysis m = modules.get(0);

        assertEquals("customer-management", m.modulePath());
        assertEquals("package.json", m.rootEvidence());
        assertEquals(11, m.files().size());

        // ------------------------------------------------------------
        // File paths must be repository-relative.
        // ------------------------------------------------------------

        assertTrue(
                m.files().contains(
                        "customer-management/src/index.jsx"
                )
        );

        assertTrue(
                m.files().contains(
                        "customer-management/src/App.jsx"
                )
        );

        // ------------------------------------------------------------
        // Entry point: declared in package.json AND mounted.
        // ------------------------------------------------------------

        assertEquals(1, m.entryPoints().size());

        assertEquals(
                "customer-management/src/index.jsx",
                m.entryPoints().get(0).file()
        );

        assertTrue(
                m.entryPoints().get(0).evidence()
                        .contains("declared in package.json")
        );

        assertTrue(
                m.entryPoints().get(0).evidence()
                        .contains("react-root <App>")
        );

        // ------------------------------------------------------------
        // Internal imports and external dependencies are separated.
        // ------------------------------------------------------------

        assertEquals(
                List.of("axios", "react", "react-dom"),
                m.externalDependencies()
        );

        List<String> imports = edges(m, "IMPORTS");

        assertTrue(
                imports.contains(
                        "customer-management/src/components/CustomerList.jsx"
                                + " -> customer-management/src/hooks/useCustomers.js"
                )
        );

        assertTrue(
                imports.contains(
                        "customer-management/src/hooks/useCustomers.js"
                                + " -> customer-management/src/services/CustomerService.js"
                )
        );

        assertTrue(
                imports.contains(
                        "customer-management/src/index.jsx"
                                + " -> customer-management/src/App.jsx"
                )
        );

        assertFalse(
                imports.stream().anyMatch(e -> e.contains("react")),
                "react is external, not an edge"
        );

        // ------------------------------------------------------------
        // Function-level relationships:
        // component -> hook -> service -> API.
        // ------------------------------------------------------------

        assertTrue(
                edges(m, "CALLS").contains(
                        "customer-management/src/hooks/useCustomers.js#useCustomers.load"
                                + " -> customer-management/src/services/CustomerService.js#getCustomers"
                )
        );

        assertTrue(
                edges(m, "CALLS").contains(
                        "customer-management/src/components/CustomerForm.jsx#CustomerForm.handleSubmit"
                                + " -> customer-management/src/utils/validation.js#validateForm"
                )
        );

        assertTrue(
                edges(m, "CALLS").contains(
                        "customer-management/src/components/CustomerForm.jsx#CustomerForm.handleSubmit"
                                + " -> customer-management/src/services/CustomerService.js#createCustomer"
                )
        );

        assertTrue(
                edges(m, "RENDERS").contains(
                        "customer-management/src/components/CustomerList.jsx#CustomerList"
                                + " -> customer-management/src/components/CustomerRow.jsx#CustomerRow"
                ),
                "default-exported memo component is resolved through its local name"
        );

        // ------------------------------------------------------------
        // API/service communication flow.
        // ------------------------------------------------------------

        assertTrue(
                m.apiEndpoints().stream().anyMatch(
                        e -> e.function().equals(
                                "customer-management/src/services/CustomerService.js#createCustomer"
                        )
                                && e.method().equals("POST")
                                && e.endpoint().equals("/o/customers")
                )
        );

        // ------------------------------------------------------------
        // Responsibilities derived from evidence.
        // ------------------------------------------------------------

        assertEquals(
                List.of("component", "hook", "context"),
                m.roles().get(
                        "customer-management/src/context/CustomerContext.jsx"
                )
        );

        assertEquals(
                List.of("api"),
                m.roles().get(
                        "customer-management/src/services/CustomerService.js"
                )
        );

        assertNull(
                m.roles().get(
                        "customer-management/src/utils/validation.js"
                ),
                "no evidence, so no role is invented"
        );
    }

    @Test
    void nothingIsAnEntryPointJustBecauseItIsCalledIndexOrHasNoImporters()
            throws IOException {

        List<ModuleAnalysis> modules = new ModuleAnalyzer().analyze(
                List.of(
                        new SourceSet("customer-management", analyzeFixture())
                ),
                List.of(
                        new RootHint(
                                "customer-management",
                                "package.json",
                                List.of()
                        )
                )
        );

        // Without a declared entry, only the real mount is reported.
        assertEquals(
                List.of("customer-management/src/index.jsx"),
                modules.get(0).entryPoints()
                        .stream()
                        .map(e -> e.file())
                        .toList()
        );

        assertEquals(
                "react-root <App>",
                modules.get(0).entryPoints().get(0).evidence()
        );
    }

    // ================================================================
    // Parser-free unit tests
    // ================================================================

    private static FrontendFileAnalysis file(
            String path,
            List<ImportInfo> imports,
            List<ExportInfo> exports,
            List<FunctionAnalysis.FunctionInfo> functions
    ) {

        return new FrontendFileAnalysis(
                path,
                true,
                null,
                new ImportExportAnalysis(imports, exports),
                new FunctionAnalysis(functions),
                null
        );
    }

    private static FunctionAnalysis.FunctionInfo fn(
            String name,
            List<String> calls
    ) {

        return new FunctionAnalysis.FunctionInfo(
                name,
                name,
                "DECLARATION",
                false,
                false,
                List.of(),
                null,
                null,
                null,
                null,
                false,
                calls,
                List.of(),
                List.of(),
                new FunctionAnalysis.Source(1, 2),
                List.of(),
                null
        );
    }

    private static ImportInfo named(String source, String... names) {

        List<ImportSpecifierInfo> specs = new ArrayList<>();

        for (String name : names) {
            specs.add(
                    new ImportSpecifierInfo("named", null, name)
            );
        }

        return new ImportInfo(
                source,
                List.of(),
                false,
                specs
        );
    }

    @Test
    void barrelReExportsAreFollowedToTheRealFunction() {

        var consumer = file(
                "app/use.js",
                List.of(named("./lib", "helper")),
                List.of(),
                List.of(fn("run", List.of("helper")))
        );

        var barrel = file(
                "app/lib/index.js",
                List.of(),
                List.of(
                        new ExportInfo(
                                "NAMED",
                                "./impl",
                                List.of("helper"),
                                false
                        )
                ),
                List.of()
        );

        var impl = file(
                "app/lib/impl.js",
                List.of(),
                List.of(
                        new ExportInfo(
                                "DECLARATION",
                                null,
                                List.of("helper"),
                                false
                        )
                ),
                List.of(fn("helper", List.of()))
        );

        ModuleAnalysis m = new ModuleAnalyzer().analyze(
                List.of(
                        new SourceSet("", List.of(consumer, barrel, impl))
                ),
                List.of()
        ).get(0);

        assertEquals(".", m.modulePath());

        assertNull(
                m.rootEvidence(),
                "no configuration evidence means none is claimed"
        );

        assertTrue(
                edges(m, "IMPORTS").contains(
                        "app/use.js -> app/lib/index.js"
                ),
                "./lib resolves to its index file"
        );

        assertTrue(
                edges(m, "RE_EXPORTS").contains(
                        "app/lib/index.js -> app/lib/impl.js"
                )
        );

        assertTrue(
                edges(m, "CALLS").contains(
                        "app/use.js#run -> app/lib/impl.js#helper"
                )
        );
    }

    @Test
    void namespaceImportsAndRenamedExportsResolve() {

        var consumer = file(
                "a.js",
                List.of(
                        new ImportInfo(
                                "./b",
                                List.of(),
                                false,
                                List.of(
                                        new ImportSpecifierInfo(
                                                "namespace",
                                                null,
                                                "b"
                                        )
                                )
                        )
                ),
                List.of(),
                List.of(
                        fn(
                                "go",
                                List.of("b.work", "b.nested.deep")
                        )
                )
        );

        var provider = file(
                "b.js",
                List.of(),
                List.of(
                        new ExportInfo(
                                "NAMED",
                                null,
                                List.of("internal as work"),
                                false
                        )
                ),
                List.of(fn("internal", List.of()))
        );

        ModuleAnalysis m = new ModuleAnalyzer().analyze(
                List.of(
                        new SourceSet("", List.of(consumer, provider))
                ),
                List.of()
        ).get(0);

        assertEquals(
                List.of("a.js#go -> b.js#internal"),
                edges(m, "CALLS"),
                "only ns.fn is statically resolvable"
        );
    }

    @Test
    void unresolvableImportsAreReportedNotGuessed() {

        var f = file(
                "src/a.js",
                List.of(
                        named("./missing", "x"),
                        named("@/alias/util", "y"),
                        new ImportInfo(
                                "./styles.css",
                                List.of(),
                                false,
                                List.of()
                        ),
                        named("lodash", "pick"),
                        named("@scope/pkg/sub", "z")
                ),
                List.of(),
                List.of()
        );

        ModuleAnalysis m = new ModuleAnalyzer().analyze(
                List.of(
                        new SourceSet("", List.of(f))
                ),
                List.of()
        ).get(0);

        assertEquals(
                List.of("./missing", "@/alias/util"),
                m.unresolvedImports()
        );

        assertEquals(
                List.of("@scope/pkg", "lodash"),
                m.externalDependencies()
        );

        assertTrue(
                m.relationships().isEmpty(),
                "css assets are ignored"
        );
    }

    @Test
    void modulesAreSplitByNearestRootEvidenceAndCrossModuleEdgesAreMarked() {

        var a = file(
                "mods/a/src/x.js",
                List.of(
                        named("../../b/src/y", "why")
                ),
                List.of(),
                List.of(fn("x", List.of("why")))
        );

        var b = file(
                "mods/b/src/y.js",
                List.of(),
                List.of(
                        new ExportInfo(
                                "DECLARATION",
                                null,
                                List.of("why"),
                                false
                        )
                ),
                List.of(fn("why", List.of()))
        );

        List<ModuleAnalysis> modules = new ModuleAnalyzer().analyze(
                List.of(
                        new SourceSet("", List.of(a, b))
                ),
                List.of(
                        new RootHint("mods/a", "package.json", List.of()),
                        new RootHint("mods/b", "build.gradle", List.of())
                )
        );

        assertEquals(
                List.of("mods/a", "mods/b"),
                modules.stream()
                        .map(ModuleAnalysis::modulePath)
                        .toList()
        );

        Relationship edge = modules.get(0).relationships().get(0);

        // Cross-module relationships also use repository-relative paths.
        assertEquals("mods/a/src/x.js", edge.from());
        assertEquals("mods/b/src/y.js", edge.to());

        assertEquals("mods/b", edge.module());

        assertEquals(
                "build.gradle",
                modules.get(1).rootEvidence()
        );
    }

    @Test
    void clientExtensionFilesUseRepositoryRelativePaths() {

        var f = file(
                "src/index.js",
                List.of(),
                List.of(),
                List.of()
        );

        ModuleAnalysis m = new ModuleAnalyzer().analyze(
                List.of(
                        new SourceSet(
                                "client-extensions/widget",
                                List.of(f)
                        )
                ),
                List.of(
                        new RootHint(
                                "client-extensions/widget",
                                "client-extension.yaml",
                                List.of()
                        )
                )
        ).get(0);

        assertEquals(
                "client-extensions/widget",
                m.modulePath()
        );

        assertEquals(
                List.of("client-extensions/widget/src/index.js"),
                m.files()
        );
    }

    @Test
    void fragmentFilesUseRepositoryRelativePaths() {

        var f = file(
                "index.js",
                List.of(),
                List.of(),
                List.of()
        );

        ModuleAnalysis m = new ModuleAnalyzer().analyze(
                List.of(
                        new SourceSet(
                                "fragments/govcon-header",
                                List.of(f)
                        )
                ),
                List.of(
                        new RootHint(
                                "fragments/govcon-header",
                                "fragment directory",
                                List.of()
                        )
                )
        ).get(0);

        assertEquals(
                "fragments/govcon-header",
                m.modulePath()
        );

        assertEquals(
                List.of("fragments/govcon-header/index.js"),
                m.files()
        );
    }

    @Test
    void failedFilesAndWindowsSeparatorsAreHandled() {

        var failed = new FrontendFileAnalysis(
                "src\\bad.js",
                false,
                "parse error",
                null,
                null,
                null
        );

        var ok = file(
                "src\\good.js",
                List.of(),
                List.of(),
                List.of()
        );

        ModuleAnalysis m = new ModuleAnalyzer().analyze(
                List.of(
                        new SourceSet("", List.of(failed, ok))
                ),
                List.of()
        ).get(0);

        assertEquals(
                List.of("src/good.js"),
                m.files()
        );
    }
}
