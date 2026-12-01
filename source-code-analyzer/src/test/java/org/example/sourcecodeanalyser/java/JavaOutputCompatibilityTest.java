package org.example.sourcecodeanalyser.java;

import org.example.sourcecodeanalyser.analyzer.DependencyExtractor;
import org.example.sourcecodeanalyser.analyzer.JavaClassAnalyzer;
import org.example.sourcecodeanalyser.extractor.JavaSourceExtractor;
import org.example.sourcecodeanalyser.model.JavaAnalysisResult;
import org.example.sourcecodeanalyser.model.RepositoryAnalysisResult;
import org.example.sourcecodeanalyser.service.JavaAnalysisService;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Java analysis must not change when frontend analysis changes. The golden file was produced by the
 * ORIGINAL, unmodified implementation (before any frontend work) from the sample sources in the same folder.
 */
class JavaOutputCompatibilityTest {

    private static final Path INPUT = Path.of("src/test/resources/java-golden/input");
    private static final Path GOLDEN = Path.of("src/test/resources/java-golden/expected-java-analysis.txt");

    private JavaAnalysisResult analyze() throws IOException {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(INPUT)) {
            files = walk.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        }
        JavaAnalysisService service = new JavaAnalysisService(
                new JavaSourceExtractor(), new JavaClassAnalyzer(new DependencyExtractor()));
        return service.analyzeJavaFiles(files, INPUT);
    }

    @Test
    void javaAnalysisMatchesTheGoldenOutputOfTheOriginalImplementation() throws IOException {
        String actual = CanonicalDump.dump(analyze());
        String expected = Files.readString(GOLDEN, StandardCharsets.UTF_8);

        assertTrue(actual.length() > 500, "the dump must not be trivially empty");
        assertEquals(expected, actual);
    }

    @Test
    void javaOnlyRepositoryResultGainsNoFrontendKeys() throws IOException {
        RepositoryAnalysisResult result = new RepositoryAnalysisResult(
                null, null, analyze(), List.of(), null, List.of(), List.of(), List.of());

        // both new properties are null/empty here, so the global non_empty setting omits them from the JSON
        assertNull(result.getFrontendSchema());
        assertTrue(result.getModuleAnalysis().isEmpty());
        assertEquals("1.0", result.getSchemaVersion());
    }
}
