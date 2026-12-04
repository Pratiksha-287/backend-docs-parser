package org.example.sourcecodeanalyser.model.frontend;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * One folder of the fragments tree.
 *
 * <p>A folder that contains {@code fragment.json} is a fragment ({@code fragment = true}); every other folder is only
 * a grouping folder (a collection, or a nested {@code fragments} folder) and carries just {@code name}, {@code path}
 * and {@code children}. Fragment nodes additionally describe themselves, so no value has to be looked up elsewhere
 * and nothing has to be written as "none":</p>
 *
 * @param name        folder name
 * @param path        repository-relative folder, {@code /} separated; unique, so it identifies the fragment
 * @param fragment    {@code true} when the folder contains fragment.json
 * @param displayName {@code name} property of fragment.json (fragment nodes only)
 * @param type        {@code type} property of fragment.json, for example component or input
 * @param files       names of the files in the fragment folder (fragment nodes only)
 * @param hasLogic    {@code true} when the fragment's JavaScript has analyzable logic (functions, React, imports or
 *                    exports); absent means the fragment has no script logic and only markup/styles, so its
 *                    documentation must not list functions, props, hooks or API calls
 * @param configuration settings of the fragment from its configuration.json (fragment nodes only); absent when the
 *                    fragment has no configuration file. These are the options an administrator can set
 * @param configurationError set only when the configuration file exists but could not be parsed (then {@code configuration} is absent)
 * @param children    sub-folders
 */
@JsonInclude(
        value = JsonInclude.Include.CUSTOM,
        valueFilter = FrontendOmit.class
)
public record FragmentHierarchy(
        String name,
        String path,
        boolean fragment,
        String displayName,
        String type,
        List<String> files,
        boolean hasLogic,
        List<FragmentConfigurationFieldSet> configuration,
        String configurationError,
        List<FragmentHierarchy> children
) {

    /** Grouping folder. */
    public static FragmentHierarchy folder(String name, String path, List<FragmentHierarchy> children) {
        return new FragmentHierarchy(name, path, false, null, null, null, false, null, null, children);
    }
}
