
package org.example.sourcecodeanalyser.model;

import java.util.List;

public class JavaMethodInfo {

    private String methodName;
    private String returnType;
    private List<String> parameters;
    private List<String> annotations;
    private List<String> modifiers;
    private int startLine;
    private int endLine;

    public JavaMethodInfo(
            String methodName,
            String returnType,
            List<String> parameters,
            List<String> annotations,
            List<String> modifiers,
            int startLine,
            int endLine) {

        this.methodName = methodName;
        this.returnType = returnType;
        this.parameters = parameters;
        this.annotations = annotations;
        this.modifiers = modifiers;
        this.startLine = startLine;
        this.endLine = endLine;
    }

    public String getMethodName() {
        return methodName;
    }

    public String getReturnType() {
        return returnType;
    }

    public List<String> getParameters() {
        return parameters;
    }

    public List<String> getAnnotations() {
        return annotations;
    }

    public List<String> getModifiers() {
        return modifiers;
    }

    public int getStartLine() {
        return startLine;
    }

    public int getEndLine() {
        return endLine;
    }

    private String javadoc;
    private List<String> javadocTags;
    private List<JavaAnnotationValue> annotationAttributes;

    /** Description text of the Javadoc comment, or {@code null} when there is none. */
    public String getJavadoc() {
        return javadoc;
    }

    public void setJavadoc(String javadoc) {
        this.javadoc = javadoc;
    }

    /** Block tags of the Javadoc comment, each as written ({@code @param name text}, {@code @return text}, ...). */
    public List<String> getJavadocTags() {
        return javadocTags;
    }

    public void setJavadocTags(List<String> javadocTags) {
        this.javadocTags = javadocTags;
    }

    /** Attribute values of the annotations that have any (see {@link JavaAnnotationValue}). */
    public List<JavaAnnotationValue> getAnnotationAttributes() {
        return annotationAttributes;
    }

    public void setAnnotationAttributes(List<JavaAnnotationValue> annotationAttributes) {
        this.annotationAttributes = annotationAttributes;
    }
}
