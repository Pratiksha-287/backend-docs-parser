package org.example.sourcecodeanalyser.analyzer;

import org.example.sourcecodeanalyser.analyzer.clientextension.ClientExtensionJsonAnalyzer;
import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionDataFile;
import org.example.sourcecodeanalyser.model.clientextension.DataEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientExtensionJsonAnalyzerTest {

    @TempDir
    Path temp;

    private static final String OBJECT_BATCH = """
            {
              "configuration": {
                "className": "com.liferay.object.admin.rest.dto.v1_0.ObjectDefinition",
                "version": "v1.0",
                "parameters": {"containsHeaders": "true"}
              },
              "items": [
                {
                  "name": "Contract",
                  "label": {"en_US": "Contract"},
                  "scope": "company",
                  "status": {"code": 0, "label": "approved"},
                  "storageType": "default",
                  "objectFields": [
                    {"name": "title", "businessType": "Text", "required": true, "indexed": true},
                    {"name": "value", "type": "BigDecimal"}
                  ],
                  "objectRelationships": [
                    {"name": "contractVendor", "type": "oneToMany", "objectDefinitionName2": "Vendor"}
                  ],
                  "objectActions": [{"name": "a"}, {"name": "b"}]
                }
              ]
            }
            """;

    private ObjectMapper mapper() {
        return JsonMapper.builder().build();
    }

    private void file(String path, String content) throws IOException {
        Path file = temp.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    @Test
    void objectDefinitionsOfABatchFileAreSummarizedWithFieldsAndRelationships() throws IOException {
        file("batch/contract.batch-engine-data.json", OBJECT_BATCH);
        file("client-extension.yaml", "x: y");

        List<ClientExtensionDataFile> files = new ClientExtensionJsonAnalyzer(mapper()).analyze(temp);

        assertEquals(1, files.size());
        ClientExtensionDataFile batch = files.get(0);
        assertEquals("batch/contract.batch-engine-data.json", batch.filePath());
        assertEquals("batch-engine-data", batch.kind());
        assertEquals("ObjectDefinition", batch.className());
        assertEquals("v1.0", batch.version());
        assertEquals(1, batch.itemCount());

        DataEntity contract = batch.entities().get(0);
        assertEquals("Contract", contract.name());
        assertEquals("Contract", contract.label());
        assertEquals("company", contract.attributes().get("scope"));
        assertEquals("approved", contract.attributes().get("status"));
        assertEquals(List.of("title", "value"), contract.fields().stream().map(f -> f.name()).toList());
        assertEquals("Text", contract.fields().get(0).type());
        assertTrue(contract.fields().get(0).required());
        assertEquals("BigDecimal", contract.fields().get(1).type());
        assertEquals("Vendor", contract.relationships().get(0).target());
        assertEquals(2, contract.counts().get("objectActions"));
    }

    @Test
    void otherJsonIsDescribedByItsStructureAndToolingJsonIsIgnored() throws IOException {
        file("site-initializer/layout.json", "{\"name\":\"Home\",\"pages\":[1,2,3],\"settings\":{\"a\":1}}");
        file("batch/list.json", "[{\"title\":\"One\",\"tags\":[\"x\"]},{\"title\":\"Two\"}]");
        file("package.json", "{\"name\":\"tool\"}");
        file("node_modules/lib/data.json", "{}");
        file("broken.json", "{ not json");

        List<ClientExtensionDataFile> files = new ClientExtensionJsonAnalyzer(mapper()).analyze(temp);

        assertEquals(List.of("batch/list.json", "broken.json", "site-initializer/layout.json"),
                files.stream().map(ClientExtensionDataFile::filePath).toList());

        ClientExtensionDataFile list = files.get(0);
        assertEquals("json-array", list.kind());
        assertEquals(2, list.itemCount());
        assertEquals("One", list.entities().get(0).name());
        assertEquals(1, list.entities().get(0).counts().get("tags"));

        assertEquals("invalid-json", files.get(1).kind());
        assertTrue(files.get(1).errorMessage() != null && !files.get(1).errorMessage().isBlank());

        ClientExtensionDataFile layout = files.get(2);
        assertEquals("json", layout.kind());
        assertEquals(List.of("name", "pages", "settings"), layout.topLevelKeys());
        assertEquals(3, layout.collections().get("pages"));
        assertNull(layout.entities());
    }

    @Test
    void noJsonFilesGiveAnEmptyList() throws IOException {
        file("client-extension.yaml", "x: y");
        assertTrue(new ClientExtensionJsonAnalyzer(mapper()).analyze(temp).isEmpty());
    }
}
