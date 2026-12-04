package org.example.sourcecodeanalyser.analyzer;

import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.ArrayInitializerExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MemberValuePair;
import com.github.javaparser.ast.expr.NormalAnnotationExpr;
import com.github.javaparser.ast.expr.SingleMemberAnnotationExpr;
import com.github.javaparser.ast.nodeTypes.NodeWithAnnotations;
import com.github.javaparser.ast.nodeTypes.NodeWithJavadoc;
import com.github.javaparser.javadoc.Javadoc;
import com.github.javaparser.javadoc.JavadocBlockTag;
import org.example.sourcecodeanalyser.model.JavaAnnotationValue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Reads the two kinds of written documentation that the plain structure extraction does not carry: Javadoc comments
 * and the values inside annotations. Both are read from the syntax tree, nothing is guessed; a node without them
 * gives {@code null} / an empty list. Never throws: an unreadable comment falls back to its raw text or is skipped.
 */
public final class JavaSourceDocumentation {

    private JavaSourceDocumentation() {
    }

    /** Description part of the Javadoc comment (inline tags such as {@code {@link X}} are kept as written), or null. */
    public static String javadoc(NodeWithJavadoc<?> node) {
        try {
            Optional<Javadoc> javadoc = node.getJavadoc();
            if (javadoc.isPresent()) {
                String text = javadoc.get().getDescription().toText().trim();
                return text.isEmpty() ? null : text;
            }
            return null;
        } catch (RuntimeException exception) {
            return node.getJavadocComment()
                    .map(comment -> comment.getContent().trim())
                    .filter(text -> !text.isEmpty())
                    .orElse(null);
        }
    }

    /** Block tags of the Javadoc comment as written, for example {@code @param id the customer id}. */
    public static List<String> javadocTags(NodeWithJavadoc<?> node) {
        try {
            Optional<Javadoc> javadoc = node.getJavadoc();
            if (javadoc.isEmpty()) {
                return List.of();
            }
            List<String> tags = new ArrayList<>();
            for (JavadocBlockTag tag : javadoc.get().getBlockTags()) {
                StringBuilder text = new StringBuilder("@").append(tag.getTagName());
                tag.getName().ifPresent(name -> text.append(' ').append(name));
                String content = tag.getContent().toText().trim();
                if (!content.isEmpty()) {
                    text.append(' ').append(content);
                }
                tags.add(text.toString());
            }
            return List.copyOf(tags);
        } catch (RuntimeException exception) {
            return List.of();
        }
    }

    /** One entry per annotation that has attributes; marker annotations are not listed (they have no values). */
    public static List<JavaAnnotationValue> annotationAttributes(NodeWithAnnotations<?> node) {
        List<JavaAnnotationValue> values = new ArrayList<>();
        for (AnnotationExpr annotation : node.getAnnotations()) {
            Map<String, Object> attributes = new LinkedHashMap<>();
            if (annotation instanceof NormalAnnotationExpr normal) {
                for (MemberValuePair pair : normal.getPairs()) {
                    attributes.put(pair.getNameAsString(), value(pair.getValue()));
                }
            } else if (annotation instanceof SingleMemberAnnotationExpr single) {
                attributes.put("value", value(single.getMemberValue()));
            }
            if (!attributes.isEmpty()) {
                values.add(new JavaAnnotationValue(annotation.getNameAsString(), attributes));
            }
        }
        return List.copyOf(values);
    }

    private static Object value(Expression expression) {
        if (expression instanceof ArrayInitializerExpr array) {
            List<String> elements = new ArrayList<>();
            for (Expression element : array.getValues()) {
                elements.add(source(element));
            }
            return List.copyOf(elements);
        }
        return source(expression);
    }

    private static String source(Expression expression) {
        // source text on one line; line breaks of multi-line expressions are folded into a single space
        return expression.toString().replaceAll("\\R\\s*", " ").trim();
    }
}
