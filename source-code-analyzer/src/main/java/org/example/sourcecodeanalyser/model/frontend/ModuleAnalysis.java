
package org.example.sourcecodeanalyser.model.frontend;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Map;

/**
 * Architecture of one frontend module.
 *
 * <p>{@code modulePath} identifies the module directory relative to the repository root.
 * All file paths in this record are also relative to the repository root.</p>
 *
 * <p>Function references use {@code repositoryRelativePath#functionId},
 * where {@code functionId} is the {@code id} of a canonical function record
 * belonging to that file.</p>
 */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record ModuleAnalysis(
        String modulePath,
        String rootEvidence,
        List<EntryPoint> entryPoints,
        List<String> files,
        Map<String, List<String>> roles,
        List<Relationship> relationships,
        List<String> externalDependencies,
        List<ApiEndpoint> apiEndpoints,
        List<String> unresolvedImports
) {

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record EntryPoint(
            String file,
            String evidence
    ) {
    }

    /**
     * {@code type}: IMPORTS, REQUIRES, DYNAMIC_IMPORTS, RE_EXPORTS (file to file),
     * CALLS and RENDERS (function to function).
     *
     * <p>{@code from} and {@code to} are repository-relative file paths.
     * Function-level relationships append {@code #functionId}.
     * {@code module} is present when {@code to} lies in another module.</p>
     */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record Relationship(
            String from,
            String to,
            String type,
            String module,
            List<String> names
    ) {
    }

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record ApiEndpoint(
            String function,
            String method,
            String endpoint,
            String client
    ) {
    }
}
