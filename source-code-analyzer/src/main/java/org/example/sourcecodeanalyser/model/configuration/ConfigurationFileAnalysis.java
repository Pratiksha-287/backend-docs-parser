
package org.example.sourcecodeanalyser.model.configuration;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public class ConfigurationFileAnalysis {

    private final String filePath;
    private final String fileType;
    private final List<String> keys;
    private final List<ConfigurationKeyAnalysis> keyDetails;
    private final List<ConfigurationReference> references;
    private final String environment;
    private final String status;
    private final List<String> diagnostics;

    public ConfigurationFileAnalysis(
            String filePath,
            String fileType,
            List<String> keys) {
        this(filePath, fileType, keys, List.of());
    }

    public ConfigurationFileAnalysis(
            String filePath,
            String fileType,
            List<String> keys,
            List<String> diagnostics) {
        this(
                filePath,
                fileType,
                keys,
                List.of(),
                List.of(),
                "COMMON",
                diagnostics.isEmpty() ? "PARSED" : "PARSED_WITH_WARNINGS",
                diagnostics
        );
    }

    public ConfigurationFileAnalysis(
            String filePath,
            String fileType,
            List<String> keys,
            List<ConfigurationKeyAnalysis> keyDetails,
            List<ConfigurationReference> references,
            String environment,
            String status,
            List<String> diagnostics) {

        this.filePath = filePath;
        this.fileType = fileType;
        this.keys = List.copyOf(keys);
        this.keyDetails = List.copyOf(keyDetails);
        this.references = List.copyOf(references);
        this.environment = environment;
        this.status = status;
        this.diagnostics = List.copyOf(diagnostics);
    }

    public String getFilePath() {
        return filePath;
    }

    public String getFileType() {
        return fileType;
    }

    /**
     * All keys of the file, in file order. Always available in code. Deliberately not a bean getter, so it is not
     * serialized by itself; see {@link #getKeysIfNotInDetails()} for what the JSON contains.
     */
    public List<String> keys() {
        return keys;
    }

    /**
     * JSON property {@code keys}. {@code keyDetails} already holds one entry per key in the same order
     * ({@code keyDetails[].name}), so repeating the names would only make the output larger. The plain list is
     * therefore written only when {@code keyDetails} does not name exactly these keys.
     */
    @JsonProperty("keys")
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public List<String> getKeysIfNotInDetails() {
        if (keys.size() == keyDetails.size()) {
            boolean sameNames = true;
            for (int i = 0; i < keys.size(); i++) {
                if (!keys.get(i).equals(keyDetails.get(i).getName())) {
                    sameNames = false;
                    break;
                }
            }
            if (sameNames) {
                return null;
            }
        }
        return keys;
    }

    public List<ConfigurationKeyAnalysis> getKeyDetails() {
        return keyDetails;
    }

    public List<ConfigurationReference> getReferences() {
        return references;
    }

    public String getEnvironment() {
        return environment;
    }

    public String getStatus() {
        return status;
    }

    public List<String> getDiagnostics() {
        return diagnostics;
    }
}
