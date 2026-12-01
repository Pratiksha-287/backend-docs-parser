package org.example.sourcecodeanalyser.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Output side of the split JSON: serialization and safe publishing. Knows nothing about analysis.
 *
 * <p>Serialization uses the application's own mapper (so the same inclusion rules as the API response apply). Publishing
 * is staged: every file is first written next to its destination as a temporary file, detail files are moved into place,
 * the main file is moved last, and only then are files of the previous run that are no longer part of the output
 * removed. The previous run is known from a small manifest ({@value #MANIFEST}) so unrelated files in the directory are
 * never touched.</p>
 *
 * <p>This is the only class that imports Jackson's mapper type (Jackson 3, {@code tools.jackson}, as shipped with Spring
 * Boot 4); for Jackson 2 change that single import to {@code com.fasterxml.jackson.databind.ObjectMapper}.</p>
 */
@Component
public class SplitJsonWriter {

    static final String MANIFEST = ".split-json-manifest";

    private static final Logger log = LoggerFactory.getLogger(SplitJsonWriter.class);

    private final ObjectMapper objectMapper;

    public SplitJsonWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * @throws IllegalStateException when the value cannot be serialized
     */
    public byte[] serialize(Object document) {
        try {
            String json = new String(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(document),
                    StandardCharsets.UTF_8);
            // java.nio.file.Path properties are written as file URIs, which for relative paths embed the working
            // directory of this process. Strip that prefix so no machine-specific location reaches the output.
            String workingDirectory = Path.of("").toAbsolutePath().toUri().toString();
            return json.replace(workingDirectory, "").getBytes(StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw new IllegalStateException("JSON serialization failed: " + exception.getMessage(), exception);
        }
    }

    /**
     * Publishes the files. {@code details} maps file name to content; {@code mainFile} is written last.
     */
    public synchronized void publish(Path directory, String mainFile, byte[] mainContent, Map<String, byte[]> details)
            throws IOException {
        Files.createDirectories(directory);
        Set<String> previous = readManifest(directory);
        List<Path> temporary = new ArrayList<>();
        try {
            Map<Path, Path> moves = new java.util.LinkedHashMap<>();
            for (Map.Entry<String, byte[]> detail : details.entrySet()) {
                moves.put(stage(directory, detail.getKey(), detail.getValue(), temporary), directory.resolve(detail.getKey()));
            }
            moves.put(stage(directory, mainFile, mainContent, temporary), directory.resolve(mainFile));
            for (Map.Entry<Path, Path> move : moves.entrySet()) {
                move(move.getKey(), move.getValue());
            }
        } finally {
            for (Path file : temporary) {
                Files.deleteIfExists(file);
            }
        }

        Set<String> current = new LinkedHashSet<>(details.keySet());
        current.add(mainFile);
        for (String stale : previous) {
            if (!current.contains(stale)) {
                Files.deleteIfExists(directory.resolve(stale));
                log.info("Removed stale output file {} from a previous run", stale);
            }
        }
        Files.writeString(directory.resolve(MANIFEST), String.join("\n", current) + "\n", StandardCharsets.UTF_8);
    }

    private Path stage(Path directory, String name, byte[] content, List<Path> temporary) throws IOException {
        Path file = directory.resolve(name + ".tmp");
        temporary.add(file);
        Files.write(file, content);
        return file;
    }

    private void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private Set<String> readManifest(Path directory) {
        Path manifest = directory.resolve(MANIFEST);
        Set<String> names = new LinkedHashSet<>();
        if (Files.isRegularFile(manifest)) {
            try {
                for (String line : Files.readAllLines(manifest, StandardCharsets.UTF_8)) {
                    // only plain file names inside the output directory are ever deleted
                    if (!line.isBlank() && line.equals(Path.of(line).getFileName().toString())) {
                        names.add(line.trim());
                    }
                }
            } catch (IOException exception) {
                log.warn("Could not read {}; stale files of earlier runs are not removed", manifest, exception);
            }
        }
        return names;
    }
}
