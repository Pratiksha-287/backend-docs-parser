package org.example.sourcecodeanalyser.frontend;

import com.caoccao.javet.swc4j.outputs.Swc4jParseOutput;
import org.example.sourcecodeanalyser.analyzer.frontend.FunctionAnalyzer;
import org.example.sourcecodeanalyser.analyzer.frontend.FunctionIndex;
import org.example.sourcecodeanalyser.analyzer.frontend.ImportExportAnalyzer;
import org.example.sourcecodeanalyser.analyzer.frontend.ReactAnalyzer;
import org.example.sourcecodeanalyser.frontend.parser.Swc4jParser;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis.FlowStep;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis.FunctionInfo;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis;
import org.example.sourcecodeanalyser.model.frontend.ReactAnalysis;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Parses snippets with the project's real SWC4J parser and runs the frontend analyzers like the service does. */
final class FrontendTestSupport {

    record Analyzed(FunctionAnalysis functions, ReactAnalysis react, ImportExportAnalysis imports) {

        FunctionInfo function(String id) {
            return functions.functions().stream().filter(f -> f.id().equals(id)).findFirst()
                    .orElseThrow(() -> new AssertionError("no function " + id + " in "
                            + functions.functions().stream().map(FunctionInfo::id).toList()));
        }
    }

    private FrontendTestSupport() {
    }

    static Swc4jParseOutput parse(String source, String fileName) {
        try {
            Path directory = Files.createTempDirectory("frontend-test");
            Path file = directory.resolve(fileName);
            Files.writeString(file, source, StandardCharsets.UTF_8);
            try {
                return new Swc4jParser().parse(file);
            } finally {
                Files.deleteIfExists(file);
                Files.deleteIfExists(directory);
            }
        } catch (IOException | com.caoccao.javet.swc4j.exceptions.Swc4jCoreException exception) {
            throw new AssertionError("cannot parse test snippet", exception);
        }
    }

    static Analyzed analyze(String source, String fileName) {
        Swc4jParseOutput output = parse(source, fileName);
        ImportExportAnalyzer importExport = new ImportExportAnalyzer();
        FunctionAnalyzer functionAnalyzer = new FunctionAnalyzer();
        ReactAnalyzer reactAnalyzer = new ReactAnalyzer(importExport);
        FunctionIndex index = functionAnalyzer.index(output);
        ReactAnalysis react = reactAnalyzer.analyze(output, index);   // marks components first
        FunctionAnalysis functions = functionAnalyzer.analyze(index);
        return new Analyzed(functions, react, importExport.analyze(output));
    }

    static Analyzed analyze(String source) {
        return analyze(source, "snippet.jsx");
    }

    /** All flow steps of a function, depth first. */
    static List<FlowStep> flatten(List<FlowStep> steps) {
        List<FlowStep> result = new ArrayList<>();
        if (steps == null) {
            return result;
        }
        for (FlowStep step : steps) {
            result.add(step);
            result.addAll(flatten(step.then()));
            result.addAll(flatten(step.orElse()));
            result.addAll(flatten(step.body()));
            result.addAll(flatten(step.handler()));
            result.addAll(flatten(step.finalizer()));
            if (step.cases() != null) {
                step.cases().forEach(c -> result.addAll(flatten(c.body())));
            }
        }
        return result;
    }

    static List<FlowStep> ops(FunctionInfo function, String op) {
        return flatten(function.flow()).stream().filter(s -> s.op().equals(op)).toList();
    }
}
