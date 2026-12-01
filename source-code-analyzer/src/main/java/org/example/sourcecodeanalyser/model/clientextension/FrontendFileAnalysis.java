package org.example.sourcecodeanalyser.model.clientextension;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis;
import org.example.sourcecodeanalyser.model.frontend.ReactAnalysis;

/**
 * Analysis of one frontend file.
 *
 * <p>Serialization semantics (see docs/frontend-json-schema.md): a missing section means "no findings";
 * a file that could not be analyzed carries {@code "failed": true} and {@code errorMessage}; a file that was
 * not analyzed at all does not appear.</p>
 */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record FrontendFileAnalysis(
        String filePath,
        @JsonIgnore boolean successful,
        String errorMessage,
        ImportExportAnalysis importExportAnalysis,
        FunctionAnalysis functionAnalysis,
        ReactAnalysis reactAnalysis
) {

    /**
     * Sections without any content are dropped so that "analyzed, nothing found" is simply a file entry
     * without that section (never an empty object).
     */
    public FrontendFileAnalysis {
        if (importExportAnalysis != null
                && (importExportAnalysis.imports() == null || importExportAnalysis.imports().isEmpty())
                && (importExportAnalysis.exports() == null || importExportAnalysis.exports().isEmpty())) {
            importExportAnalysis = null;
        }
        if (functionAnalysis != null
                && (functionAnalysis.functions() == null || functionAnalysis.functions().isEmpty())) {
            functionAnalysis = null;
        }
        if (reactAnalysis != null && reactAnalysis.isEmpty()) {
            reactAnalysis = null;
        }
    }

    /** Serialized instead of {@code successful}: {@code false} is omitted, so failure must be the explicit flag. */
    @JsonProperty("failed")
    public boolean failed() {
        return !successful;
    }
}
