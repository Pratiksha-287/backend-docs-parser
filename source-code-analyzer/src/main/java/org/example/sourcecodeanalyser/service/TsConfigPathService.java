package org.example.sourcecodeanalyser.service;

import org.example.sourcecodeanalyser.analyzer.frontend.TsConfigPathResolver;
import org.example.sourcecodeanalyser.analyzer.frontend.TsConfigPathResolver.PathConfig;
import org.example.sourcecodeanalyser.model.FileDiscoveryResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Collects the path alias configuration ({@code tsconfig*.json}, {@code jsconfig*.json}) of the repository so that
 * imports such as {@code @/components/Button} can be resolved to real files.
 */
@Service
public class TsConfigPathService {

    private static final Logger log = LoggerFactory.getLogger(TsConfigPathService.class);

    private final ObjectMapper objectMapper;

    public TsConfigPathService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public List<PathConfig> collect(FileDiscoveryResult discovery) {

        if (discovery == null || discovery.getCategorizedFiles() == null) {
            return List.of();
        }
        Path root = discovery.getRepositoryPath().toAbsolutePath().normalize();
        List<Path> files = discovery.getCategorizedFiles().getOrDefault("JSON", List.of());

        Map<String, Map<String, Object>> cache = new HashMap<>();
        List<PathConfig> configs = new ArrayList<>();

        for (Path file : files) {
            String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
            if ((name.startsWith("tsconfig") || name.startsWith("jsconfig")) && name.endsWith(".json")) {
                String relative = root.relativize(file.toAbsolutePath().normalize()).toString().replace('\\', '/');
                PathConfig config = TsConfigPathResolver.load(relative, path -> load(root, path, cache));
                if (config != null && config.isUseful()) {
                    configs.add(config);
                }
            }
        }
        return configs;
    }

    private Map<String, Object> load(Path root, String relative, Map<String, Map<String, Object>> cache) {
        if (cache.containsKey(relative)) {
            return cache.get(relative);
        }
        Map<String, Object> parsed = null;
        Path file = root.resolve(relative).normalize();
        if (file.startsWith(root) && Files.isRegularFile(file)) {
            try {
                Object value = objectMapper.readValue(
                        stripJsonComments(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)), Object.class);
                if (value instanceof Map<?, ?> map) {
                    parsed = new LinkedHashMap<>();
                    for (Map.Entry<?, ?> entry : map.entrySet()) {
                        parsed.put(String.valueOf(entry.getKey()), entry.getValue());
                    }
                }
            } catch (IOException | RuntimeException exception) {
                log.debug("Could not read {}: {}", relative, exception.getMessage());
            }
        }
        cache.put(relative, parsed);
        return parsed;
    }

    /** tsconfig files allow comments and trailing commas; both are removed outside of strings. */
    static String stripJsonComments(String text) {
        StringBuilder out = new StringBuilder(text.length());
        boolean inString = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (inString) {
                out.append(c);
                if (c == '\\' && i + 1 < text.length()) {
                    out.append(text.charAt(++i));
                } else if (c == '"') {
                    inString = false;
                }
            } else if (c == '"') {
                inString = true;
                out.append(c);
            } else if (c == '/' && i + 1 < text.length() && text.charAt(i + 1) == '/') {
                while (i < text.length() && text.charAt(i) != '\n') {
                    i++;
                }
                out.append('\n');
            } else if (c == '/' && i + 1 < text.length() && text.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < text.length() && !(text.charAt(i) == '*' && text.charAt(i + 1) == '/')) {
                    i++;
                }
                i++;
            } else {
                out.append(c);
            }
        }
        return out.toString().replaceAll(",(\\s*[}\\]])", "$1").replace("﻿", "");
    }
}
