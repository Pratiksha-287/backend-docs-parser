package org.example.sourcecodeanalyser.model.frontend;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Map;

/**
 * A group of settings in a fragment's {@code configuration.json} ({@code fieldSets} entry).
 *
 * @param name            name of the group, when given
 * @param label           heading of the group
 * @param fields          the settings of the group, in file order
 * @param otherProperties any further property of the group
 */
@JsonInclude(
        value = JsonInclude.Include.CUSTOM,
        valueFilter = FrontendOmit.class
)
public record FragmentConfigurationFieldSet(
        String name,
        String label,
        List<FragmentConfigurationField> fields,
        Map<String, Object> otherProperties
) {
}
