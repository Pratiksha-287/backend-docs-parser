package org.example.sourcecodeanalyser.model.compact;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Response form of {@code JavaAnalysisResult}. It is produced from the unchanged extraction model by
 * {@link org.example.sourcecodeanalyser.service.JavaJsonCompactor}; see docs/java-json-compaction.md.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record CompactJavaAnalysis(
        int totalJavaFiles,
        List<CompactJavaClass> classes,
        int totalClasses
) {
}
