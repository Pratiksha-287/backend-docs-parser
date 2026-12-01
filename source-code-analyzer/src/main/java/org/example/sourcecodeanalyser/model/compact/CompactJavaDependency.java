package org.example.sourcecodeanalyser.model.compact;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * A dependency usage. Identical to {@code JavaDependencyInfo} except {@code sourceFile}, which is only written
 * when it differs from the enclosing class's {@code fileMetadata.relativePath}; when absent it equals that path.
 * {@code lineNumber} is always written, including {@code 0} (no location available), as before.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record CompactJavaDependency(
        String annotationName,
        String dependencyCategory,
        String dependencyName,
        String dependencyType,
        String injectionType,
        int lineNumber,
        String source,
        String sourceFile
) {
}
