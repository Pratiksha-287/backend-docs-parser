package org.example.sourcecodeanalyser.model.frontend;

import java.util.Collection;
import java.util.Map;

/**
 * Jackson value filter used ONLY by frontend model classes
 * ({@code @JsonInclude(value = CUSTOM, valueFilter = FrontendOmit.class)}).
 *
 * <p>Jackson omits a property when {@link #equals(Object)} returns {@code true}.
 * Omitted: null, empty strings, empty collections/maps and boolean {@code false}.
 * Never omitted: numbers (including {@code 0}), the strings {@code "0"} / {@code "false"},
 * and boolean {@code true}.</p>
 *
 * <p>Java analysis classes do not reference this filter, so Java JSON is unaffected.</p>
 */
public final class FrontendOmit {

    @Override
    public boolean equals(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof Boolean flag) {
            return !flag;
        }
        if (value instanceof CharSequence text) {
            return text.length() == 0;
        }
        if (value instanceof Collection<?> collection) {
            return collection.isEmpty();
        }
        if (value instanceof Map<?, ?> map) {
            return map.isEmpty();
        }
        return false;
    }

    @Override
    public int hashCode() {
        return 1;
    }
}
