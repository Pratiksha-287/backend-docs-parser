package org.example.sourcecodeanalyser.java;

import org.example.sourcecodeanalyser.analyzer.DependencyExtractor;
import org.example.sourcecodeanalyser.analyzer.JavaClassAnalyzer;
import org.example.sourcecodeanalyser.extractor.JavaSourceExtractor;
import org.example.sourcecodeanalyser.model.FileAnalysisMetadata;
import org.example.sourcecodeanalyser.model.JavaAnalysisResult;
import org.example.sourcecodeanalyser.model.JavaAnnotationInfo;
import org.example.sourcecodeanalyser.model.JavaClassInfo;
import org.example.sourcecodeanalyser.model.JavaDependencyInfo;
import org.example.sourcecodeanalyser.model.JavaImportInfo;
import org.example.sourcecodeanalyser.model.JavaRelationshipInfo;
import org.example.sourcecodeanalyser.model.RepositoryAnalysisResult;
import org.example.sourcecodeanalyser.model.SourceLocation;
import org.example.sourcecodeanalyser.model.compact.CompactJavaAnalysis;
import org.example.sourcecodeanalyser.model.compact.CompactJavaClass;
import org.example.sourcecodeanalyser.model.compact.CompactJavaDependency;
import org.example.sourcecodeanalyser.model.compact.CompactJavaImport;
import org.example.sourcecodeanalyser.service.JavaAnalysisService;
import org.example.sourcecodeanalyser.service.JavaJsonCompactor;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The compact Java response must lose nothing: what it omits is either re-derivable from what remains or was a
 * verbatim repeat. These tests re-derive the omitted data from the compact form and compare it with the original.
 */
class JavaJsonCompactorTest {

    private static final Path INPUT = Path.of("src/test/resources/java-compact/input");

