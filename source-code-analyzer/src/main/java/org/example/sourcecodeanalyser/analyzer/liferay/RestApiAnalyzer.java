package org.example.sourcecodeanalyser.analyzer.liferay;

import org.example.sourcecodeanalyser.model.liferay.RestApiAnalysis;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Reads Liferay REST Builder files: {@code rest-config.yaml} and {@code rest-openapi.yaml}. */
public final class RestApiAnalyzer {

    private static final int MAX_OPERATIONS = 300;
    private static final int MAX_SCHEMAS = 150;
    private static final int MAX_PROPERTIES = 30;
    private static final List<String> METHODS = List.of("get", "post", "put", "patch", "delete", "head", "options");

    public static boolean isRestConfig(String fileName) {
        return fileName.equals("rest-config.yaml") || fileName.equals("rest-config.yml");
    }

    public static boolean isRestOpenApi(String fileName) {
        return fileName.equals("rest-openapi.yaml") || fileName.equals("rest-openapi.yml");
    }

    public RestApiAnalysis analyzeConfig(String filePath, String yaml) {
        try {
            Object loaded = load(yaml);
            Map<String, String> settings = new LinkedHashMap<>();
            if (loaded instanceof Map<?, ?> map) {
                flatten("", map, settings);
            } else if (loaded instanceof List<?> list) {
                for (int i = 0; i < list.size(); i++) {
                    if (list.get(i) instanceof Map<?, ?> map) {
                        flatten("[" + i + "].", map, settings);
                    }
                }
            }
            return new RestApiAnalysis(filePath, "rest-config", settings, null, null, null, null, null, null, null,
                    null, null);
        } catch (Exception exception) {
            return failed(filePath, "rest-config", exception);
        }
    }

    public RestApiAnalysis analyzeOpenApi(String filePath, String yaml) {
        try {
            if (!(load(yaml) instanceof Map<?, ?> root)) {
                return failed(filePath, "rest-openapi", new IllegalArgumentException("Empty or invalid OpenAPI file"));
            }

            Map<?, ?> info = map(root.get("info"));
            List<String> servers = new ArrayList<>();
            if (root.get("servers") instanceof List<?> list) {
                for (Object server : list) {
                    String url = text(map(server).get("url"));
                    if (url != null) {
                        servers.add(url);
                    }
                }
            }

            List<RestApiAnalysis.Operation> operations = new ArrayList<>();
            int operationCount = 0;
            for (Map.Entry<?, ?> path : map(root.get("paths")).entrySet()) {
                Map<?, ?> item = map(path.getValue());
                for (String method : METHODS) {
                    if (item.get(method) instanceof Map<?, ?> operation) {
                        operationCount++;
                        if (operations.size() < MAX_OPERATIONS) {
                            List<String> tags = new ArrayList<>();
                            if (operation.get("tags") instanceof List<?> list) {
                                list.forEach(tag -> tags.add(String.valueOf(tag)));
                            }
                            operations.add(new RestApiAnalysis.Operation(
                                    method.toUpperCase(Locale.ROOT),
                                    String.valueOf(path.getKey()),
                                    text(operation.get("operationId")),
                                    limit(text(operation.get("summary"))),
                                    tags));
                        }
                    }
                }
            }

            Map<?, ?> components = map(root.get("components"));
            List<RestApiAnalysis.Schema> schemas = new ArrayList<>();
            for (Map.Entry<?, ?> schema : map(components.get("schemas")).entrySet()) {
                if (schemas.size() >= MAX_SCHEMAS) {
                    break;
                }
                List<String> properties = new ArrayList<>();
                for (Object property : map(map(schema.getValue()).get("properties")).keySet()) {
                    if (properties.size() < MAX_PROPERTIES) {
                        properties.add(String.valueOf(property));
                    }
                }
                schemas.add(new RestApiAnalysis.Schema(String.valueOf(schema.getKey()), properties));
            }

            List<String> security = new ArrayList<>();
            map(components.get("securitySchemes")).keySet().forEach(key -> security.add(String.valueOf(key)));

            return new RestApiAnalysis(filePath, "rest-openapi", null, text(info.get("title")),
                    text(info.get("version")), limit(text(info.get("description"))), servers, operations,
                    operationCount, schemas, security, null);
        } catch (Exception exception) {
            return failed(filePath, "rest-openapi", exception);
        }
    }

    private static Object load(String yaml) {
        LoaderOptions options = new LoaderOptions();
        options.setCodePointLimit(20 * 1024 * 1024);
        return new Yaml(options).load(yaml);
    }

    private static void flatten(String prefix, Map<?, ?> map, Map<String, String> target) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String key = prefix + entry.getKey();
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> nested) {
                flatten(key + ".", nested, target);
            } else if (value instanceof List<?> list) {
                target.put(key, String.join(", ", list.stream().map(String::valueOf).toList()));
            } else if (value != null && !String.valueOf(value).isBlank()) {
                target.put(key, String.valueOf(value));
            }
        }
    }

    private static Map<?, ?> map(Object value) {
        return value instanceof Map<?, ?> map ? map : Map.of();
    }

    private static String text(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).strip();
        return text.isEmpty() ? null : text;
    }

    private static String limit(String text) {
        if (text == null) {
            return null;
        }
        String collapsed = text.replaceAll("\\s+", " ").strip();
        return collapsed.length() <= 200 ? collapsed : collapsed.substring(0, 199) + "…";
    }

    private static RestApiAnalysis failed(String filePath, String kind, Exception exception) {
        String message = exception.getMessage() == null ? "Invalid YAML" : exception.getMessage().lines().findFirst().orElse("");
        return new RestApiAnalysis(filePath, kind, null, null, null, null, null, null, null, null, null,
                limit(message));
    }
}
