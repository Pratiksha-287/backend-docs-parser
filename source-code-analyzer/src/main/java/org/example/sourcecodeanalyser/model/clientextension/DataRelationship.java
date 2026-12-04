package org.example.sourcecodeanalyser.model.clientextension;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;

/** Relationship of a data object to another object, {@code target} is the other object's name. */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record DataRelationship(String name, String type, String target) {
}