    private static JavaAnalysisResult analyzeSample() throws IOException {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(INPUT)) {
            files = walk.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        }
        return new JavaAnalysisService(new JavaSourceExtractor(), new JavaClassAnalyzer(new DependencyExtractor()))
                .analyzeJavaFiles(files, INPUT);
    }

    private static JavaClassInfo original(JavaAnalysisResult result, String name) {
        return result.getClasses().stream().filter(c -> c.getClassName().equals(name)).findFirst().orElseThrow();
    }

    private static CompactJavaClass compact(CompactJavaAnalysis result, String name) {
        return result.classes().stream().filter(c -> c.className().equals(name)).findFirst().orElseThrow();
    }

    // ------------------------------------------------------------------ re-derivation helpers

    private static String describe(JavaDependencyInfo d) {
        return String.join("|", d.getDependencyName(), d.getDependencyType(), String.valueOf(d.getSource()),
                String.valueOf(d.getDependencyCategory()), String.valueOf(d.getInjectionType()),
                String.valueOf(d.getAnnotationName()), String.valueOf(d.getSourceFile()), String.valueOf(d.getLineNumber()));
    }

    /** Rebuilds the original dependency records from the compact class (imports + remaining dependencies). */
    private static List<String> expandDependencies(CompactJavaClass c) {
        String path = c.fileMetadata().getRelativePath();
        List<String> rebuilt = new ArrayList<>();
        for (CompactJavaImport i : c.imports()) {
            if (i.lineNumber() == null) {
                continue;
            }
            String type;
            String source;
            String name;
            if (i.staticImport()) {
                type = "STATIC_IMPORT";
                source = "Static import: " + i.importName();
                name = i.wildcardImport() ? i.importName() : i.importName().substring(0, i.importName().lastIndexOf('.'));
            } else if (i.wildcardImport()) {
                type = "WILDCARD_IMPORT";
                source = "Wildcard import: " + i.importName();
                name = i.importName();
            } else {
                type = "IMPORT";
                source = "Import: " + i.importName();
                name = i.importName();
            }
            rebuilt.add(String.join("|", name, type, source, i.dependencyCategory(), "null", "null", path,
                    String.valueOf(i.lineNumber())));
        }
        for (CompactJavaDependency d : c.dependencies()) {
            rebuilt.add(String.join("|", d.dependencyName(), d.dependencyType(), String.valueOf(d.source()),
                    String.valueOf(d.dependencyCategory()), String.valueOf(d.injectionType()),
                    String.valueOf(d.annotationName()), d.sourceFile() == null ? path : d.sourceFile(),
                    String.valueOf(d.lineNumber())));
        }
        Collections.sort(rebuilt);
        return rebuilt;
    }

    /** Rebuilds annotationDetails (annotation, target type, target name) from the annotations that remain. */
    private static List<String> expandAnnotationDetails(CompactJavaClass c) {
        List<String> rebuilt = new ArrayList<>();
        c.annotations().forEach(a -> rebuilt.add(a + "|CLASS|" + c.className()));
        c.methods().forEach(m -> m.getAnnotations().forEach(a -> rebuilt.add(a + "|METHOD|" + m.getMethodName())));
        c.fields().forEach(f -> f.getAnnotations().forEach(a -> rebuilt.add(a + "|FIELD|" + f.getFieldName())));
        c.constructors().forEach(k -> k.getAnnotations().forEach(a -> rebuilt.add(a + "|CONSTRUCTOR|" + k.getConstructorName())));
        return rebuilt;
    }

    private static List<String> describeAnnotationDetails(JavaClassInfo c) {
        return c.getAnnotationDetails().stream()
                .map((JavaAnnotationInfo a) -> a.getAnnotationName() + "|" + a.getTargetType() + "|" + a.getTargetName())
                .collect(Collectors.toList());
    }

    // ================================================================== A. annotationDetails

    @Test
    void annotationDetailsAreExactlyReconstructibleFromTheRemainingAnnotations() throws IOException {
        JavaAnalysisResult original = analyzeSample();
        CompactJavaAnalysis compact = new JavaJsonCompactor().compact(original);

        int checked = 0;
        for (JavaClassInfo o : original.getClasses()) {
            assertEquals(describeAnnotationDetails(o), expandAnnotationDetails(compact(compact, o.getClassName())),
                    "annotationDetails of " + o.getClassName());
            checked += o.getAnnotationDetails().size();
        }
        assertTrue(checked >= 9, "the sample must actually contain annotations (class, method, field, constructor)");
    }

    @Test
    void multiVariableFieldAnnotationsStayOnEachFieldRecord() throws IOException {
        CompactJavaClass c = compact(new JavaJsonCompactor().compact(analyzeSample()), "ConfiguredService");
        List<String> annotated = c.fields().stream().filter(f -> f.getAnnotations().contains("Deprecated"))
                .map(f -> f.getFieldName()).toList();
        assertEquals(List.of("first", "second"), annotated);
        assertEquals(List.of("Deprecated", "SuppressWarnings"), c.annotations());
    }

    // ================================================================== B. import dependency records

    @Test
    void importDependencyRecordsAreRemovedButTheirInformationMovesToImports() throws IOException {
        JavaAnalysisResult original = analyzeSample();
        CompactJavaAnalysis compact = new JavaJsonCompactor().compact(original);
        JavaClassInfo o = original(original, "ConfiguredService");
        CompactJavaClass c = compact(compact, "ConfiguredService");

        assertTrue(o.getDependencies().stream().anyMatch(d -> d.getDependencyType().equals("STATIC_IMPORT")));
        assertTrue(o.getDependencies().stream().anyMatch(d -> d.getDependencyType().equals("WILDCARD_IMPORT")));
        assertTrue(c.dependencies().stream().noneMatch(d -> d.dependencyType().endsWith("IMPORT")),
                "no import-type dependency records remain");

        // every import is still there, with its static / wildcard distinction
        assertEquals(o.getImports().size(), c.imports().size());
        for (int i = 0; i < o.getImports().size(); i++) {
            JavaImportInfo before = o.getImports().get(i);
            CompactJavaImport after = c.imports().get(i);
            assertEquals(before.getImportName(), after.importName());
            assertEquals(before.isStatic(), after.staticImport());
            assertEquals(before.isWildcard(), after.wildcardImport());
            assertNotNull(after.dependencyCategory());
            assertNotNull(after.lineNumber());
        }
        // category and line travelled with the import (including the internal-project classification)
        CompactJavaImport item = c.imports().stream().filter(i -> i.importName().endsWith("model.Item")).findFirst().orElseThrow();
        assertEquals("INTERNAL_PROJECT", item.dependencyCategory());
        assertEquals(12, item.lineNumber());
        // a repeated import keeps both of its lines
        assertEquals(List.of(8, 9), c.imports().stream().filter(i -> i.importName().equals("java.util.List"))
                .map(CompactJavaImport::lineNumber).toList());
    }

    @Test
    void everyOriginalDependencyRecordIsReconstructibleExactly() throws IOException {
        JavaAnalysisResult original = analyzeSample();
        CompactJavaAnalysis compact = new JavaJsonCompactor().compact(original);

        int total = 0;
        for (JavaClassInfo o : original.getClasses()) {
            List<String> expected = o.getDependencies().stream().map(JavaClassInfoTestAccess::describe).sorted().toList();
            assertEquals(expected, expandDependencies(compact(compact, o.getClassName())), o.getClassName());
            total += expected.size();
        }
        assertTrue(total > 30);
    }

    private static final class JavaClassInfoTestAccess {
        static String describe(JavaDependencyInfo d) {
            return JavaJsonCompactorTest.describe(d);
        }
    }

    @Test
    void importDetailsCanBeSwitchedOffAndOnlyThoseTwoValuesAreDropped() throws IOException {
        JavaAnalysisResult original = analyzeSample();
        CompactJavaClass retained = compact(new JavaJsonCompactor(true).compact(original), "ConfiguredService");
        CompactJavaClass strict = compact(new JavaJsonCompactor(false).compact(original), "ConfiguredService");

        assertEquals(retained.dependencies(), strict.dependencies(), "other dependency records are unaffected");
        assertEquals(retained.imports().size(), strict.imports().size());
        for (int i = 0; i < strict.imports().size(); i++) {
            assertEquals(retained.imports().get(i).importName(), strict.imports().get(i).importName());
            assertEquals(retained.imports().get(i).staticImport(), strict.imports().get(i).staticImport());
            assertEquals(retained.imports().get(i).wildcardImport(), strict.imports().get(i).wildcardImport());
            assertNull(strict.imports().get(i).dependencyCategory());
            assertNull(strict.imports().get(i).lineNumber());
        }
    }

    @Test
    void anImportDependencyThatCannotBeRederivedIsKept() {
        // name differs from what the import implies, and one carries an injection type: neither may be dropped
        JavaClassInfo classInfo = classWith("a/A.java",
                List.of(new JavaImportInfo("x.Z", false, false), new JavaImportInfo("x.Q", false, false)),
                List.of(
                        new JavaDependencyInfo("x.Resolved", "IMPORT", "Import: x.Z", "UNKNOWN", null, null, "a/A.java", 3),
                        new JavaDependencyInfo("x.Q", "IMPORT", "Import: x.Q", "UNKNOWN", "OSGI_REFERENCE", null, "a/A.java", 4)),
                List.of());

        CompactJavaClass c = new JavaJsonCompactor().compact(new JavaAnalysisResult(1, List.of(classInfo))).classes().get(0);

        assertEquals(2, c.dependencies().size(), "both unmatched import-type records stay");
        assertTrue(c.imports().stream().allMatch(i -> i.lineNumber() == null));
    }

    // ================================================================== C. sourceFile

    @Test
    void sourceFileIsOmittedWhenItEqualsTheClassPathAndKeptOtherwise() {
        JavaClassInfo classInfo = classWith("src\\main\\A.java", List.of(),
                List.of(
                        new JavaDependencyInfo("p.B", "FIELD", "Field: b", "UNKNOWN", null, null, "src/main/A.java", 5),
                        new JavaDependencyInfo("p.C", "FIELD", "Field: c", "UNKNOWN", null, null, "src/other/Elsewhere.java", 6)),
                List.of());

        CompactJavaClass c = new JavaJsonCompactor().compact(new JavaAnalysisResult(1, List.of(classInfo))).classes().get(0);

        assertNull(c.dependencies().get(0).sourceFile(), "same file (separator-insensitive): resolved from the class");
        assertEquals("src/other/Elsewhere.java", c.dependencies().get(1).sourceFile(), "different file is never hidden");
        assertEquals("src\\main\\A.java", c.fileMetadata().getRelativePath(), "the class-level path is untouched");
    }

    // ================================================================== D. duplicates

    @Test
    void onlyGenuinelyIdenticalRecordsAreCollapsed() {
        JavaDependencyInfo base = new JavaDependencyInfo("p.B", "METHOD_CALL", "Method call: run", "UNKNOWN", null, null, "A.java", 10);
        JavaClassInfo classInfo = classWith("A.java", List.of(), List.of(
                base,
                new JavaDependencyInfo("p.B", "METHOD_CALL", "Method call: run", "UNKNOWN", null, null, "A.java", 10), // identical
                new JavaDependencyInfo("p.B", "METHOD_CALL", "Method call: run", "UNKNOWN", null, null, "A.java", 11), // other line
                new JavaDependencyInfo("p.B", "METHOD_CALL", "Method call: stop", "UNKNOWN", null, null, "A.java", 10), // other source
                new JavaDependencyInfo("p.B", "METHOD_CALL", "Method call: run", "EXTERNAL_DEPENDENCY", null, null, "A.java", 10), // other category
                new JavaDependencyInfo("p.B", "METHOD_CALL", "Method call: run", "UNKNOWN", "SPRING", null, "A.java", 10)), // other injection
                List.of());

        CompactJavaClass c = new JavaJsonCompactor().compact(new JavaAnalysisResult(1, List.of(classInfo))).classes().get(0);

        assertEquals(5, c.dependencies().size());
        assertEquals(List.of(10, 11, 10, 10, 10), c.dependencies().stream().map(CompactJavaDependency::lineNumber).toList());
    }

    @Test
    void sameMethodCallInDifferentMethodsKeepsEveryUsageLine() throws IOException {
        CompactJavaClass c = compact(new JavaJsonCompactor().compact(analyzeSample()), "ConfiguredService");
        List<Integer> clearLines = c.dependencies().stream()
                .filter(d -> d.dependencyType().equals("METHOD_CALL") && d.source().equals("Method call: clear"))
                .map(CompactJavaDependency::lineNumber).sorted().toList();
        assertEquals(List.of(34, 40, 48, 57), clearLines);
    }

    // ================================================================== E. empty / default values

    @Test
    void emptyRelationshipsAreOmittedAndRealOnesKept() throws IOException {
        CompactJavaAnalysis compact = new JavaJsonCompactor().compact(analyzeSample());
        assertNull(compact(compact, "PlainHolder").relationships());
        assertNull(compact(compact, "Item").relationships());
        assertEquals("BaseService", compact(compact, "ConfiguredService").relationships().getExtendedClass());
        assertEquals(List.of("Runnable", "AutoCloseable"),
                compact(compact, "ConfiguredService").relationships().getImplementedInterfaces());
    }

    @Test
    void zeroLineNumbersAndTrueFlagsAreNeverDropped() {
        JavaClassInfo classInfo = classWith("A.java",
                List.of(new JavaImportInfo("p.Util", true, true)),
                List.of(new JavaDependencyInfo("p.Util", "STATIC_IMPORT", "Static import: p.Util", "UNKNOWN", null, null, "A.java", 0),
                        new JavaDependencyInfo("p.X", "FIELD", "Field: x", "UNKNOWN", null, null, "A.java", 0)),
                List.of());

        CompactJavaClass c = new JavaJsonCompactor().compact(new JavaAnalysisResult(1, List.of(classInfo))).classes().get(0);

        assertTrue(c.imports().get(0).staticImport());
        assertTrue(c.imports().get(0).wildcardImport());
        assertEquals(0, c.imports().get(0).lineNumber(), "0 (no location) is carried, not turned into 'absent'");
        assertEquals(0, c.dependencies().get(0).lineNumber());
    }

    // ================================================================== counts and non-interference

    @Test
    void classMethodFieldAndConstructorCountsAreUnchanged() throws IOException {
        JavaAnalysisResult original = analyzeSample();
        CompactJavaAnalysis compact = new JavaJsonCompactor().compact(original);

        assertEquals(original.getTotalJavaFiles(), compact.totalJavaFiles());
        assertEquals(original.getTotalClasses(), compact.totalClasses());
        assertEquals(original.getClasses().size(), compact.classes().size());
        for (JavaClassInfo o : original.getClasses()) {
            CompactJavaClass c = compact(compact, o.getClassName());
            assertEquals(o.getMethods().size(), c.methods().size());
            assertEquals(o.getFields().size(), c.fields().size());
            assertEquals(o.getConstructors().size(), c.constructors().size());
            assertEquals(o.getImports().size(), c.imports().size());
            // dependencies are only fewer by the import-type records that were absorbed
            long importRecords = o.getDependencies().stream().filter(d -> d.getDependencyType().endsWith("IMPORT")).count();
            assertEquals(o.getDependencies().size() - importRecords, c.dependencies().size());
            assertEquals(o.getPackageName(), c.packageName());
            assertEquals(o.getClassType(), c.classType());
            assertEquals(o.getModifiers(), c.modifiers());
            assertEquals(o.getSourceLocation().getStartLine(), c.sourceLocation().getStartLine());
        }
    }

    @Test
    void compactionDoesNotChangeTheExtractionResult() throws IOException {
        JavaAnalysisResult original = analyzeSample();
        String before = CanonicalDump.dump(original);

        new JavaJsonCompactor().compact(original);
        new JavaJsonCompactor(false).compact(original);

        assertEquals(before, CanonicalDump.dump(original));
        assertFalse(original(original, "ConfiguredService").getAnnotationDetails().isEmpty(),
                "the full model still has annotationDetails for any other consumer");
    }

    // ================================================================== response boundary

    @Test
    void theResponseWritesTheCompactFormUnderJavaAnalysisAndKeepsTheFullModelAccessible() throws IOException {
        JavaAnalysisResult original = analyzeSample();
        RepositoryAnalysisResult result = new RepositoryAnalysisResult(
                null, null, original, List.of(), null, List.of(), List.of(), List.of());

        assertEquals(original, result.getJavaAnalysis(), "Java callers still get the unchanged extraction result");

        String json = toJson(result);
        assertTrue(json.contains("\"javaAnalysis\""), json);
        assertFalse(json.contains("compactJavaAnalysis"), "no leaked second property");
        assertFalse(json.contains("annotationDetails"), "annotationDetails is not written");
        assertFalse(json.contains("\"sourceFile\""), "dependency sourceFile is not repeated");
        assertFalse(json.contains("\"dependencyType\":\"IMPORT\""), "import records are not repeated in dependencies");
        assertTrue(json.contains("\"importName\":\"java.util.Collections.emptyList\""), "imports remain");
        assertTrue(json.contains("\"static\":true"), "static distinction remains");
        assertTrue(json.contains("\"wildcard\":true"), "wildcard distinction remains");
        assertTrue(json.contains("\"relativePath\""), "the class-level file path remains");
        assertTrue(json.contains("\"schemaVersion\":\"1.0\""), "unrelated top-level data is untouched");
    }

    // ================================================================== builders / json

    private static JavaClassInfo classWith(String path, List<JavaImportInfo> imports,
                                           List<JavaDependencyInfo> dependencies, List<JavaAnnotationInfo> details) {
        return new JavaClassInfo("p", "A", "CLASS", List.of(),
                new FileAnalysisMetadata("A.java", path, "JAVA"),
                List.of(), List.of(), List.of(), new JavaRelationshipInfo(null, List.of()),
                List.of("public"), imports, dependencies, details, new SourceLocation(1, 9));
    }

    /** Default mapper of whichever Jackson is on the classpath (Jackson 3 first); no configuration at all. */
    private static String toJson(Object value) {
        try {
            Object mapper;
            try {
                Class<?> type = Class.forName("tools.jackson.databind.json.JsonMapper");
                Object builder = type.getMethod("builder").invoke(null);
                mapper = builder.getClass().getMethod("build").invoke(builder);
            } catch (ClassNotFoundException jackson3Missing) {
                mapper = Class.forName("com.fasterxml.jackson.databind.ObjectMapper").getConstructor().newInstance();
            }
            for (Method method : mapper.getClass().getMethods()) {
                if (method.getName().equals("writeValueAsString") && method.getParameterCount() == 1) {
                    return (String) method.invoke(mapper, value);
                }
            }
            throw new AssertionError("no writeValueAsString");
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }
}
