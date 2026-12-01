package org.example.sourcecodeanalyser.model.compact;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * An import. {@code static} and {@code wildcard} are omitted when false, exactly as before.
 *
 * <p>{@code dependencyCategory} and {@code lineNumber} are the values of the {@code IMPORT} /
 * {@code WILDCARD_IMPORT} / {@code STATIC_IMPORT} dependency record that used to repeat this import. They are
 * moved here so that dropping those records loses nothing. They are absent when
 * {@code analyzer.java-json.retain-import-details=false}.</p>
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record CompactJavaImport(
        String importName,
        @JsonProperty("static") @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean staticImport,
        @JsonProperty("wildcard") @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean wildcardImport,
        String dependencyCategory,
        Integer lineNumber
) {
}
