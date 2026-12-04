package org.example.sourcecodeanalyser.model;

import java.util.Map;

/**
 * The values written in one annotation, for example {@code @Component(service = X.class, property = {"a=b"})}.
 * Only annotations that actually have attributes get an entry (a marker annotation such as {@code @Override} is
 * already named in {@code annotations}). Values are source text: a string literal keeps its quotes, a constant or
 * class literal is written as in the source, and an array value is a list with one source text per element.
 * A single unnamed value, as in {@code @Path("/x")}, is written under the name {@code value}.
 *
 * @param annotationName the same name that appears in the matching {@code annotations} list
 * @param attributes     attribute name to value (a {@code String}, or a {@code List<String>} for arrays), in source order
 */
public record JavaAnnotationValue(String annotationName, Map<String, Object> attributes) {
}
