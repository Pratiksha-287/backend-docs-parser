package org.example.sourcecodeanalyser.model.python;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;

import java.util.List;

@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record PythonClassInfo(
        String name,
        List<String> bases,
        List<String> decorators,
        String description,
        List<PythonFunctionInfo> methods,
        int startLine
) {
}
