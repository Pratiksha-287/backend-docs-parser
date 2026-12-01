package org.example.sourcecodeanalyser.model.compact;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.FileAnalysisMetadata;
import org.example.sourcecodeanalyser.model.JavaConstructorInfo;
import org.example.sourcecodeanalyser.model.JavaFieldInfo;
import org.example.sourcecodeanalyser.model.JavaMethodInfo;
import org.example.sourcecodeanalyser.model.JavaRelationshipInfo;
import org.example.sourcecodeanalyser.model.SourceLocation;

import java.util.List;

/**
 * Same properties as {@code JavaClassInfo} except that
 * {@code annotationDetails} is not written (every entry is already present in the class, method, field and
 * constructor {@code annotations}), {@code relationships} is absent when the class neither extends nor
 * implements anything, and {@code imports} / {@code dependencies} use their compact forms.
 * Methods, fields, constructors, file metadata and source location are the unchanged extraction objects.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record CompactJavaClass(
        String packageName,
        String className,
        String classType,
        List<String> annotations,
        FileAnalysisMetadata fileMetadata,
        List<JavaMethodInfo> methods,
        List<JavaFieldInfo> fields,
        List<JavaConstructorInfo> constructors,
        JavaRelationshipInfo relationships,
        List<String> modifiers,
        List<CompactJavaImport> imports,
        List<CompactJavaDependency> dependencies,
        SourceLocation sourceLocation
) {
}
