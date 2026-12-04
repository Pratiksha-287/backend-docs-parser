package org.example.sourcecodeanalyser.model.liferay;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.List;

/**
 * Liferay specific files that are described by their own parsers: Service Builder, REST Builder, language bundles and
 * JSPs. Each list is grouped into the output file of the folder it belongs to.
 */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record LiferayAssets(
        List<ServiceBuilderAnalysis> serviceBuilder,
        List<RestApiAnalysis> restApis,
        List<LanguageFileAnalysis> languageBundles,
        List<JspFileAnalysis> jspFiles,
        List<String> conventions
) {

    public static final List<String> CONVENTIONS = List.of(
            "Missing field = null, empty string, empty list/object, 0 or boolean false; true is always written. All paths are repository-relative.",
            "serviceBuilder: one entry per service.xml, the persistence model of its module. Entities are database tables with their columns (primary marks the key), finders and the services generated for them. Describe the data model from these, not from file names.",
            "restApis: kind rest-config is rest-config.yaml (how the REST API is generated; settings are flattened, for example application.baseURI); kind rest-openapi is the OpenAPI contract with operations (method, path, operationId), operationCount and schemas (DTOs with property names).",
            "languageBundles: one entry per Language.properties; sample shows the first keys with their values, otherKeys names the remaining keys (together they are every key of the file; Language.properties is therefore not repeated under configurationFiles), groups the key prefixes, locales the translated languages.",
            "jspFiles: the structure of each JSP: taglibs, includes, custom tags used, portlet URLs and commands (the actions it triggers), language keys, form fields and mounted React modules. Scriptlets, expressions and EL counts are only written when above 0."
    );

    public static LiferayAssets of(
            List<ServiceBuilderAnalysis> serviceBuilder,
            List<RestApiAnalysis> restApis,
            List<LanguageFileAnalysis> languageBundles,
            List<JspFileAnalysis> jspFiles) {
        LiferayAssets assets = new LiferayAssets(serviceBuilder, restApis, languageBundles, jspFiles, null);
        return assets.isEmpty() ? assets : new LiferayAssets(serviceBuilder, restApis, languageBundles, jspFiles, CONVENTIONS);
    }

    @JsonIgnore
    public boolean isEmpty() {
        return (serviceBuilder == null || serviceBuilder.isEmpty())
                && (restApis == null || restApis.isEmpty())
                && (languageBundles == null || languageBundles.isEmpty())
                && (jspFiles == null || jspFiles.isEmpty());
    }
}
