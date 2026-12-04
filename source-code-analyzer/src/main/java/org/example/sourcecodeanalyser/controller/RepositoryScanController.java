
package org.example.sourcecodeanalyser.controller;

import org.example.sourcecodeanalyser.dto.RepositoryScanRequest;
import org.example.sourcecodeanalyser.model.RepositoryAnalysisResult;
import org.example.sourcecodeanalyser.service.RepositoryAnalysisService;
import org.example.sourcecodeanalyser.service.SplitJsonOutputService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.file.Path;

@RestController
@RequestMapping("/api/analyzer")
public class RepositoryScanController {

    private final RepositoryAnalysisService repositoryAnalysisService;

    private final SplitJsonOutputService splitJsonOutputService;

    public RepositoryScanController(
            RepositoryAnalysisService repositoryAnalysisService,
            SplitJsonOutputService splitJsonOutputService) {

        this.repositoryAnalysisService = repositoryAnalysisService;
        this.splitJsonOutputService = splitJsonOutputService;
    }

    @PostMapping("/scan")
    public Object analyzeRepository(
            @Valid @RequestBody RepositoryScanRequest request)
            throws IOException {

        Path repositoryPath = Path.of(request.getRepositoryPath());

        RepositoryAnalysisResult result =
                repositoryAnalysisService.analyzeRepository(repositoryPath);

        // analyzer.output.split-json.enabled=false (default): the complete single JSON, exactly as before.
        // true: the same analysis, written as a main file plus detailed files; the main document is returned.
        if (splitJsonOutputService.isEnabled()) {
            return splitJsonOutputService.generate(result);
        }

        return result;
    }
}
