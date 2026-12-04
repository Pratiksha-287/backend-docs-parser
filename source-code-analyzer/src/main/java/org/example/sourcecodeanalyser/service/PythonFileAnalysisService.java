package org.example.sourcecodeanalyser.service;

import org.antlr.v4.runtime.tree.ParseTree;
import org.example.sourcecodeanalyser.analyzer.python.PythonAnalyzer;
import org.example.sourcecodeanalyser.model.python.PythonAnalysis;
import org.example.sourcecodeanalyser.model.python.PythonFileAnalysis;
import org.example.sourcecodeanalyser.parser.python.Python3Parser;
import org.example.sourcecodeanalyser.parser.python.PythonSourceParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Finds the Python files of one client extension, parses them with the ANTLR Python grammar and returns the compact
 * analysis. Virtual environments, caches and build output are skipped.
 */
@Service
public class PythonFileAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(PythonFileAnalysisService.class);

    private static final long MAX_FILE_BYTES = 2L * 1024 * 1024;

    private static final Set<String> EXCLUDED_DIRECTORIES = Set.of(
            ".git", "node_modules", "venv", ".venv", "env", ".env", "site-packages", "__pycache__", ".tox",
            ".mypy_cache", ".pytest_cache", "build", "dist", "target", ".idea", ".vscode");

    private static final Pattern REQUIREMENT_NAME = Pattern.compile("^([A-Za-z0-9][A-Za-z0-9._-]*)");

    private final PythonAnalyzer analyzer = new PythonAnalyzer();

    /**
     * @return the analysis, or {@code null} when the extension has no Python file and no requirements file
     */
    public PythonAnalysis analyzeExtension(Path extensionPath) {

        if (extensionPath == null || !Files.isDirectory(extensionPath)) {
            return null;
        }
        Path root = extensionPath.toAbsolutePath().normalize();

        List<Path> pythonFiles = new ArrayList<>();
        List<Path> requirementFiles = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(root)) {
            paths.filter(path -> !isExcluded(root, path)).filter(Files::isRegularFile).sorted().forEach(path -> {
                String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                if (name.endsWith(".py")) {
                    pythonFiles.add(path);
                } else if (name.startsWith("requirements") && name.endsWith(".txt")) {
                    requirementFiles.add(path);
                }
            });
        } catch (IOException exception) {
            log.warn("Could not scan {} for Python files: {}", root, exception.getMessage());
            return null;
        }

        if (pythonFiles.isEmpty() && requirementFiles.isEmpty()) {
            return null;
        }

        List<PythonFileAnalysis> files = new ArrayList<>();
        Set<String> frameworks = new LinkedHashSet<>();
        for (Path file : pythonFiles) {
            PythonFileAnalysis analysis = analyzeFile(root, file);
            files.add(analysis);
            if (analysis.frameworks() != null) {
                frameworks.addAll(analysis.frameworks());
            }
        }

        return new PythonAnalysis(requirements(requirementFiles), new ArrayList<>(frameworks), files);
    }

    private PythonFileAnalysis analyzeFile(Path root, Path file) {

        String relative = root.relativize(file).toString().replace('\\', '/');
        try {
            if (Files.size(file) > MAX_FILE_BYTES) {
                return analyzer.failed(relative, "File larger than " + (MAX_FILE_BYTES / 1024) + " KB was skipped");
            }
            String source = Files.readString(file);
            PythonSourceParser.ParseResult result = new PythonSourceParser().parse(file);
            ParseTree tree = result.parseTree();
            return analyzer.analyze(relative, tree, Python3Parser.ruleNames, source, result.errors().size());
        } catch (IOException | RuntimeException exception) {
            log.warn("Python analysis failed for {}: {}", file, exception.getMessage());
            return analyzer.failed(relative, String.valueOf(exception.getMessage()));
        }
    }

    private boolean isExcluded(Path root, Path path) {
        for (Path segment : root.relativize(path)) {
            if (EXCLUDED_DIRECTORIES.contains(segment.toString().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    /** Package names from requirements files; versions, extras and comments are dropped. */
    static List<String> requirements(List<Path> files) {

        Set<String> names = new LinkedHashSet<>();
        for (Path file : files) {
            try {
                for (String raw : Files.readAllLines(file)) {
                    String line = raw.strip();
                    if (line.isEmpty() || line.startsWith("#") || line.startsWith("-")) {
                        continue;
                    }
                    Matcher matcher = REQUIREMENT_NAME.matcher(line);
                    if (matcher.find()) {
                        names.add(matcher.group(1).toLowerCase(Locale.ROOT));
                    }
                }
            } catch (IOException | RuntimeException exception) {
                log.warn("Could not read {}: {}", file, exception.getMessage());
            }
        }
        return new ArrayList<>(names);
    }
}
