
package org.example.sourcecodeanalyser.service;

import org.example.sourcecodeanalyser.analyzer.GradleAnalyzer;
import org.example.sourcecodeanalyser.analyzer.clientextension.ClientExtensionAnalyzer;
import org.example.sourcecodeanalyser.analyzer.configuration.ConfigurationAnalyzer;
import org.example.sourcecodeanalyser.analyzer.frontend.ModuleAnalyzer;
import org.springframework.beans.factory.annotation.Autowired;
import org.example.sourcecodeanalyser.discovery.ClientExtensionDiscovery;
import org.example.sourcecodeanalyser.discovery.FragmentDiscovery;
import org.example.sourcecodeanalyser.discovery.ModuleDiscovery;
import org.example.sourcecodeanalyser.discovery.RepositoryDiscovery;
import org.example.sourcecodeanalyser.model.FileDiscoveryResult;
import org.example.sourcecodeanalyser.model.JavaAnalysisResult;
import org.example.sourcecodeanalyser.model.RepositoryAnalysisResult;
import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionAnalysis;
import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionInfo;
import org.example.sourcecodeanalyser.model.clientextension.FrontendFileAnalysis;
import org.example.sourcecodeanalyser.model.common.RepositoryInfo;
import org.example.sourcecodeanalyser.model.configuration.ConfigurationFileAnalysis;
import org.example.sourcecodeanalyser.model.liferay.LiferayAssets;
import org.example.sourcecodeanalyser.model.frontend.FragmentHierarchy;
import org.example.sourcecodeanalyser.model.frontend.ModuleAnalysis;
import org.example.sourcecodeanalyser.model.module.GradleAnalysisResult;
import org.example.sourcecodeanalyser.model.module.GradleInfo;
import org.example.sourcecodeanalyser.model.module.ModuleInfo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@Service
public class RepositoryAnalysisService {

    private static final Logger log =
            LoggerFactory.getLogger(RepositoryAnalysisService.class);

    private final RepositoryScanService repositoryScanService;
    private final JavaAnalysisService javaAnalysisService;
    private final RepositoryDiscovery repositoryDiscovery;
    private final ModuleDiscovery moduleDiscovery;
    private final GradleAnalyzer gradleAnalyzer;
    private final ClientExtensionDiscovery clientExtensionDiscovery;
    private final ClientExtensionAnalyzer clientExtensionAnalyzer;
    private final ConfigurationAnalyzer configurationAnalyzer;
    private final FrontendFileAnalysisService frontendFileAnalysisService;
    private final ModuleAnalyzer moduleAnalyzer;
    private final FrontendModuleHintService frontendModuleHintService;
    private final JavaJsonCompactor javaJsonCompactor;

    /**
     * Optional collaborators set by Spring after construction, so the constructor stays as it was. When they are
     * absent (for example in a test that builds the service by hand) the analysis simply skips those sections.
     */
    private LiferayAssetService liferayAssetService;
    private TsConfigPathService tsConfigPathService;

    @Autowired(required = false)
    public void setLiferayAssetService(LiferayAssetService liferayAssetService) {
        this.liferayAssetService = liferayAssetService;
    }

    @Autowired(required = false)
    public void setTsConfigPathService(TsConfigPathService tsConfigPathService) {
        this.tsConfigPathService = tsConfigPathService;
    }

