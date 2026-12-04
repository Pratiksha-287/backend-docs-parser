
package org.example.sourcecodeanalyser.model.clientextension;

import com.fasterxml.jackson.annotation.JsonInclude;

import org.example.sourcecodeanalyser.model.python.PythonAnalysis;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class ClientExtensionAnalysis {

    private String extensionName;

    private String extensionPath;

    private List<ClientExtensionConfiguration> configurations;

    private List<AssembleInfo> assemble;

    private List<FrontendFileAnalysis> frontendFiles;

    /** Content of the extension's JSON files (batch data, object definitions ...); null when there are none. */
    private List<ClientExtensionDataFile> dataFiles;

    /** Python code of the extension; null when it has none. */
    private PythonAnalysis python;

    public ClientExtensionAnalysis(
            String extensionName,
            String extensionPath,
            List<ClientExtensionConfiguration> configurations,
            List<AssembleInfo> assemble,
            List<FrontendFileAnalysis> frontendFiles,
            List<ClientExtensionDataFile> dataFiles,
            PythonAnalysis python
    ) {
        this.extensionName = extensionName;
        this.extensionPath = extensionPath;
        this.configurations = configurations;
        this.assemble = assemble;
        this.frontendFiles = frontendFiles;
        this.dataFiles = dataFiles == null || dataFiles.isEmpty() ? null : dataFiles;
        this.python = python;
    }

    public ClientExtensionAnalysis(
            String extensionName,
            String extensionPath,
            List<ClientExtensionConfiguration> configurations,
            List<AssembleInfo> assemble,
            List<FrontendFileAnalysis> frontendFiles
    ) {
        this(extensionName, extensionPath, configurations, assemble, frontendFiles, null, null);
    }

    // Backward-compatible constructor for existing callers and tests.
    public ClientExtensionAnalysis(
            String extensionName,
            List<ClientExtensionConfiguration> configurations,
            List<AssembleInfo> assemble,
            List<FrontendFileAnalysis> frontendFiles
    ) {
        this(
                extensionName,
                null,
                configurations,
                assemble,
                frontendFiles
        );
    }

    public String getExtensionName() {
        return extensionName;
    }

    public String getExtensionPath() {
        return extensionPath;
    }

    public List<ClientExtensionConfiguration> getConfigurations() {
        return configurations;
    }

    public List<AssembleInfo> getAssemble() {
        return assemble;
    }

    public List<FrontendFileAnalysis> getFrontendFiles() {
        return frontendFiles;
    }

    public List<ClientExtensionDataFile> getDataFiles() {
        return dataFiles;
    }

    public PythonAnalysis getPython() {
        return python;
    }
}
