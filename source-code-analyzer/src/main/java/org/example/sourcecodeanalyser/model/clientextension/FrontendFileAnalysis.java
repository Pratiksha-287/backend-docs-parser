
package org.example.sourcecodeanalyser.model.clientextension;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis;
import org.example.sourcecodeanalyser.model.frontend.ReactAnalysis;

import java.util.Arrays;
import java.util.List;

/**
 * Analysis of one frontend file.
 *
 * <p>For fragment files, additional grouping metadata is derived
 * directly from the existing repository-relative filePath.</p>
 *
 * <p>Example:
 * fragments/govcon-public-fragments/aboutus-pageform/index.js
 *
 * fragmentGroup     = govcon-public-fragments
 * fragmentGroupPath = fragments/govcon-public-fragments
 * fragmentName      = aboutus-pageform
 * fragmentPath      = fragments/govcon-public-fragments/aboutus-pageform
 * </p>
 *
 * <p>For Client Extension files, these fragment-specific fields
 * remain null and are omitted from JSON.</p>
 */
@JsonInclude(
        value = JsonInclude.Include.CUSTOM,
        valueFilter = FrontendOmit.class
)
public record FrontendFileAnalysis(

        String filePath,

        @JsonIgnore
        boolean successful,

        String errorMessage,

        ImportExportAnalysis importExportAnalysis,

        FunctionAnalysis functionAnalysis,

        ReactAnalysis reactAnalysis

) {

    public FrontendFileAnalysis {

        if (importExportAnalysis != null
                && (importExportAnalysis.imports() == null
                || importExportAnalysis.imports().isEmpty())
                && (importExportAnalysis.exports() == null
                || importExportAnalysis.exports().isEmpty())) {

            importExportAnalysis = null;
        }

        if (functionAnalysis != null
                && (functionAnalysis.functions() == null
                || functionAnalysis.functions().isEmpty())) {

            functionAnalysis = null;
        }

        if (reactAnalysis != null && reactAnalysis.isEmpty()) {
            reactAnalysis = null;
        }
    }

    /**
     * Returns the top-level fragment collection.
     *
     * Example:
     * fragments/govcon-public-fragments/aboutus-pageform/index.js
     *
     * Result:
     * govcon-public-fragments
     */
    @JsonProperty("fragmentGroup")
    public String getFragmentGroup() {

        List<String> parts = getPathParts();

        if (parts.size() < 3 || !"fragments".equals(parts.get(0))) {
            return null;
        }

        return parts.get(1);
    }

    /**
     * Returns the root directory of the fragment collection.
     *
     * Example:
     * fragments/govcon-public-fragments
     */
    @JsonProperty("fragmentGroupPath")
    public String getFragmentGroupPath() {

        String group = getFragmentGroup();

        if (group == null) {
            return null;
        }

        return "fragments/" + group;
    }

    /**
     * Returns the individual fragment directory name.
     *
     * Handles both:
     *
     * fragments/govcon-public-fragments/aboutus-pageform/index.js
     *
     * and:
     *
     * fragments/govcon-navigation-client/fragments/govcon-header/index.js
     *
     * The nested "fragments" directory is skipped.
     */
    @JsonProperty("fragmentName")
    public String getFragmentName() {

        List<String> parts = getPathParts();

        if (parts.size() < 4 || !"fragments".equals(parts.get(0))) {
            return null;
        }

        int fragmentIndex = 2;

        // Skip a nested "fragments" directory.
        if ("fragments".equals(parts.get(fragmentIndex))) {
            fragmentIndex++;
        }

        // A file directly inside the group is not an individual fragment.
        if (fragmentIndex >= parts.size() - 1) {
            return null;
        }

        return parts.get(fragmentIndex);
    }

    /**
     * Returns the complete directory path of the individual fragment.
     *
     * Example:
     * fragments/govcon-public-fragments/aboutus-pageform
     *
     * Nested example:
     * fragments/govcon-navigation-client/fragments/govcon-header
     */
    @JsonProperty("fragmentPath")
    public String getFragmentPath() {

        List<String> parts = getPathParts();

        String fragmentName = getFragmentName();

        if (fragmentName == null) {
            return null;
        }

        int fragmentIndex = 2;

        if ("fragments".equals(parts.get(fragmentIndex))) {
            fragmentIndex++;
        }

        return String.join(
                "/",
                parts.subList(0, fragmentIndex + 1)
        );
    }

    /**
     * Normalizes repository-relative paths and splits them into
     * directory/file components.
     */
    private List<String> getPathParts() {

        if (filePath == null || filePath.isBlank()) {
            return List.of();
        }

        String normalized = filePath.replace('\\', '/');

        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }

        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }

        return Arrays.stream(normalized.split("/"))
                .filter(part -> !part.isBlank())
                .toList();
    }

    /**
     * Failure is represented explicitly.
     * Successful files do not need a false field in JSON.
     */
    @JsonProperty("failed")
    public boolean failed() {
        return !successful;
    }
}
