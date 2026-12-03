package org.example.sourcecodeanalyser.discovery;

import org.example.sourcecodeanalyser.model.module.ModuleInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class ModuleDiscoveryTest {

    @TempDir
    Path temp;

    @Test
    void discoversNestedGradleModulesAndMarksBndDescriptors() throws Exception {
        Path modules = temp.resolve("modules");
        Path osgiModule = modules.resolve("apps/catalog/catalog-api");
        Path nonOsgiModule = modules.resolve("apps/catalog/catalog-web");
        Path generatedBuild = osgiModule.resolve("build");

        Files.createDirectories(generatedBuild);
        Files.createDirectories(nonOsgiModule);
        Files.writeString(osgiModule.resolve("build.gradle"), "");
        Files.writeString(osgiModule.resolve("bnd.bnd"), "");
        Files.writeString(generatedBuild.resolve("build.gradle"), "");
        Files.writeString(nonOsgiModule.resolve("build.gradle.kts"), "");

        List<ModuleInfo> result = new ModuleDiscovery().discoverModules(modules);

        assertEquals(2, result.size());
        ModuleInfo discoveredOsgi = result.stream()
                .filter(module -> module.getModuleName().equals("catalog-api"))
                .findFirst().orElseThrow();
        ModuleInfo discoveredNonOsgi = result.stream()
                .filter(module -> module.getModuleName().equals("catalog-web"))
                .findFirst().orElseThrow();
        assertNotNull(discoveredOsgi.getBndFile());
        assertNull(discoveredNonOsgi.getBndFile());
    }
}
