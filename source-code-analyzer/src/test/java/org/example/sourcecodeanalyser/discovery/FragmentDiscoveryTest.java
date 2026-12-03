package org.example.sourcecodeanalyser.discovery;

import org.example.sourcecodeanalyser.model.clientextension.FrontendFileAnalysis;
import org.example.sourcecodeanalyser.model.frontend.FragmentHierarchy;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FragmentDiscoveryTest {

    @TempDir
    Path temp;

    private void file(String path, String content) throws IOException {
        Path file = temp.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private static FrontendFileAnalysis withLogic(String path) {
        ImportExportAnalysis imports = new ImportExportAnalysis(
                List.of(new ImportExportAnalysis.ImportInfo("react", List.of("React"), false)), List.of());
        return new FrontendFileAnalysis(path, true, null, imports, null, null);
    }

    private static FrontendFileAnalysis empty(String path) {
        return new FrontendFileAnalysis(path, true, null, null, null, null);
    }

    @Test
    void onlyFoldersWithFragmentJsonAreFragments() throws IOException {
        file("fragments/liferay-deploy-fragments.json", "{}");
        file("fragments/cards/collection.json", "{}");
        // trailing comma: not valid JSON, still readable
        file("fragments/cards/hero/fragment.json", "{\n \"name\": \"Hero banner\",\n \"type\": \"component\",\n}");
        file("fragments/cards/hero/index.html", "<div/>");
        file("fragments/cards/hero/index.css", "a{}");
        file("fragments/cards/chart/fragment.json", "{\"name\":\"Chart\",\"type\":\"component\"}");
        file("fragments/cards/chart/index.js", "import x from 'y'");
        file("fragments/nav/fragments/header/fragment.json", "{\"name\":\"Header\"}");
        file("fragments/nav/loose/index.js", "x");

        List<FrontendFileAnalysis> analysis = List.of(
                withLogic("fragments/cards/chart/index.js"), empty("fragments/cards/hero/index.js"));
        List<FragmentHierarchy> tree = FragmentDiscovery.discover(temp, analysis);

        assertEquals(List.of("cards", "nav"), tree.stream().map(FragmentHierarchy::name).toList());
        FragmentHierarchy cards = tree.get(0);
        assertFalse(cards.fragment());
        assertNull(cards.displayName());
        assertEquals(List.of("chart", "hero"), cards.children().stream().map(FragmentHierarchy::name).toList());

        FragmentHierarchy hero = cards.children().get(1);
        assertTrue(hero.fragment());
        assertEquals("fragments/cards/hero", hero.path());
        assertEquals("Hero banner", hero.displayName());
        assertEquals("component", hero.type());
        assertEquals(List.of("fragment.json", "index.css", "index.html"), hero.files());
        assertFalse(hero.hasLogic());

        assertTrue(cards.children().get(0).hasLogic());

        // nested fragments folder stays visible as a grouping folder; the folder without fragment.json is absent
        FragmentHierarchy nested = tree.get(1).children().get(0);
        assertEquals("fragments/nav/fragments", nested.path());
        assertFalse(nested.fragment());
        assertEquals("fragments/nav/fragments/header", nested.children().get(0).path());
        assertTrue(tree.get(1).children().stream().noneMatch(c -> c.name().equals("loose")));
    }

    @Test
    void noFragmentsFolderGivesAnEmptyTree() throws IOException {
        assertTrue(FragmentDiscovery.discover(temp, List.of()).isEmpty());
    }

    @Test
    void emptyFragmentEntriesAreDroppedButNothingElse() {
        FrontendFileAnalysis failed = new FrontendFileAnalysis("fragments/a/b/index.js", false, "boom", null, null, null);
        List<FrontendFileAnalysis> kept = FragmentDiscovery.withoutEmptyFragmentEntries(List.of(
                empty("fragments/a/b/index.js"), withLogic("fragments/a/c/index.js"), failed,
                empty("client-extensions/x/index.js")));

        assertEquals(List.of("fragments/a/c/index.js", "fragments/a/b/index.js", "client-extensions/x/index.js"),
                kept.stream().map(FrontendFileAnalysis::filePath).toList());
    }
}
