package org.example.sourcecodeanalyser.service;

import org.example.sourcecodeanalyser.analyzer.liferay.JspAnalyzer;
import org.example.sourcecodeanalyser.analyzer.liferay.LanguageBundleAnalyzer;
import org.example.sourcecodeanalyser.analyzer.liferay.RestApiAnalyzer;
import org.example.sourcecodeanalyser.analyzer.liferay.ServiceXmlAnalyzer;
import org.example.sourcecodeanalyser.model.FileDiscoveryResult;
import org.example.sourcecodeanalyser.model.liferay.JspFileAnalysis;
import org.example.sourcecodeanalyser.model.liferay.LanguageFileAnalysis;
import org.example.sourcecodeanalyser.model.liferay.LiferayAssets;
import org.example.sourcecodeanalyser.model.liferay.RestApiAnalysis;
import org.example.sourcecodeanalyser.model.liferay.ServiceBuilderAnalysis;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Picks the Liferay specific files out of the file inventory (service.xml, rest-config.yaml, rest-openapi.yaml,
 * Language*.properties, *.jsp) and describes them with their parsers. A file that cannot be read or parsed gets an
 * entry with {@code errorMessage} and never stops the analysis.
 */
@Service
public class LiferayAssetService {

    private static final Logger log = LoggerFactory.getLogger(LiferayAssetService.class);

    private static final long MAX_BYTES = 5L * 1024 * 1024;

    private final ServiceXmlAnalyzer serviceXmlAnalyzer = new ServiceXmlAnalyzer();
    private final RestApiAnalyzer restApiAnalyzer = new RestApiAnalyzer();
    private final LanguageBundleAnalyzer languageAnalyzer = new LanguageBundleAnalyzer();
    private final JspAnalyzer jspAnalyzer = new JspAnalyzer();

    public LiferayAssets analyze(FileDiscoveryResult discovery) {

        if (discovery == null || discovery.getCategorizedFiles() == null) {
            return LiferayAssets.of(List.of(), List.of(), List.of(), List.of());
        }
        Path root = discovery.getRepositoryPath().toAbsolutePath().normalize();
        Map<String, List<Path>> files = discovery.getCategorizedFiles();

        List<ServiceBuilderAnalysis> serviceBuilder = new ArrayList<>();
        for (Path file : sorted(files.get("XML"), root)) {
            if (name(file).equals("service.xml")) {
                String relative = relative(root, file);
                serviceBuilder.add(read(file)
                        .map(text -> serviceXmlAnalyzer.analyze(relative, text))
                        .orElseGet(() -> new ServiceBuilderAnalysis(relative, null, null, null, null, null,
                                "Unreadable file")));
            }
        }

        List<RestApiAnalysis> restApis = new ArrayList<>();
        for (Path file : sorted(files.get("YAML"), root)) {
            String name = name(file);
            boolean config = RestApiAnalyzer.isRestConfig(name);
            if (config || RestApiAnalyzer.isRestOpenApi(name)) {
                String relative = relative(root, file);
                restApis.add(read(file).map(text -> config
                                ? restApiAnalyzer.analyzeConfig(relative, text)
                                : restApiAnalyzer.analyzeOpenApi(relative, text))
                        .orElseGet(() -> new RestApiAnalysis(relative, config ? "rest-config" : "rest-openapi", null,
                                null, null, null, null, null, null, null, null, "Unreadable file")));
            }
        }

        List<JspFileAnalysis> jspFiles = new ArrayList<>();
        for (Path file : sorted(files.get("JSP"), root)) {
            String relative = relative(root, file);
            jspFiles.add(read(file)
                    .map(text -> jspAnalyzer.analyze(relative, text))
                    .orElseGet(() -> jspAnalyzer.failed(relative, "Unreadable file")));
        }

        return LiferayAssets.of(serviceBuilder, restApis, languageBundles(files.get("PROPERTIES"), root), jspFiles);
    }

    /** One bundle per folder: the default file is described, translations only add their locale. */
    private List<LanguageFileAnalysis> languageBundles(List<Path> properties, Path root) {

        Map<Path, Path> defaults = new TreeMap<>();
        Map<Path, TreeSet<String>> locales = new TreeMap<>();
        Map<Path, Path> firstTranslation = new TreeMap<>();

        for (Path file : sorted(properties, root)) {
            String locale = LanguageBundleAnalyzer.localeOf(name(file));
            if (locale == null) {
                continue;
            }
            Path folder = file.getParent();
            if (locale.isEmpty()) {
                defaults.put(folder, file);
            } else {
                locales.computeIfAbsent(folder, key -> new TreeSet<>()).add(locale);
                firstTranslation.putIfAbsent(folder, file);
            }
        }

        TreeSet<Path> folders = new TreeSet<>(defaults.keySet());
        folders.addAll(locales.keySet());

        List<LanguageFileAnalysis> bundles = new ArrayList<>();
        for (Path folder : folders) {
            Path defaultFile = defaults.get(folder);
            Path described = defaultFile != null ? defaultFile : firstTranslation.get(folder);
            String relative = relative(root, described);
            List<String> bundleLocales = new ArrayList<>(locales.getOrDefault(folder, new TreeSet<>()));
            bundles.add(read(defaultFile != null ? defaultFile : null)
                    .map(text -> languageAnalyzer.analyze(relative, text, bundleLocales))
                    .orElseGet(() -> defaultFile == null
                            ? languageAnalyzer.analyze(relative, null, bundleLocales)
                            : languageAnalyzer.failed(relative, "Unreadable file")));
        }
        return bundles;
    }

    private static List<Path> sorted(List<Path> files, Path root) {
        if (files == null) {
            return List.of();
        }
        return files.stream().sorted(Comparator.comparing(file -> relative(root, file))).toList();
    }

    private static String name(Path file) {
        return file.getFileName().toString();
    }

    private static String relative(Path root, Path file) {
        return root.relativize(file.toAbsolutePath().normalize()).toString().replace('\\', '/');
    }

    private static java.util.Optional<String> read(Path file) {
        if (file == null) {
            return java.util.Optional.empty();
        }
        try {
            if (Files.size(file) > MAX_BYTES) {
                return java.util.Optional.empty();
            }
            return java.util.Optional.of(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException exception) {
            log.warn("Could not read {}: {}", file, exception.getMessage());
            return java.util.Optional.empty();
        }
    }
}
