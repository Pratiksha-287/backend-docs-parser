
package org.example.sourcecodeanalyser.discovery;

import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionInfo;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

@Service
public class ClientExtensionDiscovery {

    public List<ClientExtensionInfo> discoverClientExtensions(
            Path clientExtensionsDirectory
    ) {

        if (clientExtensionsDirectory == null) {
            return List.of();
        }

        Path normalizedDirectory =
                clientExtensionsDirectory.toAbsolutePath().normalize();

        if (!Files.isDirectory(normalizedDirectory)) {
            throw new IllegalArgumentException(
                    "Invalid client extensions directory: "
                            + normalizedDirectory
            );
        }

        Path repositoryRoot = normalizedDirectory.getParent();

        if (repositoryRoot == null) {
            throw new IllegalArgumentException(
                    "Cannot determine repository root from: "
                            + normalizedDirectory
            );
        }

        try (Stream<Path> paths = Files.walk(normalizedDirectory)) {

            return paths
                    .filter(Files::isDirectory)
                    .map(directory -> {

                        Path yamlFile =
                                directory.resolve("client-extension.yaml");

                        if (!Files.isRegularFile(yamlFile)) {
                            return null;
                        }

                        Path normalizedExtension =
                                directory.toAbsolutePath().normalize();

                        Path normalizedYaml =
                                yamlFile.toAbsolutePath().normalize();

                        String relativeExtensionPath =
                                toRelativePath(
                                        repositoryRoot,
                                        normalizedExtension
                                );

                        return new ClientExtensionInfo(
                                directory.getFileName().toString(),
                                normalizedExtension,
                                normalizedYaml,
                                relativeExtensionPath
                        );
                    })
                    .filter(extension -> extension != null)
                    .sorted(
                            Comparator.comparing(
                                    ClientExtensionInfo::getRelativeExtensionPath
                            )
                    )
                    .toList();

        } catch (IOException exception) {

            throw new RuntimeException(
                    "Failed to discover Client Extensions in: "
                            + normalizedDirectory,
                    exception
            );
        }
    }

    private String toRelativePath(
            Path repositoryRoot,
            Path target
    ) {

        return repositoryRoot
                .relativize(target)
                .toString()
                .replace('\\', '/');
    }
}
