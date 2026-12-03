package org.example.sourcecodeanalyser.discovery;

import org.example.sourcecodeanalyser.model.module.ModuleInfo;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class ModuleDiscovery {

    private static final Set<String> EXCLUDED_DIRECTORIES = Set.of(
            ".git", ".gradle", ".mvn", ".idea", ".vscode",
            "build", "target", "dist", "out", "node_modules",
            "vendor", "vendors", "third-party", "third_party"
    );

    public List<ModuleInfo> discoverModules(Path modulesDirectory) {

        if (modulesDirectory == null) {
            return List.of();
        }

        if (!Files.isDirectory(modulesDirectory)) {
            throw new IllegalArgumentException(
                    "Invalid modules directory: " + modulesDirectory
            );
        }

        List<ModuleInfo> discoveredModules = new ArrayList<>();

        try {
            Files.walkFileTree(modulesDirectory, new SimpleFileVisitor<>() {

                @Override
                public FileVisitResult preVisitDirectory(
                        Path directory,
                        BasicFileAttributes attributes
                ) {
                    if (!directory.equals(modulesDirectory)) {
                        String name = directory.getFileName().toString().toLowerCase(Locale.ROOT);
                        if (EXCLUDED_DIRECTORIES.contains(name)) {
                            return FileVisitResult.SKIP_SUBTREE;
                        }

                        Path buildFile = findBuildFile(directory);
                        if (buildFile != null) {
                            Path bndFile = directory.resolve("bnd.bnd");
                            discoveredModules.add(new ModuleInfo(
                                    directory.getFileName().toString(),
                                    directory,
                                    buildFile,
                                    Files.isRegularFile(bndFile) ? bndFile : null
                            ));
                        }
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exception) {
                    // An inaccessible nested directory should not prevent discovery of other modules.
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException exception) {
            throw new RuntimeException(
                    "Failed to discover modules in: " + modulesDirectory,
                    exception
            );
        }

        discoveredModules.sort(Comparator.comparing(
                module -> module.getModulePath().toString().replace('\\', '/')
        ));
        return List.copyOf(discoveredModules);
    }

    private Path findBuildFile(Path directory) {

        Path groovyBuildFile = directory.resolve("build.gradle");
        Path kotlinBuildFile = directory.resolve("build.gradle.kts");

        if (Files.isRegularFile(groovyBuildFile)) {
            return groovyBuildFile;
        }

        if (Files.isRegularFile(kotlinBuildFile)) {
            return kotlinBuildFile;
        }

        return null;
    }
}
