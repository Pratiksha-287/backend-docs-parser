package org.example.sourcecodeanalyser.model.python;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;

/** An HTTP call to another service, such as {@code requests.post(url)}; {@code url} is the source expression. */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record PythonOutboundCall(String method, String url) {
}
