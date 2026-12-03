
package org.example.sourcecodeanalyser.model.clientextension;

import java.nio.file.Path;

public class ClientExtensionInfo {

    private final String extensionName;
    private final Path extensionPath;
    private final Path configurationFile;
    private final String relativeExtensionPath;

    public ClientExtensionInfo(
            String extensionName,
            Path extensionPath,
            Path configurationFile,
            String relativeExtensionPath
    ) {
        this.extensionName = extensionName;
        this.extensionPath = extensionPath;
        this.configurationFile = configurationFile;
        this.relativeExtensionPath = relativeExtensionPath;
    }

    // Backward-compatible constructor.
    public ClientExtensionInfo(
            String extensionName,
            Path extensionPath,
            Path configurationFile
    ) {
        this(extensionName, extensionPath, configurationFile, null);
    }

    public String getExtensionName() {
        return extensionName;
    }

    public Path getExtensionPath() {
        return extensionPath;
    }

    public Path getConfigurationFile() {
        return configurationFile;
    }

    public String getRelativeExtensionPath() {
        return relativeExtensionPath;
    }
}
