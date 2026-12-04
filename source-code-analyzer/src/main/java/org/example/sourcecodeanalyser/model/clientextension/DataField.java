package org.example.sourcecodeanalyser.model.clientextension;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;

/** A field of a data object; {@code required} and {@code indexed} are only written when true. */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record DataField(String name, String type, boolean required, boolean indexed) {
}
