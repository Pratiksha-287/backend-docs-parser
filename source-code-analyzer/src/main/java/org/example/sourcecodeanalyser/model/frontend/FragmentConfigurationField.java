
package org.example.sourcecodeanalyser.model.frontend;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;

/**
 * One setting of a fragment, from the {@code fields} of a {@code fieldSets} entry in the fragment's
 * {@code configuration.json}. These are the settings an administrator sees when configuring the fragment.
 *
 * @param name            internal name of the setting (what the fragment code reads)
 * @param label           text shown to the administrator (can be a language key)
 * @param description     help text, when given
 * @param type            input type, for example {@code text}, {@code select}, {@code checkbox}, {@code colorPalette}
 * @param dataType        data type of the value, for example {@code string}, {@code int}, {@code bool}
 * @param defaultValue    default value as written (string, number or boolean); a default of {@code false} is kept
 * @param typeOptions     type specific options as written, for example {@code validValues} of a select
 * @param otherProperties any further property of the field that this model has no dedicated place for
 */
@JsonInclude(
        value = JsonInclude.Include.CUSTOM,
        valueFilter = FrontendOmit.class
)
public record FragmentConfigurationField(
        String name,
        String label,
        String description,
        String type,
        String dataType,
        Object defaultValue,
        Map<String, Object> typeOptions,
        Map<String, Object> otherProperties
) {
}
