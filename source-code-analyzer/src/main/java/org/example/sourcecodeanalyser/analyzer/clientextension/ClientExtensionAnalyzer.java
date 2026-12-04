
package org.example.sourcecodeanalyser.analyzer.clientextension;

import org.example.sourcecodeanalyser.extractor.ClientExtensionExtractor;
import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionAnalysis;
import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionExtractionResult;
import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionInfo;
import org.example.sourcecodeanalyser.service.FrontendFileAnalysisService;
import org.example.sourcecodeanalyser.service.PythonFileAnalysisService;
import org.springframework.stereotype.Service;

@Service
public class ClientExtensionAnalyzer {

    private final ClientExtensionExtractor clientExtensionExtractor;
    private final FrontendFileAnalysisService frontendFileAnalysisService;
    private final ClientExtensionJsonAnalyzer jsonAnalyzer;
    private final PythonFileAnalysisService pythonFileAnalysisService;

    public ClientExtensionAnalyzer(
            ClientExtensionExtractor clientExtensionExtractor,
            FrontendFileAnalysisService frontendFileAnalysisService,
            ClientExtensionJsonAnalyzer jsonAnalyzer,
            PythonFileAnalysisService pythonFileAnalysisService
    ) {
        this.clientExtensionExtractor = clientExtensionExtractor;
        this.frontendFileAnalysisService = frontendFileAnalysisService;
        this.jsonAnalyzer = jsonAnalyzer;
        this.pythonFileAnalysisService = pythonFileAnalysisService;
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

        // 3. Read the JSON files (batch data, object definitions, site initializer content).
        var dataFiles = jsonAnalyzer.analyze(extensionInfo.getExtensionPath());

        // 4. Analyze Python code (ANTLR parse tree) and requirements.
        var python = pythonFileAnalysisService.analyzeExtension(extensionInfo.getExtensionPath());

        // 5. Preserve the repository-relative extension root.
        return new ClientExtensionAnalysis(
                extensionInfo.getExtensionName(),
                extensionInfo.getRelativeExtensionPath(),
                extractionResult.getConfigurations(),
                extractionResult.getAssemble(),
                frontendFiles,
                dataFiles,
                python
        );
    }
}
