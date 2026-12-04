package org.example.sourcecodeanalyser.service;

import org.example.sourcecodeanalyser.analyzer.liferay.LanguageBundleAnalyzer;
import org.example.sourcecodeanalyser.model.configuration.ConfigurationFileAnalysis;
import org.example.sourcecodeanalyser.model.liferay.LanguageFileAnalysis;
import org.example.sourcecodeanalyser.model.liferay.LiferayAssets;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Keeps one description per file. A default language file ({@code Language.properties}) is described in
 * {@code liferayAssets.languageBundles}, which holds every key of the file (sample with values plus the names of
 * the other keys), so the same file is not repeated under {@code configurationFiles}.
 */
public final class ConfigurationFileDeduplicator {

    private ConfigurationFileDeduplicator() {
    }

    /**
     * Drops the entries of default language files that a readable language bundle already describes. Translation
     * files ({@code Language_xx.properties}), bundles that could not be read, and every other configuration file
     * stay untouched, so no key is lost.
     */
    public static List<ConfigurationFileAnalysis> withoutLanguageBundleFiles(
            List<ConfigurationFileAnalysis> configurationFiles,
            LiferayAssets liferayAssets) {

        if (configurationFiles == null || liferayAssets == null || liferayAssets.languageBundles() == null
                || liferayAssets.languageBundles().isEmpty()) {
            return configurationFiles;
        }

        Set<String> described = new HashSet<>();
        for (LanguageFileAnalysis bundle : liferayAssets.languageBundles()) {
            if (bundle.errorMessage() != null || bundle.filePath() == null) {
                continue; // unreadable bundle: the configuration entry is the only record of the keys
            }
            String path = normalize(bundle.filePath());
            if (LanguageBundleAnalyzer.isDefaultFile(path.substring(path.lastIndexOf('/') + 1))) {
                described.add(path);
            }
        }

        return configurationFiles.stream()
                .filter(file -> !described.contains(normalize(file.getFilePath())))
                .toList();
    }

    private static String normalize(String path) {
        return path.replace('\\', '/');
    }
}
