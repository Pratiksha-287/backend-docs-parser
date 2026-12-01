package org.example.sourcecodeanalyser.model.frontend;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record ImportExportAnalysis(
        List<ImportInfo> imports,
        List<ExportInfo> exports
) {

    /**
     * An import. {@code loader} is absent for a static ES import and {@code "require"} / {@code "dynamic"}
     * for CommonJS {@code require()} and {@code import()} calls. {@code specifiers} (a text rendering of
     * {@code structuredSpecifiers}) is kept for in-process use but is not serialized.
     */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record ImportInfo(
            String source,
            @JsonIgnore List<String> specifiers,
            boolean typeOnly,
            List<ImportSpecifierInfo> structuredSpecifiers,
            String loader
    ) {
        public ImportInfo(String source, List<String> specifiers, boolean typeOnly,
                          List<ImportSpecifierInfo> structuredSpecifiers) {
            this(source, specifiers, typeOnly, structuredSpecifiers, null);
        }

        // Backward-compatible constructor.
        public ImportInfo(String source, List<String> specifiers, boolean typeOnly) {
            this(source, specifiers, typeOnly, List.of(), null);
        }
    }

    /** {@code importedName} is absent when it equals {@code localName}. */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record ImportSpecifierInfo(
            String kind,
            String importedName,
            String localName
    ) {
        /** The name as exported by the source module. */
        @JsonIgnore
        public String effectiveImportedName() {
            return importedName != null ? importedName : localName;
        }
    }

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record ExportInfo(
            String kind,
            String source,
            List<String> names,
            boolean typeOnly
    ) {
    }
}
