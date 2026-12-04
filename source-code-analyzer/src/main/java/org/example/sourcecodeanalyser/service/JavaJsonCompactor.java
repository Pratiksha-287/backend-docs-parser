package org.example.sourcecodeanalyser.service;

import org.example.sourcecodeanalyser.model.JavaAnalysisResult;
import org.example.sourcecodeanalyser.model.JavaClassInfo;
import org.example.sourcecodeanalyser.model.JavaDependencyInfo;
import org.example.sourcecodeanalyser.model.JavaImportInfo;
import org.example.sourcecodeanalyser.model.JavaRelationshipInfo;
import org.example.sourcecodeanalyser.model.compact.CompactJavaAnalysis;
import org.example.sourcecodeanalyser.model.compact.CompactJavaClass;
import org.example.sourcecodeanalyser.model.compact.CompactJavaDependency;
import org.example.sourcecodeanalyser.model.compact.CompactJavaImport;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Builds the response form of the Java analysis. Pure and stateless: it reads the unchanged extraction model and
 * never modifies it, so other consumers of {@link JavaAnalysisResult} are unaffected.
 *
 * <p>Every reduction is lossless by construction:</p>
 * <ul>
 *   <li><b>annotationDetails</b> is not written. The extractor builds it from exactly the same class, method,
 *       field and constructor annotations that remain in their own records.</li>
 *   <li><b>Import dependency records</b> ({@code IMPORT}, {@code WILDCARD_IMPORT}, {@code STATIC_IMPORT}) are
 *       dropped only when the matching import exists and the record's type, name and source can be re-derived
 *       from it. Their category and line number move onto the import
 *       (unless {@code retainImportDetails} is false).</li>
 *   <li><b>sourceFile</b> is written only when it differs from the class's {@code fileMetadata.relativePath}.</li>
 *   <li><b>Exact duplicates</b> (every property equal) are written once. Records that differ in source, line,
 *       category or any other property are always kept.</li>
 *   <li>A {@code relationships} object without content is omitted.</li>
 * </ul>
 */
public class JavaJsonCompactor {

    private static final String IMPORT = "IMPORT";
    private static final String WILDCARD_IMPORT = "WILDCARD_IMPORT";
    private static final String STATIC_IMPORT = "STATIC_IMPORT";

    private final boolean retainImportDetails;

    public JavaJsonCompactor() {
        this(true);
    }

    /**
     * @param retainImportDetails {@code true}: the category and line number of every dropped import dependency
     *                            record are written on the import. {@code false}: they are not (smaller, but that
     *                            information is then no longer in the response).
     */
    public JavaJsonCompactor(boolean retainImportDetails) {
        this.retainImportDetails = retainImportDetails;
    }

    public CompactJavaAnalysis compact(JavaAnalysisResult result) {

        if (result == null) {
            return null;
        }

        List<CompactJavaClass> classes = new ArrayList<>();

        for (JavaClassInfo classInfo : orEmpty(result.getClasses())) {
            classes.add(compactClass(classInfo));
        }

        return new CompactJavaAnalysis(result.getTotalJavaFiles(), List.copyOf(classes), result.getTotalClasses());
    }

