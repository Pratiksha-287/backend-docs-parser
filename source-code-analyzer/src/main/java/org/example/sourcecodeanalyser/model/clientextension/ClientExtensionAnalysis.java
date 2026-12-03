
package org.example.sourcecodeanalyser.model.clientextension;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class ClientExtensionAnalysis {

    private String extensionName;

    private String extensionPath;

    private List<ClientExtensionConfiguration> configurations;

    private List<AssembleInfo> assemble;

    private List<FrontendFileAnalysis> frontendFiles;

    public ClientExtensionAnalysis(
            String extensionName,
            String extensionPath,
            List<ClientExtensionConfiguration> configurations,
            List<AssembleInfo> assemble,
            List<FrontendFileAnalysis> frontendFiles
    ) {
        this.extensionName = extensionName;
        this.extensionPath = extensionPath;
        this.configurations = configurations;
        this.assemble = assemble;
        this.frontendFiles = frontendFiles;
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
}
