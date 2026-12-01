package org.example.sourcecodeanalyser.model.frontend;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Map;

/**
 * Architecture of one frontend module. All file paths are relative to {@code modulePath}
 * ({@code modulePath + "/" + path} is the repository path). Function references are {@code path#functionId}
 * where {@code functionId} is the {@code id} of a canonical function record of that file.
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
     * {@code type}: IMPORTS, REQUIRES, DYNAMIC_IMPORTS, RE_EXPORTS (file to file), CALLS and RENDERS
     * (function to function). {@code module} is only present when {@code to} lies in another module.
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