    public RepositoryAnalysisService(
            RepositoryScanService repositoryScanService,
            JavaAnalysisService javaAnalysisService,
            RepositoryDiscovery repositoryDiscovery,
            ModuleDiscovery moduleDiscovery,
            GradleAnalyzer gradleAnalyzer,
            ClientExtensionDiscovery clientExtensionDiscovery,
            ClientExtensionAnalyzer clientExtensionAnalyzer,
            ConfigurationAnalyzer configurationAnalyzer,
            FrontendFileAnalysisService frontendFileAnalysisService,
            ModuleAnalyzer moduleAnalyzer,
            FrontendModuleHintService frontendModuleHintService,
            @Value("${analyzer.java-json.retain-import-details:true}")
            boolean retainImportDetails) {

        this.repositoryScanService = repositoryScanService;
        this.javaAnalysisService = javaAnalysisService;
        this.repositoryDiscovery = repositoryDiscovery;
        this.moduleDiscovery = moduleDiscovery;
        this.gradleAnalyzer = gradleAnalyzer;
        this.clientExtensionDiscovery = clientExtensionDiscovery;
        this.clientExtensionAnalyzer = clientExtensionAnalyzer;
        this.configurationAnalyzer = configurationAnalyzer;
        this.frontendFileAnalysisService = frontendFileAnalysisService;
        this.moduleAnalyzer = moduleAnalyzer;
        this.frontendModuleHintService = frontendModuleHintService;
        this.javaJsonCompactor = new JavaJsonCompactor(retainImportDetails);
    }

    public RepositoryAnalysisResult analyzeRepository(
            Path repositoryPath) throws IOException {

        Path normalizedRoot =
                repositoryPath.toAbsolutePath().normalize();

        // 1. Discover repository and workspace information.
        RepositoryInfo discoveredRepository =
                repositoryDiscovery.discoverRepository(normalizedRoot);

        RepositoryInfo repositoryInfo =
                toRelativeRepositoryInfo(
                        discoveredRepository,
                        normalizedRoot
                );

        // 2. Discover and classify repository files.
        FileDiscoveryResult fileDiscovery =
                repositoryScanService.scanRepository(normalizedRoot);

        // 3. Analyze Java files.
        List<Path> javaFiles =
                fileDiscovery.getCategorizedFiles()
                        .getOrDefault("JAVA", List.of());

        JavaAnalysisResult javaAnalysis =
                javaAnalysisService.analyzeJavaFiles(
                        javaFiles,
                        normalizedRoot
                );

        // 4. Discover modules.
        List<ModuleInfo> discoveredModules =
                moduleDiscovery.discoverModules(
                        discoveredRepository.getModulesDirectory()
                );

        List<ModuleInfo> modules = discoveredModules.stream()
                .map(module -> toRelativeModuleInfo(module, normalizedRoot))
                .toList();

        // 5. Analyze workspace and module Gradle files.
        GradleAnalysisResult gradleAnalysis =
                analyzeGradleFiles(
                        normalizedRoot,
                        discoveredModules
                );

        // 6. Discover and analyze Client Extensions.
        List<ClientExtensionInfo> discoveredExtensions =
                clientExtensionDiscovery.discoverClientExtensions(
                        discoveredRepository.getClientExtensionsDirectory()
                );

        List<ClientExtensionAnalysis> clientExtensions =
                analyzeClientExtensions(discoveredExtensions);

        // Build a mapping between each successful Client Extension analysis
        // and its corresponding repository-relative directory.
        Map<ClientExtensionAnalysis, String> clientExtensionPaths =
                locateClientExtensions(
                        clientExtensions,
                        discoveredExtensions,
                        normalizedRoot
                );

        // 7. Analyze frontend files outside Client Extensions.
        List<FrontendFileAnalysis> frontendAnalysis =
                analyzeFrontendFiles(
                        fileDiscovery,
                        normalizedRoot,
                        discoveredExtensions
                );

        // 8. Discover fragments (a folder with fragment.json is a fragment),
        // then drop fragment script entries that carry no findings.
        List<FragmentHierarchy> fragmentHierarchy =
                FragmentDiscovery.discover(normalizedRoot, frontendAnalysis);
        List<FrontendFileAnalysis> publishedFrontendAnalysis =
                FragmentDiscovery.withoutEmptyFragmentEntries(frontendAnalysis);

        // 9. Analyze supported configuration files. A Language.properties that is described in
        // liferayAssets.languageBundles (with all of its keys) is not repeated here.
        LiferayAssets liferayAssets = liferayAssetService == null
                ? null
                : liferayAssetService.analyze(fileDiscovery);
        List<ConfigurationFileAnalysis> configurationFiles =
                ConfigurationFileDeduplicator.withoutLanguageBundleFiles(
                        analyzeConfigurationFiles(
                                fileDiscovery,
                                normalizedRoot
                        ),
                        liferayAssets
                );

        // 10. Derive frontend module architecture from analyzed files
        // and configuration evidence.
        List<ModuleAnalysis> moduleAnalysis =
                analyzeFrontendModules(
                        normalizedRoot,
                        fileDiscovery,
                        discoveredExtensions,
                        clientExtensions,
                        clientExtensionPaths,
                        frontendAnalysis
                );

        // 11. Build the final repository analysis result.
        return new RepositoryAnalysisResult(
                repositoryInfo,
                fileDiscovery,
                javaAnalysis,
                javaJsonCompactor.compact(javaAnalysis),
                publishedFrontendAnalysis,
                gradleAnalysis,
                modules,
                clientExtensions,
                configurationFiles,
                moduleAnalysis,
                fragmentHierarchy
        ).withClientExtensionPaths(clientExtensionPaths)
                .withLiferayAssets(liferayAssets);
    }

