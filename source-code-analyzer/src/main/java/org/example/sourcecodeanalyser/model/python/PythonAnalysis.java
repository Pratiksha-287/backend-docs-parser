package org.example.sourcecodeanalyser.model.python;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;

import java.util.List;

/**
 * Python code of one client extension.
 *
 * @param requirements package names from requirements*.txt
 * @param frameworks   frameworks recognised across all files of the extension
 * @param files        one entry per analysed .py file
 */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record PythonAnalysis(
        List<String> requirements,
        List<String> frameworks,
        List<PythonFileAnalysis> files
) {
}
