
package org.example.sourcecodeanalyser.model;

import org.example.sourcecodeanalyser.model.clientextension.ClientExtensionAnalysis;
import org.example.sourcecodeanalyser.model.clientextension.FrontendFileAnalysis;
import org.example.sourcecodeanalyser.model.common.RepositoryInfo;
import org.example.sourcecodeanalyser.model.configuration.ConfigurationFileAnalysis;
import org.example.sourcecodeanalyser.model.module.GradleAnalysisResult;
import org.example.sourcecodeanalyser.model.module.ModuleInfo;
import org.example.sourcecodeanalyser.model.compact.CompactJavaAnalysis;
import org.example.sourcecodeanalyser.model.frontend.FrontendSchemaInfo;
import org.example.sourcecodeanalyser.model.frontend.ModuleAnalysis;
import org.example.sourcecodeanalyser.model.frontend.FragmentHierarchy;
import org.example.sourcecodeanalyser.model.liferay.LiferayAssets;
import org.example.sourcecodeanalyser.service.JavaJsonCompactor;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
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
    private final List<FragmentHierarchy> fragmentHierarchy;

    /**
     * Repository-relative directory of each client extension.
     * Not serialized; used to split the output by folder.
     */
    private Map<ClientExtensionAnalysis, String> clientExtensionPaths = Map.of();

    /** Service Builder, REST Builder, language bundles and JSPs; null when the repository has none. */
    private LiferayAssets liferayAssets;

    /**
     * Original constructor retained for backward compatibility.
     */
    public RepositoryAnalysisResult(
            RepositoryInfo repositoryInfo,
            FileDiscoveryResult fileDiscovery,
            JavaAnalysisResult javaAnalysis,
            List<FrontendFileAnalysis> frontendAnalysis,
            GradleAnalysisResult gradleAnalysis,
            List<ModuleInfo> modules,
            List<ClientExtensionAnalysis> clientExtensions,
            List<ConfigurationFileAnalysis> configurationFiles) {

        this(
                repositoryInfo,
                fileDiscovery,
                javaAnalysis,
                frontendAnalysis,
                gradleAnalysis,
                modules,
                clientExtensions,
                configurationFiles,
                List.of()
        );
    }

    /**
     * Constructor retained for callers that provide module analysis
     * but do not provide fragment hierarchy.
     */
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

        this(
                repositoryInfo,
                fileDiscovery,
                javaAnalysis,
                new JavaJsonCompactor().compact(javaAnalysis),
                frontendAnalysis,
                gradleAnalysis,
                modules,
                clientExtensions,
                configurationFiles,
                moduleAnalysis,
                List.of()
        );
    }

    /**
     * Constructor retained for callers that provide compact Java analysis
     * but do not provide fragment hierarchy.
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

        this(
                repositoryInfo,
                fileDiscovery,
                javaAnalysis,
                compactJavaAnalysis,
                frontendAnalysis,
                gradleAnalysis,
                modules,
                clientExtensions,
                configurationFiles,
                moduleAnalysis,
                List.of()
        );
    }

    /**
     * Main constructor.
     *
     * Accepts all repository analysis results, including fragment hierarchy.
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
            List<ModuleAnalysis> moduleAnalysis,
            List<FragmentHierarchy> fragmentHierarchy) {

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
        this.fragmentHierarchy = List.copyOf(fragmentHierarchy);

        // Only describe the frontend schema when frontend results exist.
        // Java-only output behavior remains unchanged.
        boolean hasFrontend = !this.frontendAnalysis.isEmpty()
                || !this.fragmentHierarchy.isEmpty()
                || this.clientExtensions.stream().anyMatch(
                        extension ->
                                extension.getFrontendFiles() != null
                                        && !extension.getFrontendFiles().isEmpty()
                );

        this.frontendSchema =
                hasFrontend ? FrontendSchemaInfo.current() : null;
    }

    @JsonIgnore
    public Map<ClientExtensionAnalysis, String> getClientExtensionPaths() {
        return clientExtensionPaths;
    }

    /**
     * Records where each Client Extension lives.
     * Keys are compared by identity.
     */
    public RepositoryAnalysisResult withClientExtensionPaths(
            Map<ClientExtensionAnalysis, String> paths) {

        Map<ClientExtensionAnalysis, String> copy =
                new IdentityHashMap<>(paths);

        this.clientExtensionPaths =
                Collections.unmodifiableMap(copy);

        return this;
    }

    /** Records the Liferay specific files; an empty value is stored as null so nothing is written. */
    public RepositoryAnalysisResult withLiferayAssets(LiferayAssets assets) {
        this.liferayAssets = assets == null || assets.isEmpty() ? null : assets;
        return this;
    }

    public LiferayAssets getLiferayAssets() {
        return liferayAssets;
    }

    public FrontendSchemaInfo getFrontendSchema() {
        return frontendSchema;
    }

    public List<ModuleAnalysis> getModuleAnalysis() {
        return moduleAnalysis;
    }

    public List<FragmentHierarchy> getFragmentHierarchy() {
        return fragmentHierarchy;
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

    /**
     * Complete, unchanged extraction result.
     * Not written to JSON; see getCompactJavaAnalysis().
     */
    @JsonIgnore
    public JavaAnalysisResult getJavaAnalysis() {
        return javaAnalysis;
    }

    /**
     * Java analysis as written to JSON under "javaAnalysis".
     */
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
