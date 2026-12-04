package org.example.sourcecodeanalyser.model.python;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;

/** An HTTP route declared with a decorator such as {@code @app.get("/health")}. */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record PythonEndpoint(String method, String path) {
}
