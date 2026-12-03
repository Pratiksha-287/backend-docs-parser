
package org.example.sourcecodeanalyser.analyzer.clientextension;

import org.example.sourcecodeanalyser.extractor.ClientExtensionExtractor;
import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionAnalysis;
import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionExtractionResult;
import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionInfo;
import org.example.sourcecodeanalyser.service.FrontendFileAnalysisService;
import org.springframework.stereotype.Service;

@Service
public class ClientExtensionAnalyzer {

    private final ClientExtensionExtractor clientExtensionExtractor;
    private final FrontendFileAnalysisService frontendFileAnalysisService;

    public ClientExtensionAnalyzer(
            ClientExtensionExtractor clientExtensionExtractor,
            FrontendFileAnalysisService frontendFileAnalysisService
    ) {
        this.clientExtensionExtractor = clientExtensionExtractor;
        this.frontendFileAnalysisService = frontendFileAnalysisService;
    }

    public ClientExtensionAnalysis analyze(
            ClientExtensionInfo extensionInfo
    ) {

        // 1. Extract client-extension.yaml information.
        ClientExtensionExtractionResult extractionResult =
                clientExtensionExtractor.extract(extensionInfo);

        // 2. Analyze frontend files inside this extension.
        var frontendFiles =
                frontendFileAnalysisService.analyzeExtension(
                        extensionInfo.getExtensionPath()
                );

        // 3. Preserve the repository-relative extension root.
        return new ClientExtensionAnalysis(
                extensionInfo.getExtensionName(),
                extensionInfo.getRelativeExtensionPath(),
                extractionResult.getConfigurations(),
                extractionResult.getAssemble(),
                frontendFiles
        );
    }
}
