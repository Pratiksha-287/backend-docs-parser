
package org.example.sourcecodeanalyser.model;

import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionAnalysis;
import org.example.sourcecodeanalyser.model.clientextension.FrontendFileAnalysis;
import org.example.sourcecodeanalyser.model.common.RepositoryInfo;
import org.example.sourcecodeanalyser.model.configuration.ConfigurationFileAnalysis;
import org.example.sourcecodeanalyser.model.module.GradleAnalysisResult;
import org.example.sourcecodeanalyser.model.module.ModuleInfo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.example.sourcecodeanalyser.model.compact.CompactJavaAnalysis;
import org.example.sourcecodeanalyser.service.JavaJsonCompactor;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.example.sourcecodeanalyser.model.frontend.FrontendSchemaInfo;
import org.example.sourcecodeanalyser.model.frontend.ModuleAnalysis;

public class RepositoryAnalysisResult {

    private final String schemaVersion;
    private final RepositoryInfo repositoryInfo;
    private final FileDiscoveryResult fileDiscovery;
    private final JavaAnalysisResult javaAnalysis;
    private final CompactJavaAnalysis compactJavaAnalysis;
    private final List<FrontendFileAnalysis> frontendAnalysis;
    private final GradleAnalysisResult gradleAnalysis;
    private final List<ModuleInfo> modules;
    private final List<ClientExtensionAnalysis> clientExtensions;
    private final List<ConfigurationFileAnalysis> configurationFiles;
    private final FrontendSchemaInfo frontendSchema;
    private final List<ModuleAnalysis> moduleAnalysis;
    /** Repository-relative directory of each client extension (not serialized; used to split the output by folder). */
    private Map<ClientExtensionAnalysis, String> clientExtensionPaths = Map.of();

    public RepositoryAnalysisResult(
            RepositoryInfo repositoryInfo,
            FileDiscoveryResult fileDiscovery,
            JavaAnalysisResult javaAnalysis,
            List<FrontendFileAnalysis> frontendAnalysis,
            GradleAnalysisResult gradleAnalysis,
            List<ModuleInfo> modules,
            List<ClientExtensionAnalysis> clientExtensions,
            List<ConfigurationFileAnalysis> configurationFiles) {

        this(repositoryInfo, fileDiscovery, javaAnalysis, frontendAnalysis, gradleAnalysis, modules,
                clientExtensions, configurationFiles, List.of());
    }

    public RepositoryAnalysisResult(
            RepositoryInfo repositoryInfo,
            FileDiscoveryResult fileDiscovery,
            JavaAnalysisResult javaAnalysis,
            List<FrontendFileAnalysis> frontendAnalysis,
            GradleAnalysisResult gradleAnalysis,
            List<ModuleInfo> modules,
            List<ClientExtensionAnalysis> clientExtensions,
            List<ConfigurationFileAnalysis> configurationFiles,
            List<ModuleAnalysis> moduleAnalysis) {

        this(repositoryInfo, fileDiscovery, javaAnalysis, new JavaJsonCompactor().compact(javaAnalysis),
                frontendAnalysis, gradleAnalysis, modules, clientExtensions, configurationFiles, moduleAnalysis);
    }

    /**
     * @param compactJavaAnalysis the response form of {@code javaAnalysis}; build it with
     *                            {@link JavaJsonCompactor}. {@code javaAnalysis} itself is kept unchanged for Java callers.
     */
    public RepositoryAnalysisResult(
            RepositoryInfo repositoryInfo,
            FileDiscoveryResult fileDiscovery,
            JavaAnalysisResult javaAnalysis,
            CompactJavaAnalysis compactJavaAnalysis,
            List<FrontendFileAnalysis> frontendAnalysis,
            GradleAnalysisResult gradleAnalysis,
            List<ModuleInfo> modules,
            List<ClientExtensionAnalysis> clientExtensions,
            List<ConfigurationFileAnalysis> configurationFiles,
            List<ModuleAnalysis> moduleAnalysis) {

        this.schemaVersion = "1.0";
        this.repositoryInfo = repositoryInfo;
        this.fileDiscovery = fileDiscovery;
        this.javaAnalysis = javaAnalysis;
        this.compactJavaAnalysis = compactJavaAnalysis;
        this.frontendAnalysis = List.copyOf(frontendAnalysis);
        this.gradleAnalysis = gradleAnalysis;
        this.modules = List.copyOf(modules);
        this.clientExtensions = List.copyOf(clientExtensions);
        this.configurationFiles = List.copyOf(configurationFiles);
        this.moduleAnalysis = List.copyOf(moduleAnalysis);

        // Only described when frontend results exist, so Java-only output is unchanged.
        boolean hasFrontend = !this.frontendAnalysis.isEmpty()
                || this.clientExtensions.stream().anyMatch(e -> e.getFrontendFiles() != null && !e.getFrontendFiles().isEmpty());
        this.frontendSchema = hasFrontend ? FrontendSchemaInfo.current() : null;
    }

    @JsonIgnore
    public Map<ClientExtensionAnalysis, String> getClientExtensionPaths() {
        return clientExtensionPaths;
    }

    /** Records where each client extension lives. Keys are compared by identity. */
    public RepositoryAnalysisResult withClientExtensionPaths(Map<ClientExtensionAnalysis, String> paths) {
        Map<ClientExtensionAnalysis, String> copy = new IdentityHashMap<>(paths);
        this.clientExtensionPaths = Collections.unmodifiableMap(copy);
        return this;
    }

    public FrontendSchemaInfo getFrontendSchema() {
        return frontendSchema;
    }

    public List<ModuleAnalysis> getModuleAnalysis() {
        return moduleAnalysis;
    }

    public String getSchemaVersion() {
        return schemaVersion;
    }

    public RepositoryInfo getRepositoryInfo() {
        return repositoryInfo;
    }

    public FileDiscoveryResult getFileDiscovery() {
        return fileDiscovery;
    }

    /** The complete, unchanged extraction result. Not written to the JSON response (see {@link #getCompactJavaAnalysis()}). */
    @JsonIgnore
    public JavaAnalysisResult getJavaAnalysis() {
        return javaAnalysis;
    }

    /** The Java analysis as written to the response under {@code javaAnalysis}. */
    @JsonProperty("javaAnalysis")
    public CompactJavaAnalysis getCompactJavaAnalysis() {
        return compactJavaAnalysis;
    }

    public List<FrontendFileAnalysis> getFrontendAnalysis() {
        return frontendAnalysis;
    }

    public GradleAnalysisResult getGradleAnalysis() {
        return gradleAnalysis;
    }

    public List<ModuleInfo> getModules() {
        return modules;
    }

    public List<ClientExtensionAnalysis> getClientExtensions() {
        return clientExtensions;
    }

    public List<ConfigurationFileAnalysis> getConfigurationFiles() {
        return configurationFiles;
    }
}
