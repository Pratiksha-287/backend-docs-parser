package org.example.sourcecodeanalyser.model.liferay;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;

import java.util.List;
import java.util.Map;

/**
 * A Liferay language bundle: {@code Language.properties} plus its translations ({@code Language_xx.properties}) in the
 * same folder. Only the default file is described; translations appear in {@code locales}.
 *
 * @param keyCount   number of keys in the default file
 * @param groups     key prefix (text before the first dot or dash) to number of keys, largest first
 * @param sample     the first keys with their values, to show the wording and naming style
 * @param otherKeys  names of the remaining keys (those not in {@code sample}), so the bundle lists every key of the
 *                   default file exactly once; this is why Language.properties is not repeated under configurationFiles
 * @param locales    locales that have a translation file
 */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record LanguageFileAnalysis(
        String filePath,
        int keyCount,
        Map<String, Integer> groups,
        Map<String, String> sample,
        List<String> otherKeys,
        List<String> locales,
        String errorMessage
) {

    /** Same as the canonical constructor, for a bundle without separate {@code otherKeys}. */
    public LanguageFileAnalysis(
            String filePath,
            int keyCount,
            Map<String, Integer> groups,
            Map<String, String> sample,
            List<String> locales,
            String errorMessage) {
        this(filePath, keyCount, groups, sample, null, locales, errorMessage);
    }
}
