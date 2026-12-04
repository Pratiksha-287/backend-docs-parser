package org.example.sourcecodeanalyser.service;

import org.example.sourcecodeanalyser.model.FileDiscoveryResult;
import org.example.sourcecodeanalyser.model.RepositoryAnalysisResult;
import org.example.sourcecodeanalyser.model.liferay.LiferayAssets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiferayAssetServiceTest {

    @TempDir
    Path temp;

    private Path repo;
    private final Map<String, List<Path>> byType = new LinkedHashMap<>();

    private void add(String type, String path, String content) throws IOException {
        Path file = repo.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        byType.computeIfAbsent(type, key -> new ArrayList<>()).add(file);
    }

    private FileDiscoveryResult repository() throws IOException {
        repo = temp.resolve("repo").toAbsolutePath().normalize();
        add("XML", "modules/contracts/contracts-service/service.xml",
                "<service-builder package-path=\"com.acme\"><namespace>CT</namespace><entity name=\"Contract\" local-service=\"true\"><column name=\"contractId\" type=\"long\" primary=\"true\" /></entity></service-builder>");
        add("XML", "modules/contracts/contracts-service/pom.xml", "<project/>");
        add("YAML", "modules/contracts/contracts-api/rest-config.yaml", "apiPackagePath: com.acme.api\napplication:\n  baseURI: /contracts\n");
        add("YAML", "modules/contracts/contracts-api/rest-openapi.yaml",
                "info:\n  title: Contracts\n  version: v1.0\npaths:\n  /contracts:\n    get:\n      operationId: getContracts\n");
        add("YAML", "client-extensions/x/client-extension.yaml", "a: b");
        add("PROPERTIES", "modules/contracts/contracts-web/src/main/resources/content/Language.properties", "title=Title\nsave=Save\n");
        add("PROPERTIES", "modules/contracts/contracts-web/src/main/resources/content/Language_es.properties", "title=Titulo\n");
        add("PROPERTIES", "modules/contracts/contracts-web/src/main/resources/content/Language_de.properties", "title=Titel\n");
        add("PROPERTIES", "modules/contracts/contracts-web/bnd.properties", "a=b");
        add("JSP", "modules/contracts/contracts-web/src/main/resources/META-INF/resources/view.jsp",
                "<%@ taglib uri=\"http://liferay.com/tld/aui\" prefix=\"aui\" %>\n<aui:input name=\"title\" />");
        add("JSP", "themes/x/META-INF/resources/portal.jsp", "<div/>");
        return new FileDiscoveryResult(repo, byType);
    }

    @Test
    void onlyTheLiferayFilesAreAnalyzedAndBundlesAreGroupedByFolder() throws IOException {
        LiferayAssets assets = new LiferayAssetService().analyze(repository());

        assertEquals(List.of("modules/contracts/contracts-service/service.xml"),
                assets.serviceBuilder().stream().map(a -> a.filePath()).toList());
        assertEquals("Contract", assets.serviceBuilder().get(0).entities().get(0).name());

        assertEquals(List.of("rest-config", "rest-openapi"), assets.restApis().stream().map(a -> a.kind()).toList());
        assertEquals("/contracts", assets.restApis().get(0).settings().get("application.baseURI"));
        assertEquals(1, assets.restApis().get(1).operationCount());

        assertEquals(1, assets.languageBundles().size());
        assertEquals(2, assets.languageBundles().get(0).keyCount());
        assertEquals(List.of("de", "es"), assets.languageBundles().get(0).locales());

        assertEquals(2, assets.jspFiles().size());
        assertEquals("aui:input", assets.jspFiles().get(0).tags().keySet().iterator().next());
        assertNotNull(assets.conventions());
    }

    @Test
    void aRepositoryWithoutLiferayFilesGivesAnEmptyResult() throws IOException {
        repo = Files.createDirectories(temp.resolve("empty")).toAbsolutePath().normalize();

        LiferayAssets assets = new LiferayAssetService().analyze(new FileDiscoveryResult(repo, Map.of()));

        assertTrue(assets.isEmpty());
        assertNull(assets.conventions());
    }

    @Test
    void theAssetsAreSplitByFolderWithTheOtherSectionsUntouched() throws IOException {
        FileDiscoveryResult discovery = repository();
        LiferayAssets assets = new LiferayAssetService().analyze(discovery);
        RepositoryAnalysisResult full = new RepositoryAnalysisResult(
                null, discovery, null, List.of(), null, List.of(), List.of(), List.of())
                .withLiferayAssets(assets);

        AnalysisPartitioner.Partition partition = new AnalysisPartitioner().partition(full, List.of(
                new AnalysisPartitioner.Group("modules", "modules-analysis.json", "d", List.of("modules"))));

        AnalysisPartitioner.Part modules = partition.parts().get(0);
        assertEquals(1, modules.result().getLiferayAssets().serviceBuilder().size());
        assertEquals(1, modules.result().getLiferayAssets().jspFiles().size());
        assertEquals(2, modules.result().getLiferayAssets().restApis().size());
        assertEquals(1, modules.summary().get("serviceBuilderFiles"));
        assertEquals(1, modules.summary().get("languageBundles"));
        assertEquals(1, modules.summary().get("jspFiles"));

        // the theme JSP is outside the group and stays in the main result
        assertEquals(List.of("themes/x/META-INF/resources/portal.jsp"),
                partition.main().getLiferayAssets().jspFiles().stream().map(j -> j.filePath()).toList());
        assertTrue(partition.main().getLiferayAssets().serviceBuilder().isEmpty());
    }
}