    /**
     * Pairs each successful Client Extension analysis with the directory
     * from which it was discovered.
     *
     * Client Extension analyses retain discovery order. Failed analyses
     * are skipped, so the method advances through the discovered list
     * until it finds the corresponding successful analysis.
     *
     * This also handles duplicate extension names in different directories
     * because matching is performed in discovery order.
     */
    private Map<ClientExtensionAnalysis, String> locateClientExtensions(
            List<ClientExtensionAnalysis> analyses,
            List<ClientExtensionInfo> discovered,
            Path repositoryRoot) {

        Map<ClientExtensionAnalysis, String> paths = new HashMap<>();

        int next = 0;

        for (ClientExtensionAnalysis analysis : analyses) {

            while (next < discovered.size()
                    && !discovered.get(next)
                    .getExtensionName()
                    .equals(analysis.getExtensionName())) {

                next++;
            }

            if (next == discovered.size()) {
                log.warn(
                        "Could not locate the directory for Client Extension {}",
                        analysis.getExtensionName()
                );
                break;
            }

            Path directory = discovered.get(next++).getExtensionPath();

            if (directory == null) {
                continue;
            }

            Path normalizedDirectory =
                    directory.toAbsolutePath().normalize();

            if (!normalizedDirectory.startsWith(
                    repositoryRoot.toAbsolutePath().normalize())) {

                log.warn(
                        "Client Extension directory {} is outside repository root {}",
                        normalizedDirectory,
                        repositoryRoot
                );
                continue;
            }

            String relativePath =
                    repositoryRoot.toAbsolutePath()
                            .normalize()
                            .relativize(normalizedDirectory)
                            .toString()
                            .replace('\\', '/');

            paths.put(analysis, relativePath);
        }

        return paths;
    }

    private List<ModuleAnalysis> analyzeFrontendModules(
            Path repositoryRoot,
            FileDiscoveryResult fileDiscovery,
            List<ClientExtensionInfo> discoveredExtensions,
            List<ClientExtensionAnalysis> clientExtensions,
            Map<ClientExtensionAnalysis, String> clientExtensionPaths,
            List<FrontendFileAnalysis> frontendAnalysis) {

        List<ModuleAnalyzer.SourceSet> sets = new ArrayList<>();

        // Repository frontend files.
        // Their paths are already relative to the repository root.
        sets.add(
                new ModuleAnalyzer.SourceSet(
                        "",
                        frontendAnalysis
                )
        );

        // Client Extension frontend files.
        // Each source set receives its own repository-relative base path.
        for (ClientExtensionAnalysis analysis : clientExtensions) {

            if (analysis.getFrontendFiles() == null
                    || analysis.getFrontendFiles().isEmpty()) {
                continue;
            }

            String basePath = clientExtensionPaths.get(analysis);

            if (basePath == null || basePath.isBlank()) {
                log.warn(
                        "Skipping frontend module mapping for Client Extension {} because its path could not be resolved",
                        analysis.getExtensionName()
                );
                continue;
            }

            sets.add(
                    new ModuleAnalyzer.SourceSet(
                            basePath,
                            analysis.getFrontendFiles()
                    )
            );
        }

        return moduleAnalyzer.analyze(
                sets,
                frontendModuleHintService.collect(
                        repositoryRoot,
                        fileDiscovery,
                        discoveredExtensions
                ),
                tsConfigPathService == null
                        ? List.of()
                        : tsConfigPathService.collect(fileDiscovery)
        );
    }

