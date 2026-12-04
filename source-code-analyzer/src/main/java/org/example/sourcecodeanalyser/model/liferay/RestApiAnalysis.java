package org.example.sourcecodeanalyser.model.liferay;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;

import java.util.List;
import java.util.Map;

/**
 * A Liferay REST Builder file. {@code kind} is {@code rest-config} ({@code rest-config.yaml}: how the API is generated)
 * or {@code rest-openapi} ({@code rest-openapi.yaml}: the OpenAPI contract).
 *
 * @param settings flattened rest-config.yaml values, for example {@code application.baseURI}
 * @param servers  server URLs of the OpenAPI document
 */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record RestApiAnalysis(
        String filePath,
        String kind,
        Map<String, String> settings,
        String title,
        String version,
        String description,
        List<String> servers,
        List<Operation> operations,
        Integer operationCount,
        List<Schema> schemas,
        List<String> securitySchemes,
        String errorMessage
) {

    /** One HTTP operation of the contract. */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record Operation(String method, String path, String operationId, String summary, List<String> tags) {
    }

    /** A schema (DTO) with its property names. */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record Schema(String name, List<String> properties) {
    }
}
