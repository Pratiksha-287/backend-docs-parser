package org.example.sourcecodeanalyser.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import java.util.List;
import java.util.Map;

/**
 * One file of the split output. The analysis sections are the existing {@link RepositoryAnalysisResult} properties,
 * written unchanged (unwrapped), so a split file looks exactly like the single JSON restricted to its content.
 *
 * <p>The main document carries {@code detailedAnalysisReferences}; a detailed document carries
 * {@code detailedAnalysisGroup} and {@code mainAnalysisFile} so it can be read on its own.</p>
 */

@JsonPropertyOrder({"detailedAnalysisReferences", "otherRepositoryInformation",
        "detailedAnalysisGroup", "mainAnalysisFile"})
public class SplitJsonDocument {

    /** Where a group's detailed analysis lives. Paths are relative to the output directory / repository root. */
    public record Reference(
            String groupName,
            String outputFile,
            String relativePath,
            List<String> sourceFolders,
            String description,
            Map<String, Integer> analysisSummary,
            Map<String, Integer> fileCountsByType) {
    }

    public record OtherInformation(String description) {
    }

    private final RepositoryAnalysisResult analysis;
    private final List<Reference> detailedAnalysisReferences;
    private final OtherInformation otherRepositoryInformation;
    private final Reference detailedAnalysisGroup;
    private final String mainAnalysisFile;

    private SplitJsonDocument(RepositoryAnalysisResult analysis, List<Reference> references,
                              OtherInformation other, Reference group, String mainFile) {
        this.analysis = analysis;
        this.detailedAnalysisReferences = references;
        this.otherRepositoryInformation = other;
        this.detailedAnalysisGroup = group;
        this.mainAnalysisFile = mainFile;
    }

    public static SplitJsonDocument main(RepositoryAnalysisResult analysis, List<Reference> references) {
        return new SplitJsonDocument(analysis, List.copyOf(references), new OtherInformation(
                "Remaining repository information and analysis of folders that are not part of a detailed analysis file. "
                        + "Detailed analysis of the folders listed in detailedAnalysisReferences is only in the referenced files "
                        + "(relativePath, relative to the directory of this file); fileDiscovery counts cover the whole repository."),
                null, null);
    }

    public static SplitJsonDocument detail(RepositoryAnalysisResult analysis, Reference group, String mainFile) {
        return new SplitJsonDocument(analysis, null, null, group, mainFile);
    }

    @JsonUnwrapped
    public RepositoryAnalysisResult getAnalysis() {
        return analysis;
    }

    /** Always written on the main document, even when empty (no groups configured). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public List<Reference> getDetailedAnalysisReferences() {
        return detailedAnalysisReferences;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public OtherInformation getOtherRepositoryInformation() {
        return otherRepositoryInformation;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public Reference getDetailedAnalysisGroup() {
        return detailedAnalysisGroup;
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public String getMainAnalysisFile() {
        return mainAnalysisFile;
    }
}
