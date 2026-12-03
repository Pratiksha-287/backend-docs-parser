package org.example.sourcecodeanalyser.scanner;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RepositoryScannerTest {

    @TempDir
    Path temp;

    private void file(String path) throws IOException {
        Path file = temp.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "x");
    }

    @Test
    void vendorFolderIsSkippedUnlessItIsAFragment() throws IOException {
        file("fragments/col/vendor/fragment.json");
        file("fragments/col/vendor/index.js");
        file("fragments/col/other/fragment.json");
        file("libs/vendor/lib.js");
        file("node_modules/pkg/index.js");

        List<String> found = new RepositoryScanner().scanRepository(temp).stream()
                .map(path -> temp.relativize(path).toString().replace('\\', '/')).toList();

        assertEquals(List.of(
                "fragments/col/other/fragment.json",
                "fragments/col/vendor/fragment.json",
                "fragments/col/vendor/index.js"), found);
    }
}
