package org.example.sourcecodeanalyser.java;

import com.github.javaparser.StaticJavaParser;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import org.example.sourcecodeanalyser.analyzer.JavaSourceDocumentation;
import org.example.sourcecodeanalyser.model.JavaAnnotationValue;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaSourceDocumentationTest {

    private static final String SOURCE = """
            package com.acme;

            /**
             * Sends the nightly invoice mail. See {@link Mailer}.
             *
             * @author Jane
             */
            @Component(
                    immediate = true,
                    property = {"javax.portlet.name=acme", "javax.portlet.display-category=category.sample"},
                    service = Mailer.class)
            @Deprecated
            public class InvoiceMailer {

                /** Timeout in seconds. */
                @Meta.AD(name = "timeout", required = false)
                private int timeout;

                private String plain;

                /**
                 * Sends one mail.
                 *
                 * @param id the invoice id
                 * @return true when sent
                 */
                @Path("/send")
                @Override
                public boolean send(long id) {
                    return true;
                }

                public void undocumented() {
                }
            }
            """;

    private static ClassOrInterfaceDeclaration type() {
        CompilationUnit unit = StaticJavaParser.parse(SOURCE);
        return unit.getClassByName("InvoiceMailer").orElseThrow();
    }

    @Test
    void classJavadocKeepsTheDescriptionAndTheBlockTagsSeparately() {
        ClassOrInterfaceDeclaration type = type();

        assertEquals("Sends the nightly invoice mail. See {@link Mailer}.", JavaSourceDocumentation.javadoc(type));
        assertEquals(List.of("@author Jane"), JavaSourceDocumentation.javadocTags(type));
    }

    @Test
    void methodJavadocTagsAreWrittenAsInTheSource() {
        MethodDeclaration send = type().getMethodsByName("send").get(0);

        assertEquals("Sends one mail.", JavaSourceDocumentation.javadoc(send));
        assertEquals(List.of("@param id the invoice id", "@return true when sent"),
                JavaSourceDocumentation.javadocTags(send));
    }

    @Test
    void fieldJavadocIsRead() {
        FieldDeclaration timeout = type().getFieldByName("timeout").orElseThrow();

        assertEquals("Timeout in seconds.", JavaSourceDocumentation.javadoc(timeout));
    }

    @Test
    void nodesWithoutJavadocGiveNullAndNoTags() {
        MethodDeclaration undocumented = type().getMethodsByName("undocumented").get(0);
        FieldDeclaration plain = type().getFieldByName("plain").orElseThrow();

        assertNull(JavaSourceDocumentation.javadoc(undocumented));
        assertTrue(JavaSourceDocumentation.javadocTags(undocumented).isEmpty());
        assertNull(JavaSourceDocumentation.javadoc(plain));
    }

    @Test
    void annotationValuesKeepSourceTextAndArraysAndSkipMarkerAnnotations() {
        List<JavaAnnotationValue> values = JavaSourceDocumentation.annotationAttributes(type());

        // @Deprecated is a marker annotation without values, so only @Component is listed
        assertEquals(1, values.size());
        JavaAnnotationValue component = values.get(0);
        assertEquals("Component", component.annotationName());
        Map<String, Object> attributes = component.attributes();
        assertEquals("true", attributes.get("immediate"));
        assertEquals("Mailer.class", attributes.get("service"));
        assertEquals(List.of("\"javax.portlet.name=acme\"", "\"javax.portlet.display-category=category.sample\""),
                attributes.get("property"));
        // source order is kept
        assertEquals(List.of("immediate", "property", "service"), List.copyOf(attributes.keySet()));
    }

    @Test
    void singleUnnamedValueIsWrittenUnderValue() {
        MethodDeclaration send = type().getMethodsByName("send").get(0);

        List<JavaAnnotationValue> values = JavaSourceDocumentation.annotationAttributes(send);

        assertEquals(1, values.size()); // @Override has no values
        assertEquals("Path", values.get(0).annotationName());
        assertEquals(Map.of("value", "\"/send\""), values.get(0).attributes());
    }

    @Test
    void fieldAnnotationAttributesAreRead() {
        FieldDeclaration timeout = type().getFieldByName("timeout").orElseThrow();

        List<JavaAnnotationValue> values = JavaSourceDocumentation.annotationAttributes(timeout);

        assertEquals("Meta.AD", values.get(0).annotationName());
        assertEquals("\"timeout\"", values.get(0).attributes().get("name"));
        assertEquals("false", values.get(0).attributes().get("required"));
    }
}