    private List<FrontendFileAnalysis> analyzeFrontendFiles(
            FileDiscoveryResult fileDiscovery,
            Path repositoryRoot,
            List<ClientExtensionInfo> discoveredExtensions) {

        List<Path> frontendFiles = Stream.of(
                        "JAVASCRIPT",
                        "TYPESCRIPT"
                )
                .flatMap(fileType ->
                        fileDiscovery.getCategorizedFiles()
                                .getOrDefault(fileType, List.of())
                                .stream()
                )
                .distinct()
                .filter(file -> !isInsideClientExtension(
                        file,
                        discoveredExtensions
                ))
                .sorted()
                .toList();

        if (frontendFiles.isEmpty()) {
            return List.of();
        }

        return frontendFileAnalysisService.analyzeFiles(
                frontendFiles,
                repositoryRoot
        );
    }

    private boolean isInsideClientExtension(
            Path file,
            List<ClientExtensionInfo> discoveredExtensions) {

        Path normalizedFile =
                file.toAbsolutePath().normalize();

        return discoveredExtensions.stream()
                .map(ClientExtensionInfo::getExtensionPath)
                .filter(path -> path != null)
                .map(path -> path.toAbsolutePath().normalize())
                .anyMatch(normalizedFile::startsWith);
    }

    private GradleAnalysisResult analyzeGradleFiles(
            Path repositoryRoot,
            List<ModuleInfo> modules) {

        List<GradleInfo> workspaceGradleFiles = new ArrayList<>();
        List<GradleInfo> moduleGradleFiles = new ArrayList<>();

        // Analyze the root workspace build file, if present.
        Path workspaceBuildFile = findBuildFile(repositoryRoot);

        if (workspaceBuildFile != null) {
            try {
                workspaceGradleFiles.add(
                        toRelativeGradleInfo(
                                gradleAnalyzer.analyzeGradleFile(
                                        workspaceBuildFile
                                ),
                                repositoryRoot
                        )
                );

            } catch (Exception exception) {
                log.warn(
                        "Skipping workspace Gradle file {} because analysis failed",
                        workspaceBuildFile,
                        exception
                );
            }
        }

        // Analyze each discovered module build file.
        for (ModuleInfo module : modules) {

            Path buildFile = module.getBuildFile();

            if (buildFile == null) {
                continue;
            }

            try {
                moduleGradleFiles.add(
                        toRelativeGradleInfo(
                                gradleAnalyzer.analyzeGradleFile(buildFile),
                                repositoryRoot
                        )
                );

            } catch (Exception exception) {
                log.warn(
                        "Skipping module Gradle file {} because analysis failed",
                        buildFile,
                        exception
                );
            }
        }

        return new GradleAnalysisResult(
                workspaceGradleFiles,
                moduleGradleFiles
        );
    }

    private Path findBuildFile(Path directory) {

        Path groovyBuildFile = directory.resolve("build.gradle");

        if (Files.isRegularFile(groovyBuildFile)) {
            return groovyBuildFile;
        }

        Path kotlinBuildFile = directory.resolve("build.gradle.kts");

        if (Files.isRegularFile(kotlinBuildFile)) {
            return kotlinBuildFile;
        }

        return null;
    }

