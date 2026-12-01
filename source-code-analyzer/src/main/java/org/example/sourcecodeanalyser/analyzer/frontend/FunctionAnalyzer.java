package org.example.sourcecodeanalyser.analyzer.frontend;

import com.caoccao.javet.swc4j.outputs.Swc4jParseOutput;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis.FunctionInfo;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Produces the canonical function records of a file: identity, parameters, ownership and
 * implementation evidence (calls, state reads/writes and an ordered control-flow summary).
 */
@Component
public class FunctionAnalyzer {

    private final FunctionScanner scanner = new FunctionScanner();

    /** Builds the shared per-file function index (run once, then share with the React analyzer). */
    public FunctionIndex index(Swc4jParseOutput parseOutput) {
        return scanner.scan(parseOutput);
    }

    public FunctionAnalysis analyze(Swc4jParseOutput parseOutput) {
        return analyze(index(parseOutput));
    }

    public FunctionAnalysis analyze(FunctionIndex index) {

        ParameterExtractor parameters = new ParameterExtractor(index);
        List<FunctionInfo> functions = new ArrayList<>();

        for (FunctionScope scope : index.scopes()) {

            FunctionScanner.FlowResult flow = scanner.flowOf(index, scope);

            functions.add(new FunctionInfo(
                    scope.id,
                    scope.name,
                    scope.kind,
                    scope.async,
                    scope.generator,
                    parameters.extract(scope.params),
                    scope.returnType,
                    scope.parent == null ? null : scope.parent.id,
                    scope.component,
                    scope.callbackOf,
                    scope.exported,
                    scanner.callsOf(index, scope),
                    scanner.readsOf(index, scope),
                    scanner.writesOf(index, scope),
                    new FunctionAnalysis.Source(
                            index.source().startLine(scope.span),
                            index.source().endLine(scope.span)),
                    flow.steps(),
                    flow.omitted() > 0 ? flow.omitted() : null
            ));
        }

        return new FunctionAnalysis(List.copyOf(functions));
    }
}
