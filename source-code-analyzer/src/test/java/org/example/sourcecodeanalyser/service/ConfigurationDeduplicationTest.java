package org.example.sourcecodeanalyser.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.sourcecodeanalyser.analyzer.liferay.LanguageBundleAnalyzer;
import org.example.sourcecodeanalyser.model.configuration.ConfigurationFileAnalysis;
import org.example.sourcecodeanalyser.model.configuration.ConfigurationKeyAnalysis;
import org.example.sourcecodeanalyser.model.liferay.LanguageFileAnalysis;
import org.example.sourcecodeanalyser.model.liferay.LiferayAssets;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigurationDeduplicationTest {

    private final ObjectMapper mapper = new ObjectMapper().setSerializationInclusion(JsonInclude.Include.NON_EMPTY);

    private static ConfigurationFileAnalysis file(String path, List<String> keys, List<ConfigurationKeyAnalysis> details) {
        return new ConfigurationFileAnalysis(path, "PROPERTIES", keys, details, List.of(), "COMMON", "PARSED", List.of());
    }

    private static ConfigurationKeyAnalysis detail(String name) {
        return new ConfigurationKeyAnalysis(name, null, null, false, false);
    }

    // ------------------------------------------------------------ keys vs keyDetails

    @Test
    void keysAreNotWrittenWhenKeyDetailsAlreadyNameThem() throws Exception {
        ConfigurationFileAnalysis analysis = file("a.properties", List.of("one", "two"),
                List.of(detail("one"), detail("two")));

        JsonNode json = mapper.valueToTree(analysis);

        assertFalse(json.has("keys"));
        assertEquals("one", json.get("keyDetails").get(0).get("name").asText());
        assertEquals("two", json.get("keyDetails").get(1).get("name").asText());
        // the list is still available in code
        assertEquals(List.of("one", "two"), analysis.keys());
    }

    @Test
    void keysAreStillWrittenWhenThereAreNoKeyDetails() {
        JsonNode json = mapper.valueToTree(file("a.properties", List.of("one", "two"), List.of()));

        assertEquals(2, json.get("keys").size());
    }

    @Test
    void keysAreStillWrittenWhenKeyDetailsNameOtherKeys() {
        JsonNode json = mapper.valueToTree(file("a.properties", List.of("one", "two"),
                List.of(detail("one"), detail("other"))));

        assertEquals(2, json.get("keys").size());
    }

    // ------------------------------------------------------------ Language.properties

    private static LiferayAssets assets(LanguageFileAnalysis... bundles) {
        return LiferayAssets.of(List.of(), List.of(), List.of(bundles), List.of());
    }

    private static LanguageFileAnalysis bundle(String path) {
        return new LanguageBundleAnalyzer().analyze(path, "a=A\nb=B\n", List.of());
    }

    @Test
    void defaultLanguageFileDescribedByABundleIsNotRepeatedInConfigurationFiles() {
        ConfigurationFileAnalysis language = file("modules/x/content/Language.properties", List.of("a", "b"), List.of());
        ConfigurationFileAnalysis other = file("modules/x/portlet.properties", List.of("c"), List.of());

        List<ConfigurationFileAnalysis> result = ConfigurationFileDeduplicator.withoutLanguageBundleFiles(
                List.of(language, other), assets(bundle("modules/x/content/Language.properties")));

        assertEquals(List.of(other), result);
    }

    @Test
    void translationsUnreadableBundlesAndOtherFilesStay() {
        ConfigurationFileAnalysis translation =
                file("modules/x/content/Language_es.properties", List.of("a"), List.of());
        ConfigurationFileAnalysis unreadable = file("modules/y/content/Language.properties", List.of("a"), List.of());
        ConfigurationFileAnalysis unrelated = file("modules/z/content/Language.properties", List.of("a"), List.of());

        List<ConfigurationFileAnalysis> result = ConfigurationFileDeduplicator.withoutLanguageBundleFiles(
                List.of(translation, unreadable, unrelated),
                assets(bundle("modules/x/content/Language.properties"),
                        new LanguageBundleAnalyzer().failed("modules/y/content/Language.properties", "Unreadable file")));

        assertEquals(List.of(translation, unreadable, unrelated), result);
    }

    @Test
    void withoutAnyBundleTheListIsReturnedAsIs() {
        List<ConfigurationFileAnalysis> files =
                List.of(file("modules/x/content/Language.properties", List.of("a"), List.of()));

        assertSame(files, ConfigurationFileDeduplicator.withoutLanguageBundleFiles(files, null));
        assertSame(files, ConfigurationFileDeduplicator.withoutLanguageBundleFiles(files, assets()));
    }

    @Test
    void bundleListsEveryKeyOnceSampleWithValuesAndTheRestByName() {
        StringBuilder content = new StringBuilder();
        for (int i = 0; i < 45; i++) {
            content.append("key-").append(i).append("=Value ").append(i).append('\n');
        }

        LanguageFileAnalysis bundle =
                new LanguageBundleAnalyzer().analyze("content/Language.properties", content.toString(), List.of());

        assertEquals(45, bundle.keyCount());
        assertEquals(40, bundle.sample().size());
        assertEquals(5, bundle.otherKeys().size());
        List<String> all = new ArrayList<>(bundle.sample().keySet());
        all.addAll(bundle.otherKeys());
        Set<String> distinct = new HashSet<>(all);
        assertEquals(45, distinct.size());
        assertTrue(distinct.contains("key-44"));
    }

    @Test
    void smallBundleHasNoOtherKeys() {
        LanguageFileAnalysis bundle = bundle("content/Language.properties");

        assertTrue(bundle.otherKeys().isEmpty());
        assertEquals(2, bundle.sample().size());
    }

    @Test
    void isDefaultFileOnlyForLanguageProperties() {
        assertTrue(LanguageBundleAnalyzer.isDefaultFile("Language.properties"));
        assertFalse(LanguageBundleAnalyzer.isDefaultFile("Language_es.properties"));
        assertFalse(LanguageBundleAnalyzer.isDefaultFile("portlet.properties"));
    }
}
