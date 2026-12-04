package org.example.sourcecodeanalyser.model.clientextension;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;

import java.util.List;
import java.util.Map;

/**
 * One item of a JSON data file: for a Liferay object definition its name, fields and relationships, for any other
 * item its identifying name and the sizes of its nested lists.
 *
 * @param attributes selected scalar properties (scope, status, storageType ...)
 * @param counts     number of nested elements, for example {@code objectActions: 3}
 */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record DataEntity(
        String name,
        String label,
        Map<String, String> attributes,
        List<DataField> fields,
        List<DataRelationship> relationships,
        Map<String, Integer> counts
) {
}
