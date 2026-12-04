package org.example.sourcecodeanalyser.discovery;

import org.example.sourcecodeanalyser.model.frontend.FragmentConfigurationField;
import org.example.sourcecodeanalyser.model.frontend.FragmentConfigurationFieldSet;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads the settings of a fragment from its {@code configuration.json} (or the file that {@code fragment.json}
 * names in {@code configurationPath}). Nothing is invented: a fragment without such a file simply has no settings
 * ({@link #read} returns {@code null}), and a file that cannot be parsed gives an error message instead of settings.
 */
final class FragmentConfigurationReader {

    static final String DEFAULT_FILE = "configuration.json";

    private static final Set<String> FIELD_SET_KEYS = Set.of("name", "label", "fields");
    private static final Set<String> FIELD_KEYS =
            Set.of("name", "label", "description", "type", "dataType", "defaultValue", "typeOptions");

    /** Settings and, when the file could not be read, the reason. At most one of the two is set. */
    record Result(List<FragmentConfigurationFieldSet> fieldSets, String error) {
    }

    private FragmentConfigurationReader() {
    }

    /** @return {@code null} when the fragment has no configuration file */
    static Result read(Path fragmentFolder, String configurationPath) {
        Path folder = fragmentFolder.toAbsolutePath().normalize();
        String fileName = configurationPath == null || configurationPath.isBlank() ? DEFAULT_FILE : configurationPath;
        Path file = folder.resolve(fileName).normalize();
        // the path comes from a file in the repository; never read outside the fragment folder
        if (!file.startsWith(folder) || !Files.isRegularFile(file)) {
            return null;
        }
        String displayName = folder.relativize(file).toString().replace('\\', '/');
        try {
            return parse(displayName, Files.readString(file));
        } catch (IOException | RuntimeException exception) {
            return new Result(null, displayName + " could not be read: " + exception.getMessage());
        }
    }

    static Result parse(String displayName, String json) {
        Object root;
        try {
            root = LenientJson.parse(json);
        } catch (IllegalArgumentException exception) {
            return new Result(null, displayName + " could not be parsed: " + exception.getMessage());
        }
        if (!(root instanceof Map<?, ?> map) || !(map.get("fieldSets") instanceof List<?> sets)) {
            return null;
        }
        List<FragmentConfigurationFieldSet> fieldSets = new ArrayList<>();
        for (Object set : sets) {
            if (set instanceof Map<?, ?> setMap) {
                fieldSets.add(fieldSet(setMap));
            }
        }
        return fieldSets.isEmpty() ? null : new Result(List.copyOf(fieldSets), null);
    }

    private static FragmentConfigurationFieldSet fieldSet(Map<?, ?> map) {
        List<FragmentConfigurationField> fields = new ArrayList<>();
        if (map.get("fields") instanceof List<?> list) {
            for (Object field : list) {
                if (field instanceof Map<?, ?> fieldMap) {
                    fields.add(field(fieldMap));
                }
            }
        }
        return new FragmentConfigurationFieldSet(
                text(map.get("name")), text(map.get("label")), List.copyOf(fields), others(map, FIELD_SET_KEYS));
    }

    private static FragmentConfigurationField field(Map<?, ?> map) {
        Map<String, Object> typeOptions = map.get("typeOptions") instanceof Map<?, ?> options
                ? copy(options) : null;
        return new FragmentConfigurationField(
                text(map.get("name")),
                text(map.get("label")),
                text(map.get("description")),
                text(map.get("type")),
                text(map.get("dataType")),
                map.get("defaultValue"),
                typeOptions == null || typeOptions.isEmpty() ? null : typeOptions,
                others(map, FIELD_KEYS));
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static Map<String, Object> copy(Map<?, ?> map) {
        Map<String, Object> copy = new LinkedHashMap<>();
        map.forEach((key, value) -> copy.put(String.valueOf(key), value));
        return copy;
    }

    private static Map<String, Object> others(Map<?, ?> map, Set<String> known) {
        Map<String, Object> others = new LinkedHashMap<>();
        map.forEach((key, value) -> {
            if (!known.contains(String.valueOf(key))) {
                others.put(String.valueOf(key), value);
            }
        });
        return others.isEmpty() ? null : others;
    }
}