    private CompactJavaClass compactClass(JavaClassInfo classInfo) {

        String classPath = normalize(classInfo.getFileMetadata() == null
                ? null : classInfo.getFileMetadata().getRelativePath());

        List<JavaDependencyInfo> dependencies = new ArrayList<>(orEmpty(classInfo.getDependencies()));
        Set<JavaDependencyInfo> consumed = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

        // ---- imports, absorbing the dependency records that merely repeat them
        List<CompactJavaImport> imports = new ArrayList<>();

        for (JavaImportInfo anImport : orEmpty(classInfo.getImports())) {

            JavaDependencyInfo repeated = findRepeatedImportDependency(anImport, dependencies, consumed);

            if (repeated != null) {
                consumed.add(repeated);
            }

            imports.add(new CompactJavaImport(
                    anImport.getImportName(),
                    anImport.isStatic(),
                    anImport.isWildcard(),
                    repeated != null && retainImportDetails ? repeated.getDependencyCategory() : null,
                    repeated != null && retainImportDetails ? Integer.valueOf(repeated.getLineNumber()) : null));
        }

        // ---- dependencies: drop absorbed import records, drop repeated sourceFile, drop exact duplicates
        List<CompactJavaDependency> compactDependencies = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (JavaDependencyInfo dependency : dependencies) {

            if (consumed.contains(dependency)) {
                continue;
            }

            String sourceFile = normalize(dependency.getSourceFile());
            boolean sameFile = sourceFile == null || sourceFile.equals(classPath);

            CompactJavaDependency compact = new CompactJavaDependency(
                    dependency.getAnnotationName(),
                    dependency.getDependencyCategory(),
                    dependency.getDependencyName(),
                    dependency.getDependencyType(),
                    dependency.getInjectionType(),
                    dependency.getLineNumber(),
                    dependency.getSource(),
                    sameFile ? null : dependency.getSourceFile());

            if (seen.add(exactKey(compact))) {
                compactDependencies.add(compact);
            }
        }

        return new CompactJavaClass(
                classInfo.getPackageName(),
                classInfo.getClassName(),
                classInfo.getClassType(),
                classInfo.getAnnotations(),
                classInfo.getAnnotationAttributes(),
                classInfo.getJavadoc(),
                classInfo.getJavadocTags(),
                classInfo.getFileMetadata(),
                classInfo.getMethods(),
                classInfo.getFields(),
                classInfo.getConstructors(),
                hasContent(classInfo.getRelationships()) ? classInfo.getRelationships() : null,
                classInfo.getModifiers(),
                List.copyOf(imports),
                List.copyOf(compactDependencies),
                classInfo.getSourceLocation());
    }

    /**
     * Finds the not-yet-absorbed import dependency record for an import, but only when everything in it except
     * category and line number can be re-derived from the import itself. Otherwise the record stays.
     */
    private JavaDependencyInfo findRepeatedImportDependency(
            JavaImportInfo anImport, List<JavaDependencyInfo> dependencies, Set<JavaDependencyInfo> consumed) {

        String name = anImport.getImportName();
        String type;
        String source;
        String derivedName;

        if (anImport.isStatic()) {
            type = STATIC_IMPORT;
            source = "Static import: " + name;
            int lastDot = name.lastIndexOf('.');
            derivedName = !anImport.isWildcard() && lastDot > 0 ? name.substring(0, lastDot) : name;
        } else if (anImport.isWildcard()) {
            type = WILDCARD_IMPORT;
            source = "Wildcard import: " + name;
            derivedName = name;
        } else {
            type = IMPORT;
            source = "Import: " + name;
            derivedName = name;
        }

        for (JavaDependencyInfo dependency : dependencies) {

            if (consumed.contains(dependency)) {
                continue;
            }

            if (type.equals(dependency.getDependencyType())
                    && source.equals(dependency.getSource())
                    && derivedName.equals(dependency.getDependencyName())
                    && isBlank(dependency.getInjectionType())
                    && isBlank(dependency.getAnnotationName())) {
                return dependency;
            }
        }

        return null;
    }

    private boolean hasContent(JavaRelationshipInfo relationships) {
        return relationships != null
                && (!isBlank(relationships.getExtendedClass())
                || (relationships.getImplementedInterfaces() != null
                && !relationships.getImplementedInterfaces().isEmpty()));
    }

    private static String exactKey(CompactJavaDependency d) {
        return String.join("\u0000",
                String.valueOf(d.annotationName()), String.valueOf(d.dependencyCategory()),
                String.valueOf(d.dependencyName()), String.valueOf(d.dependencyType()),
                String.valueOf(d.injectionType()), String.valueOf(d.lineNumber()),
                String.valueOf(d.source()), String.valueOf(d.sourceFile()));
    }

    private static String normalize(String path) {
        return path == null || path.isBlank() ? null : path.replace('\\', '/');
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }
}
