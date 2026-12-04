package org.example.sourcecodeanalyser.model.python;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;

import java.util.List;

/**
 * A top-level function or a method. {@code parameters} never contain self or cls; star parameters keep their prefix
 * ({@code *args}, {@code **kwargs}).
 */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record PythonFunctionInfo(
        String name,
        boolean async,
        List<String> parameters,
        String returnType,
        List<String> decorators,
        PythonEndpoint endpoint,
        String description,
        int startLine,
        int endLine
) {
}
