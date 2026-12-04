package org.example.sourcecodeanalyser.model.python;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;

import java.util.List;

/**
 * Analysis of one Python file, {@code filePath} relative to the client extension folder.
 *
 * @param description          first line of the module docstring
 * @param imports              imported modules in source order, without duplicates
 * @param frameworks           well-known libraries recognised from the imports (FastAPI, Flask, boto3 ...)
 * @param environmentVariables names read through os.environ / os.getenv
 * @param outboundCalls        HTTP calls made to other services
 * @param syntaxErrors         number of syntax errors the parser reported (absent when 0)
 * @param errorMessage         set only when the file could not be analysed at all
 */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record PythonFileAnalysis(
        String filePath,
        String description,
        List<String> imports,
        List<String> frameworks,
        List<PythonClassInfo> classes,
        List<PythonFunctionInfo> functions,
        List<String> environmentVariables,
        List<PythonOutboundCall> outboundCalls,
        Integer syntaxErrors,
        String errorMessage
) {
}