    private List<ClientExtensionAnalysis> analyzeClientExtensions(
            List<ClientExtensionInfo> discoveredExtensions) {

        List<ClientExtensionAnalysis> results = new ArrayList<>();

        for (ClientExtensionInfo extension : discoveredExtensions) {

            try {
                results.add(
                        clientExtensionAnalyzer.analyze(extension)
                );

            } catch (Exception exception) {
                log.warn(
                        "Skipping Client Extension {} because analysis failed",
                        extension.getExtensionName(),
                        exception
                );
            }
        }

        return results;
    }

    private List<ConfigurationFileAnalysis> analyzeConfigurationFiles(
            FileDiscoveryResult fileDiscovery,
            Path repositoryRoot) {

        List<Path> configurationPaths =
                fileDiscovery.getCategorizedFiles()
                        .values()
                        .stream()
                        .flatMap(List::stream)
                        .distinct()
                        .filter(this::isSupportedConfigurationFile)
                        .filter(file ->
                                !file.getFileName()
                                        .toString()
                                        .equalsIgnoreCase("client-extension.yaml")
                        )
                        .sorted()
                        .toList();

        List<ConfigurationFileAnalysis> results =
                new ArrayList<>();

        for (Path file : configurationPaths) {

            try {
                results.add(
                        configurationAnalyzer.analyze(
                                file,
                                repositoryRoot
                        )
                );

            } catch (Exception exception) {
                log.warn(
                        "Skipping configuration file {} because analysis failed",
                        file,
                        exception
                );
            }
        }

        return results;
    }

    private boolean isSupportedConfigurationFile(Path file) {

        String fileName = file.getFileName()
                .toString()
                .toLowerCase();

        return fileName.endsWith(".yaml")
                || fileName.endsWith(".yml")
                || fileName.endsWith(".properties")
                || fileName.endsWith(".config")
                || fileName.equals("dockerfile")
                || fileName.startsWith("dockerfile.")
                || fileName.equals(".env")
                || fileName.startsWith(".env.");
    }

    private RepositoryInfo toRelativeRepositoryInfo(
            RepositoryInfo repository,
            Path repositoryRoot) {

        return new RepositoryInfo(
                repository.getRepositoryName(),
                Path.of("."),
                toRelativePath(repositoryRoot, repository.getModulesDirectory()),
                toRelativePath(repositoryRoot, repository.getClientExtensionsDirectory()),
                toRelativePath(repositoryRoot, repository.getConfigsDirectory()),
                toRelativePath(repositoryRoot, repository.getThemesDirectory()),
                toRelativePath(repositoryRoot, repository.getWarsDirectory()),
                toRelativePath(repositoryRoot, repository.getFragmentsDirectory()),
                repository.isLiferayWorkspace()
        );
    }

    private ModuleInfo toRelativeModuleInfo(
            ModuleInfo module,
            Path repositoryRoot) {

        return new ModuleInfo(
                module.getModuleName(),
                toRelativePath(repositoryRoot, module.getModulePath()),
                toRelativePath(repositoryRoot, module.getBuildFile()),
                toRelativePath(repositoryRoot, module.getBndFile())
        );
    }

    private GradleInfo toRelativeGradleInfo(
            GradleInfo gradleInfo,
            Path repositoryRoot) {

        return new GradleInfo(
                gradleInfo.getModuleName(),
                toRelativePath(repositoryRoot, gradleInfo.getBuildFilePath()),
                gradleInfo.getGroup(),
                gradleInfo.getPlugins(),
                gradleInfo.getDependencies(),
                gradleInfo.getRepositories()
        );
    }

    private Path toRelativePath(
            Path repositoryRoot,
            Path path) {

        if (path == null) {
            return null;
        }

        Path normalizedRoot =
                repositoryRoot.toAbsolutePath().normalize();

        Path normalizedPath =
                path.toAbsolutePath().normalize();

        if (!normalizedPath.startsWith(normalizedRoot)) {
            return normalizedPath;
        }

        return normalizedRoot.relativize(normalizedPath);
    }
}
