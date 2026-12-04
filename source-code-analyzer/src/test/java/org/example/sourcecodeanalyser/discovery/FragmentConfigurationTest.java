package org.example.sourcecodeanalyser.discovery;

import org.example.sourcecodeanalyser.model.frontend.FragmentConfigurationField;
import org.example.sourcecodeanalyser.model.frontend.FragmentConfigurationFieldSet;
import org.example.sourcecodeanalyser.model.frontend.FragmentHierarchy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FragmentConfigurationTest {

    private static final String CONFIGURATION = """
            {
              "fieldSets": [
                {
                  "label": "Layout",
                  "fields": [
                    {"name": "showTitle", "label": "Show title", "type": "checkbox", "dataType": "bool", "defaultValue": true},
                    {"name": "style", "label": "Style", "description": "Look of the card", "type": "select",
                     "defaultValue": "plain",
                     "typeOptions": {"validValues": [{"value": "plain"}, {"value": "boxed"}]}}
                  ]
                }
              ]
            }
            """;

    @TempDir
    Path temp;

    private void file(String path, String content) throws IOException {
        Path file = temp.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    @Test
    void readsFieldSetsWithLabelsTypesDefaultsAndOptions() throws IOException {
        file("card/configuration.json", CONFIGURATION);

        FragmentConfigurationReader.Result result = FragmentConfigurationReader.read(temp.resolve("card"), null);

        assertNotNull(result);
        assertNull(result.error());
        FragmentConfigurationFieldSet set = result.fieldSets().get(0);
        assertEquals("Layout", set.label());
        assertEquals(2, set.fields().size());
        FragmentConfigurationField title = set.fields().get(0);
        assertEquals("showTitle", title.name());
        assertEquals("checkbox", title.type());
        assertEquals("bool", title.dataType());
        assertEquals(Boolean.TRUE, title.defaultValue());
        FragmentConfigurationField style = set.fields().get(1);
        assertEquals("Look of the card", style.description());
        assertEquals("plain", style.defaultValue());
        assertNotNull(style.typeOptions());
    }

    @Test
    void fragmentWithoutConfigurationFileHasNoSettings() throws IOException {
        file("card/index.html", "<div/>");

        assertNull(FragmentConfigurationReader.read(temp.resolve("card"), null));
    }

    @Test
    void fragmentWithoutFieldSetsHasNoSettings() throws IOException {
        file("card/configuration.json", "{}");

        assertNull(FragmentConfigurationReader.read(temp.resolve("card"), null));
    }

    @Test
    void unreadableConfigurationGivesAnErrorInsteadOfSettings() throws IOException {
        file("card/configuration.json", "{ \"fieldSets\": [ not json");

        FragmentConfigurationReader.Result result = FragmentConfigurationReader.read(temp.resolve("card"), null);

        assertNotNull(result);
        assertNull(result.fieldSets());
        assertTrue(result.error().contains("configuration.json"));
    }

    @Test
    void configurationPathFromFragmentJsonIsUsedButNeverOutsideTheFragmentFolder() throws IOException {
        file("card/settings/custom.json", CONFIGURATION);
        file("secret.json", CONFIGURATION);

        assertNotNull(FragmentConfigurationReader.read(temp.resolve("card"), "settings/custom.json"));
        assertNull(FragmentConfigurationReader.read(temp.resolve("card"), "../secret.json"));
    }

    @Test
    void discoveryAttachesTheConfigurationToTheFragmentNode() throws IOException {
        file("fragments/cards/hero/fragment.json", "{\"name\":\"Hero\",\"type\":\"component\"}");
        file("fragments/cards/hero/configuration.json", CONFIGURATION);
        file("fragments/cards/plain/fragment.json", "{\"name\":\"Plain\",\"type\":\"component\"}");
        file("fragments/cards/broken/fragment.json", "{\"name\":\"Broken\"}");
        file("fragments/cards/broken/configuration.json", "{ nope");

        FragmentHierarchy cards = FragmentDiscovery.discover(temp, List.of()).get(0);
        FragmentHierarchy hero = child(cards, "hero");
        FragmentHierarchy plain = child(cards, "plain");
        FragmentHierarchy broken = child(cards, "broken");

        assertEquals(1, hero.configuration().size());
        assertNull(hero.configurationError());
        assertNull(plain.configuration());
        assertNull(plain.configurationError());
        assertNull(broken.configuration());
        assertNotNull(broken.configurationError());
        // the grouping folder itself carries no configuration
        assertNull(cards.configuration());
    }

    private static FragmentHierarchy child(FragmentHierarchy parent, String name) {
        return parent.children().stream().filter(c -> c.name().equals(name)).findFirst().orElseThrow();
    }
}
