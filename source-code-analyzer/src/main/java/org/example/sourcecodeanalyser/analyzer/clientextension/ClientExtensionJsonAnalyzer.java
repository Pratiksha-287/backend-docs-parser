package org.example.sourcecodeanalyser.analyzer.clientextension;

import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionDataFile;
import org.example.sourcecodeanalyser.model.clientextension.DataEntity;
import org.example.sourcecodeanalyser.model.clientextension.DataField;
import org.example.sourcecodeanalyser.model.clientextension.DataRelationship;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Reads the JSON files of a client extension and keeps what describes the system: for Liferay batch data the entity
 * type and its items (object definitions with fields and relationships), for other JSON the structure.
 *
 * <p>Needed because many extensions (object batches, site initializers, instance settings) consist of
 * {@code client-extension.yaml} plus JSON, with no code to analyze.</p>
 */
@Component
public class ClientExtensionJsonAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(ClientExtensionJsonAnalyzer.class);

    private static final int MAX_FILES = 300;
    private static final int MAX_ENTITIES = 100;
    private static final int MAX_FIELDS = 80;
    private static final int MAX_KEYS = 25;
    private static final long MAX_FILE_BYTES = 8L * 1024 * 1024;

    private static final Set<String> EXCLUDED_DIRECTORIES = Set.of(
            ".git", "node_modules", "dist", "build", "target", ".vite", ".next", "coverage", "out", ".idea",
            ".vscode", "__pycache__", "venv", ".venv");

    /** Tool configuration, not part of the system's content. */
    private static final List<String> EXCLUDED_NAME_PREFIXES = List.of(
            "package", "npm-shrinkwrap", "pnpm-lock", "tsconfig", "jsconfig", ".eslintrc", ".prettierrc", "components",
            "composer", "renovate");

    private static final List<String> IDENTITY_KEYS = List.of(
            "name", "title", "key", "externalReferenceCode", "friendlyUrlPath", "label", "id", "type");

    private static final List<String> ATTRIBUTE_KEYS = List.of(
            "type", "scope", "status", "storageType", "system", "defaultLanguageId", "pluralLabel",
            "panelCategoryKey", "restContextPath", "titleObjectFieldName", "className", "key");

    private final ObjectMapper objectMapper;

    public ClientExtensionJsonAnalyzer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** @return one entry per JSON file, in path order; empty when the extension has none */
    public List<ClientExtensionDataFile> analyze(Path extensionPath) {

        if (extensionPath == null || !Files.isDirectory(extensionPath)) {
            return List.of();
        }
        Path root = extensionPath.toAbsolutePath().normalize();

        List<Path> files;
        try (Stream<Path> paths = Files.walk(root)) {
            files = paths.filter(path -> !isExcluded(root, path))
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                    .sorted()
                    .limit(MAX_FILES)
                    .toList();
        } catch (IOException exception) {
            log.warn("Could not scan {} for JSON files: {}", root, exception.getMessage());
            return List.of();
        }

        List<ClientExtensionDataFile> result = new ArrayList<>();
        for (Path file : files) {
            String relative = root.relativize(file).toString().replace('\\', '/');
            try {
                if (Files.size(file) > MAX_FILE_BYTES) {
                    result.add(error(relative, "File larger than " + (MAX_FILE_BYTES / (1024 * 1024)) + " MB skipped"));
                    continue;
                }
                result.add(summarize(relative, objectMapper.readValue(file.toFile(), Object.class)));
            } catch (Exception exception) {
                result.add(error(relative, firstLine(exception.getMessage())));
            }
        }
        return result;
    }

    private boolean isExcluded(Path root, Path path) {
        Path relative = root.relativize(path);
        int count = relative.getNameCount();
        for (int i = 0; i < count; i++) {
            String segment = relative.getName(i).toString().toLowerCase(Locale.ROOT);
            if (i < count - 1 || Files.isDirectory(path)) {
                if (EXCLUDED_DIRECTORIES.contains(segment)) {
                    return true;
                }
            } else if (EXCLUDED_NAME_PREFIXES.stream().anyMatch(segment::startsWith)
                    || segment.endsWith(".min.json")) {
                return true;
            }
        }
        return false;
    }

    // ---- summarizing parsed JSON ---------------------------------------------------------------------------------

    /** Pure: summarizes an already parsed JSON value (Map, List or scalar). */
    public static ClientExtensionDataFile summarize(String filePath, Object root) {

        if (root instanceof Map<?, ?> map) {
            Object configuration = map.get("configuration");
            Object items = map.get("items");
            if (configuration instanceof Map<?, ?> config && items instanceof List<?> list) {
                String className = string(config.get("className"));
                return new ClientExtensionDataFile(filePath, "batch-engine-data", simpleName(className),
                        string(config.get("version")), list.size(), entities(simpleName(className), list),
                        null, null, null);
            }
            if (map.get("objectFields") instanceof List<?>) {
                return new ClientExtensionDataFile(filePath, "object-definition", "ObjectDefinition", null, 1,
                        List.of(objectDefinition(map)), null, null, null);
            }
            Map<String, Integer> collections = new LinkedHashMap<>();
            List<String> keys = new ArrayList<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                if (keys.size() < MAX_KEYS) {
                    keys.add(key);
                }
                if (entry.getValue() instanceof List<?> list && !list.isEmpty()) {
                    collections.put(key, list.size());
                } else if (entry.getValue() instanceof Map<?, ?> nested && !nested.isEmpty()) {
                    collections.put(key, nested.size());
                }
            }
            return new ClientExtensionDataFile(filePath, "json", null, null, null, null, keys, collections, null);
        }

        if (root instanceof List<?> list) {
            return new ClientExtensionDataFile(filePath, "json-array", null, null, list.size(),
                    entities(null, list), null, null, null);
        }
        return new ClientExtensionDataFile(filePath, "json", null, null, null, null, null, null, null);
    }

    private static List<DataEntity> entities(String className, List<?> items) {
        List<DataEntity> entities = new ArrayList<>();
        for (Object item : items) {
            if (entities.size() >= MAX_ENTITIES) {
                break;
            }
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            boolean objectDefinition = "ObjectDefinition".equals(className) || map.get("objectFields") instanceof List<?>;
            entities.add(objectDefinition ? objectDefinition(map) : genericItem(map));
        }
        return entities;
    }

    private static DataEntity objectDefinition(Map<?, ?> map) {

        List<DataField> fields = new ArrayList<>();
        if (map.get("objectFields") instanceof List<?> list) {
            for (Object item : list) {
                if (fields.size() >= MAX_FIELDS) {
                    break;
                }
                if (item instanceof Map<?, ?> field) {
                    String type = string(field.get("businessType"));
                    if (type == null) {
                        type = string(field.get("type"));
                    }
                    fields.add(new DataField(string(field.get("name")), type, bool(field.get("required")),
                            bool(field.get("indexed"))));
                }
            }
        }

        List<DataRelationship> relationships = new ArrayList<>();
        if (map.get("objectRelationships") instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> relationship) {
                    relationships.add(new DataRelationship(string(relationship.get("name")),
                            string(relationship.get("type")), string(relationship.get("objectDefinitionName2"))));
                }
            }
        }

        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String key = String.valueOf(entry.getKey());
            if (key.startsWith("object") && !key.equals("objectFields") && !key.equals("objectRelationships")
                    && entry.getValue() instanceof List<?> list && !list.isEmpty()) {
                counts.put(key, list.size());
            }
        }

        return new DataEntity(string(map.get("name")), localized(map.get("label")), attributes(map), fields,
                relationships, counts);
    }

    private static DataEntity genericItem(Map<?, ?> map) {

        String name = null;
        for (String key : IDENTITY_KEYS) {
            name = localized(map.get(key));
            if (name != null) {
                break;
            }
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getValue() instanceof List<?> list && !list.isEmpty()) {
                counts.put(String.valueOf(entry.getKey()), list.size());
            }
        }
        return new DataEntity(name, null, attributes(map), null, null, counts);
    }

    private static Map<String, String> attributes(Map<?, ?> map) {
        Map<String, String> attributes = new LinkedHashMap<>();
        for (String key : ATTRIBUTE_KEYS) {
            String value = localized(map.get(key));
            if (value != null) {
                attributes.put(key, value);
            }
        }
        return attributes;
    }

    // ---- value helpers -------------------------------------------------------------------------------------------

    private static String simpleName(String className) {
        if (className == null) {
            return null;
        }
        return className.substring(className.lastIndexOf('.') + 1);
    }

    /** A plain value as text; a localized map (en_US) or a {code,label} object is reduced to one string. */
    private static String localized(Object value) {
        if (value instanceof Map<?, ?> map) {
            for (String key : new String[]{"en_US", "label", "name", "key"}) {
                if (map.get(key) != null) {
                    return string(map.get(key));
                }
            }
            return map.isEmpty() ? null : string(map.values().iterator().next());
        }
        return string(value);
    }

    private static String string(Object value) {
        if (value == null || value instanceof Map || value instanceof List) {
            return null;
        }
        String text = value.toString().strip();
        return text.isEmpty() ? null : text;
    }

    private static boolean bool(Object value) {
        return value instanceof Boolean flag ? flag : "true".equalsIgnoreCase(String.valueOf(value));
    }

    private static ClientExtensionDataFile error(String filePath, String message) {
        return new ClientExtensionDataFile(filePath, "invalid-json", null, null, null, null, null, null, message);
    }

    private static String firstLine(String message) {
        if (message == null) {
            return "Unreadable JSON";
        }
        String line = message.lines().findFirst().orElse(message);
        return line.length() > 200 ? line.substring(0, 199) + "…" : line;
    }
}
