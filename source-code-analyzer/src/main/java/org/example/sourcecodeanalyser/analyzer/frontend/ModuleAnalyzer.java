
package org.example.sourcecodeanalyser.analyzer.frontend;

import org.example.sourcecodeanalyser.model.clientextension.FrontendFileAnalysis;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis.FunctionInfo;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis.ExportInfo;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis.ImportInfo;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis.ImportSpecifierInfo;
import org.example.sourcecodeanalyser.model.frontend.ModuleAnalysis;
import org.example.sourcecodeanalyser.model.frontend.ModuleAnalysis.ApiEndpoint;
import org.example.sourcecodeanalyser.model.frontend.ModuleAnalysis.EntryPoint;
import org.example.sourcecodeanalyser.model.frontend.ModuleAnalysis.Relationship;
import org.example.sourcecodeanalyser.model.frontend.ReactAnalysis;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Derives module architecture from already-analyzed frontend files: which files form a module, how they
 * depend on each other, which functions call which across files and where the module starts executing.
 *
 * <p>Pure function of the per-file analysis records plus root hints; nothing is guessed from naming
 * conventions. Module roots come from configuration evidence (package.json, Client Extension descriptor,
 * Gradle/bnd files) supplied as {@link RootHint}s.</p>
 *
 * <p>All file paths stored in {@link ModuleAnalysis} are repository-relative paths.</p>
 */
@Component
public class ModuleAnalyzer {

    /** Files whose paths are relative to {@code basePath} (a repository-relative directory, "" for the root). */
    public record SourceSet(String basePath, List<FrontendFileAnalysis> files) {
    }

    /**
     * Evidence that {@code dir} (repository-relative, "" for the root) is a module root.
     * {@code declaredEntryPoints} are paths relative to {@code dir} (e.g. package.json main/module/source).
     */
    public record RootHint(String dir, String evidence, List<String> declaredEntryPoints) {
    }

    private static final List<String> EXTENSIONS = List.of(
            ".js", ".jsx", ".ts", ".tsx", ".mjs", ".cjs", ".mts", ".cts");

    private static final Set<String> ASSET_EXTENSIONS = Set.of(
            "css", "scss", "sass", "less", "svg", "png", "jpg", "jpeg", "gif", "webp", "ico", "json",
            "woff", "woff2", "ttf", "eot", "html", "md", "txt");

    private static final int MAX_REEXPORT_DEPTH = 4;

    public List<ModuleAnalysis> analyze(List<SourceSet> sets, List<RootHint> hints) {
        return analyze(sets, hints, List.of());
    }

    /**
     * Same analysis, additionally resolving imports through tsconfig/jsconfig path aliases. An import is only
     * treated as an alias when a real analyzed file matches; everything else behaves as before.
     */
    public List<ModuleAnalysis> analyze(
            List<SourceSet> sets,
            List<RootHint> hints,
            List<TsConfigPathResolver.PathConfig> pathConfigs) {

        Map<String, FrontendFileAnalysis> files = new LinkedHashMap<>();

        for (SourceSet set : sets) {
            for (FrontendFileAnalysis file : set.files()) {
                if (file.failed()) {
                    continue;
                }

                // Build a repository-relative path and normalize Windows separators.
                files.put(
                        join(set.basePath(), normalizeSeparators(file.filePath())),
                        file
                );
            }
        }

        if (files.isEmpty()) {
            return List.of();
        }

        Map<String, RootHint> hintsByDir = new LinkedHashMap<>();

        for (RootHint hint : hints) {
            String dir = trimSlashes(normalizeSeparators(hint.dir()));

            RootHint existing = hintsByDir.get(dir);

            hintsByDir.put(
                    dir,
                    existing == null
                            ? new RootHint(dir, hint.evidence(), hint.declaredEntryPoints())
                            : merge(existing, hint)
            );
        }

        Map<String, List<String>> filesByModule = new TreeMap<>();
        Map<String, String> moduleOfFile = new LinkedHashMap<>();

        for (String path : files.keySet()) {
            String module = moduleOf(path, hintsByDir);

            moduleOfFile.put(path, module);

            filesByModule.computeIfAbsent(module, key -> new ArrayList<>()).add(path);
        }

        Resolver resolver = new Resolver(files, moduleOfFile, pathConfigs == null ? List.of() : pathConfigs);

        List<ModuleAnalysis> result = new ArrayList<>();

        for (Map.Entry<String, List<String>> entry : filesByModule.entrySet()) {
            result.add(
                    buildModule(
                            entry.getKey(),
                            entry.getValue(),
                            hintsByDir.get(entry.getKey()),
                            resolver,
                            files
                    )
            );
        }

        return List.copyOf(result);
    }

    // ------------------------------------------------------------------ module grouping

    private RootHint merge(RootHint first, RootHint second) {
        List<String> entries = new ArrayList<>(first.declaredEntryPoints());

        entries.addAll(second.declaredEntryPoints());

        return new RootHint(
                first.dir(),
                first.evidence() + ", " + second.evidence(),
                entries
        );
    }

    /** Nearest ancestor directory carrying root evidence; "" (the repository root) when there is none. */
    private String moduleOf(String path, Map<String, RootHint> hints) {
        String dir = parent(path);

        while (true) {
            if (hints.containsKey(dir)) {
                return dir;
            }

            if (dir.isEmpty()) {
                return "";
            }

            dir = parent(dir);
        }
    }

    private ModuleAnalysis buildModule(
            String moduleDir,
            List<String> modulePaths,
            RootHint hint,
            Resolver resolver,
            Map<String, FrontendFileAnalysis> files
    ) {

        Set<String> external = new TreeSet<>();
        Set<String> unresolved = new TreeSet<>();

        Map<String, Relationship> relationships = new LinkedHashMap<>();
        Map<String, List<String>> roles = new TreeMap<>();

        List<ApiEndpoint> endpoints = new ArrayList<>();

        Map<String, List<String>> entryEvidence = new LinkedHashMap<>();

        // ---- declared entry points (configuration evidence)
        if (hint != null) {
            for (String declared : hint.declaredEntryPoints()) {

                String resolved = resolver.resolveFile(
                        join(moduleDir, stripDotSlash(declared))
                );

                if (resolved != null && modulePaths.contains(resolved)) {
                    entryEvidence.computeIfAbsent(resolved, key -> new ArrayList<>())
                            .add("declared in package.json");
                }
            }
        }

        for (String path : modulePaths) {

            FrontendFileAnalysis file = files.get(path);

            // Every path written to the output is already repository-relative.
            String repositoryRelativePath = path;

            ImportExportAnalysis ie = file.importExportAnalysis();
            ReactAnalysis react = file.reactAnalysis();

            // ---- file roles and mounts
            if (react != null) {

                List<String> fileRoles = new ArrayList<>();

                if (!react.components().isEmpty()) {
                    fileRoles.add("component");
                }

                if (!react.customHooks().isEmpty()) {
                    fileRoles.add("hook");
                }

                if (!react.contexts().isEmpty()) {
                    fileRoles.add("context");
                }

                if (!react.apiInteractions().isEmpty()) {
                    fileRoles.add("api");
                }

                if (!react.routes().isEmpty()) {
                    fileRoles.add("routes");
                }

                if (!fileRoles.isEmpty()) {
                    roles.put(repositoryRelativePath, fileRoles);
                }

                for (ReactAnalysis.MountInfo mount : react.mounts()) {
                    entryEvidence.computeIfAbsent(path, key -> new ArrayList<>())
                            .add(
                                    mount.kind()
                                            + (mount.rendered() == null
                                            ? ""
                                            : " <" + mount.rendered() + ">")
                            );
                }

                for (ReactAnalysis.ApiInteractionInfo api : react.apiInteractions()) {
                    endpoints.add(
                            new ApiEndpoint(
                                    api.owner() == null
                                            ? repositoryRelativePath
                                            : repositoryRelativePath + "#" + api.owner(),
                                    api.method(),
                                    api.endpoint(),
                                    api.client()
                            )
                    );
                }
            }

            if (ie == null) {
                continue;
            }

            // ---- imports / re-exports (file level)
            for (ImportInfo anImport : ie.imports()) {

                Resolution target = resolver.resolve(path, anImport.source(), moduleDir);

                String type = "require".equals(anImport.loader())
                        ? "REQUIRES"
                        : "dynamic".equals(anImport.loader())
                        ? "DYNAMIC_IMPORTS"
                        : "IMPORTS";

                register(
                        target,
                        anImport.source(),
                        path,
                        moduleDir,
                        type,
                        importedNames(anImport),
                        external,
                        unresolved,
                        relationships,
                        resolver
                );
            }

            for (ExportInfo export : ie.exports()) {

                if (export.source() != null) {

                    Resolution target = resolver.resolve(path, export.source(), moduleDir);

                    register(
                            target,
                            export.source(),
                            path,
                            moduleDir,
                            "RE_EXPORTS",
                            export.names(),
                            external,
                            unresolved,
                            relationships,
                            resolver
                    );
                }
            }

            // ---- function level: calls and renders resolved through import bindings
            Map<String, Binding> bindings = bindingsOf(path, ie, resolver, moduleDir);

            for (FunctionInfo function : file.functionAnalysis() == null
                    ? List.<FunctionInfo>of()
                    : file.functionAnalysis().functions()) {

                for (String callee : function.calls()) {

                    resolveCall(callee, bindings, resolver).ifPresent(target ->
                            addFunctionRelationship(
                                    relationships,
                                    path,
                                    function.id(),
                                    target,
                                    "CALLS",
                                    moduleDir,
                                    resolver
                            )
                    );
                }
            }

            if (react != null) {

                for (ReactAnalysis.ComponentInfo component : react.components()) {

                    if (component.function() == null) {
                        continue;
                    }

                    for (ReactAnalysis.RenderInfo render : component.renders()) {

                        Binding binding = bindings.get(render.component());

                        if (binding != null
                                && binding.exportedName() != null
                                && !"*".equals(binding.exportedName())) {

                            Target target = resolver.resolveExport(
                                    binding.targetPath(),
                                    binding.exportedName(),
                                    0
                            );

                            if (target != null && target.functionId() != null) {

                                addFunctionRelationship(
                                        relationships,
                                        path,
                                        component.function(),
                                        target,
                                        "RENDERS",
                                        moduleDir,
                                        resolver
                                );
                            }
                        }
                    }
                }
            }
        }

        // ---- assemble entry points
        List<EntryPoint> entryPoints = new ArrayList<>();

        for (Map.Entry<String, List<String>> entry : entryEvidence.entrySet()) {

            // entry.getKey() is already repository-relative.
            entryPoints.add(
                    new EntryPoint(
                            entry.getKey(),
                            String.join("; ", new LinkedHashSet<>(entry.getValue()))
                    )
            );
        }

        // ---- assemble file list
        // Do not strip moduleDir: keep repository-relative paths.
        List<String> repositoryRelativeFiles = modulePaths.stream()
                .sorted()
                .toList();

        return new ModuleAnalysis(
                moduleDir.isEmpty() ? "." : moduleDir,
                hint == null ? null : hint.evidence(),
                entryPoints,
                repositoryRelativeFiles,
                roles,
                List.copyOf(relationships.values()),
                List.copyOf(external),
                endpoints,
                List.copyOf(unresolved)
        );
    }

    // ------------------------------------------------------------------ relationships

    private void register(
            Resolution target,
            String source,
            String fromPath,
            String moduleDir,
            String type,
            List<String> names,
            Set<String> external,
            Set<String> unresolved,
            Map<String, Relationship> relationships,
            Resolver resolver
    ) {

        switch (target.kind()) {

            case INTERNAL -> {

                String targetModule = resolver.moduleOfFile.get(target.path());

                boolean sameModule = targetModule.equals(moduleDir);

                String key = type + "|" + fromPath + "|" + target.path();

                // Both paths are repository-relative, including cross-module targets.
                String from = fromPath;
                String to = target.path();

                Relationship existing = relationships.get(key);

                List<String> merged = new ArrayList<>(
                        existing == null ? List.of() : existing.names()
                );

                for (String name : names) {
                    if (!merged.contains(name)) {
                        merged.add(name);
                    }
                }

                relationships.put(
                        key,
                        new Relationship(
                                from,
                                to,
                                type,
                                sameModule
                                        ? null
                                        : (targetModule.isEmpty() ? "." : targetModule),
                                merged
                        )
                );
            }

            case EXTERNAL -> external.add(target.packageName());

            case UNRESOLVED -> unresolved.add(source);

            case IGNORED -> {
                // Asset imports are intentionally ignored.
            }
        }
    }

    private void addFunctionRelationship(
            Map<String, Relationship> relationships,
            String fromPath,
            String fromFunction,
            Target target,
            String type,
            String moduleDir,
            Resolver resolver
    ) {

        String targetModule = resolver.moduleOfFile.get(target.path());

        boolean sameModule = targetModule.equals(moduleDir);

        // Keep repository-relative file paths and append the function ID.
        String from = fromPath + "#" + fromFunction;
        String to = target.path() + "#" + target.functionId();

        relationships.putIfAbsent(
                type + "|" + from + "|" + to,
                new Relationship(
                        from,
                        to,
                        type,
                        sameModule
                                ? null
                                : (targetModule.isEmpty() ? "." : targetModule),
                        List.of()
                )
        );
    }

    private List<String> importedNames(ImportInfo anImport) {

        List<String> names = new ArrayList<>();

        for (ImportSpecifierInfo specifier : anImport.structuredSpecifiers()) {

            switch (specifier.kind()) {

                case "default" -> names.add("default");

                case "namespace" -> names.add("*");

                default -> names.add(specifier.effectiveImportedName());
            }
        }

        return names;
    }

    /** local binding name -> where it comes from */
    private record Binding(String targetPath, String exportedName) {
    }

    private Map<String, Binding> bindingsOf(
            String path,
            ImportExportAnalysis ie,
            Resolver resolver,
            String moduleDir
    ) {

        Map<String, Binding> bindings = new LinkedHashMap<>();

        for (ImportInfo anImport : ie.imports()) {

            Resolution target = resolver.resolve(path, anImport.source(), moduleDir);

            if (target.kind() != ResolutionKind.INTERNAL) {
                continue;
            }

            for (ImportSpecifierInfo specifier : anImport.structuredSpecifiers()) {

                String exported = switch (specifier.kind()) {
                    case "default" -> "default";
                    case "namespace" -> "*";
                    default -> specifier.effectiveImportedName();
                };

                bindings.put(
                        specifier.localName(),
                        new Binding(target.path(), exported)
                );
            }
        }

        return bindings;
    }

    private Optional<Target> resolveCall(
            String callee,
            Map<String, Binding> bindings,
            Resolver resolver
    ) {

        int dot = callee.indexOf('.');

        String head = dot < 0 ? callee : callee.substring(0, dot);

        Binding binding = bindings.get(head);

        if (binding == null) {
            return Optional.empty();
        }

        String exportedName;

        if ("*".equals(binding.exportedName())) {

            if (dot < 0) {
                return Optional.empty();
            }

            String rest = callee.substring(dot + 1);

            exportedName = rest.contains(".") ? null : rest;

        } else {

            exportedName = dot < 0 ? binding.exportedName() : null;
        }

        if (exportedName == null) {
            return Optional.empty();
        }

        Target target = resolver.resolveExport(
                binding.targetPath(),
                exportedName,
                0
        );

        return target == null || target.functionId() == null
                ? Optional.empty()
                : Optional.of(target);
    }

    // ------------------------------------------------------------------ resolution

    private enum ResolutionKind {
        INTERNAL,
        EXTERNAL,
        UNRESOLVED,
        IGNORED
    }

    private record Resolution(
            ResolutionKind kind,
            String path,
            String packageName
    ) {
    }

    private record Target(
            String path,
            String functionId
    ) {
    }

    private final class Resolver {

        private final Map<String, FrontendFileAnalysis> files;

        final Map<String, String> moduleOfFile;

        private final List<TsConfigPathResolver.PathConfig> pathConfigs;

        Resolver(
                Map<String, FrontendFileAnalysis> files,
                Map<String, String> moduleOfFile
        ) {
            this(files, moduleOfFile, List.of());
        }

        Resolver(
                Map<String, FrontendFileAnalysis> files,
                Map<String, String> moduleOfFile,
                List<TsConfigPathResolver.PathConfig> pathConfigs
        ) {
            this.files = files;
            this.moduleOfFile = moduleOfFile;
            this.pathConfigs = pathConfigs;
        }

        Resolution resolve(
                String fromPath,
                String specifier,
                String moduleDir
        ) {

            if (specifier == null || specifier.isEmpty()) {
                return new Resolution(ResolutionKind.IGNORED, null, null);
            }

            if (specifier.startsWith(".")) {

                String found = resolveFile(
                        normalize(join(parent(fromPath), specifier))
                );

                if (found != null) {
                    return new Resolution(ResolutionKind.INTERNAL, found, null);
                }

                return new Resolution(
                        isAsset(specifier)
                                ? ResolutionKind.IGNORED
                                : ResolutionKind.UNRESOLVED,
                        null,
                        null
                );
            }

            // tsconfig/jsconfig path aliases: only when an analyzed file really matches.
            for (String candidate : TsConfigPathResolver.candidates(pathConfigs, fromPath, specifier)) {
                String found = resolveFile(candidate);

                if (found != null) {
                    return new Resolution(ResolutionKind.INTERNAL, found, null);
                }
            }

            // Path aliases cannot be resolved without bundler/tsconfig knowledge.
            if (specifier.startsWith("@/")
                    || specifier.startsWith("~")
                    || specifier.startsWith("#")
                    || specifier.startsWith("/")) {

                return new Resolution(ResolutionKind.UNRESOLVED, null, null);
            }

            // baseUrl-style import relative to the module root, only when a real file matches.
            String rooted = resolveFile(
                    normalize(join(moduleDir, specifier))
            );

            if (rooted != null) {
                return new Resolution(ResolutionKind.INTERNAL, rooted, null);
            }

            return new Resolution(
                    ResolutionKind.EXTERNAL,
                    null,
                    packageName(specifier)
            );
        }

        /** Exact file, file with a known extension, TS-style .js -> .ts, or directory index. */
        String resolveFile(String base) {

            if (files.containsKey(base)) {
                return base;
            }

            for (String extension : EXTENSIONS) {
                if (files.containsKey(base + extension)) {
                    return base + extension;
                }
            }

            int dot = base.lastIndexOf('.');

            if (dot > 0 && (
                    base.endsWith(".js")
                            || base.endsWith(".jsx")
                            || base.endsWith(".mjs")
                            || base.endsWith(".cjs")
            )) {

                String stem = base.substring(0, dot);

                for (String extension : EXTENSIONS) {
                    if (files.containsKey(stem + extension)) {
                        return stem + extension;
                    }
                }
            }

            for (String extension : EXTENSIONS) {
                if (files.containsKey(base + "/index" + extension)) {
                    return base + "/index" + extension;
                }
            }

            return null;
        }

        /** Finds the function (or component function) that {@code file} exports as {@code exportedName}. */
        Target resolveExport(
                String path,
                String exportedName,
                int depth
        ) {

            FrontendFileAnalysis file = files.get(path);

            if (file == null
                    || depth > MAX_REEXPORT_DEPTH
                    || file.importExportAnalysis() == null) {

                return null;
            }

            String local = null;

            for (ExportInfo export : file.importExportAnalysis().exports()) {

                if (export.source() != null) {
                    continue;
                }

                if ("default".equals(exportedName)
                        && export.kind().startsWith("DEFAULT")
                        && !export.names().isEmpty()) {

                    local = export.names().get(0);

                } else if (!"default".equals(exportedName)
                        && !export.kind().startsWith("DEFAULT")) {

                    for (String name : export.names()) {

                        int as = name.indexOf(" as ");

                        String original = as < 0 ? name : name.substring(0, as);
                        String exposed = as < 0 ? name : name.substring(as + 4);

                        if (exposed.equals(exportedName)) {
                            local = original;
                        }
                    }
                }

                if (local != null) {
                    break;
                }
            }

            if (local != null) {
                return new Target(path, functionNamed(file, local));
            }

            // Follow barrel re-exports:
            // export { a } from './a'
            // export * from './a'
            // export { default as A } from './a'
            for (ExportInfo export : file.importExportAnalysis().exports()) {

                if (export.source() == null) {
                    continue;
                }

                Resolution next = resolve(
                        path,
                        export.source(),
                        moduleOfFile.getOrDefault(path, "")
                );

                if (next.kind() != ResolutionKind.INTERNAL) {
                    continue;
                }

                if ("ALL".equals(export.kind())) {

                    Target found = resolveExport(
                            next.path(),
                            exportedName,
                            depth + 1
                    );

                    if (found != null && found.functionId() != null) {
                        return found;
                    }

                    continue;
                }

                for (String name : export.names()) {

                    int as = name.indexOf(" as ");

                    String original = as < 0 ? name : name.substring(0, as);
                    String exposed = as < 0 ? name : name.substring(as + 4);

                    if (exposed.equals(exportedName)) {
                        return resolveExport(
                                next.path(),
                                original,
                                depth + 1
                        );
                    }
                }
            }

            return null;
        }

        private String functionNamed(
                FrontendFileAnalysis file,
                String name
        ) {

            if (file.functionAnalysis() == null) {
                return null;
            }

            for (FunctionInfo function : file.functionAnalysis().functions()) {

                if (function.parent() == null && name.equals(function.name())) {
                    return function.id();
                }
            }

            return null;
        }
    }

    // ------------------------------------------------------------------ path helpers

    private static boolean isAsset(String specifier) {

        int dot = specifier.lastIndexOf('.');
        int slash = specifier.lastIndexOf('/');

        return dot > slash
                && ASSET_EXTENSIONS.contains(
                        specifier.substring(dot + 1).toLowerCase()
                );
    }

    private static String packageName(String specifier) {

        String[] parts = specifier.split("/");

        if (specifier.startsWith("@") && parts.length >= 2) {
            return parts[0] + "/" + parts[1];
        }

        return parts[0];
    }

    static String normalizeSeparators(String path) {
        return path == null ? "" : path.replace('\\', '/');
    }

    private static String trimSlashes(String path) {

        String result = path;

        while (result.startsWith("/")) {
            result = result.substring(1);
        }

        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }

        return result.equals(".") ? "" : result;
    }

    private static String stripDotSlash(String path) {

        String result = normalizeSeparators(path);

        while (result.startsWith("./")) {
            result = result.substring(2);
        }

        return result;
    }

    private static String join(String base, String relative) {

        String left = trimSlashes(normalizeSeparators(base));
        String right = normalizeSeparators(relative);

        return left.isEmpty()
                ? right
                : right.isEmpty()
                ? left
                : left + "/" + right;
    }

    private static String parent(String path) {

        int slash = path.lastIndexOf('/');

        return slash < 0 ? "" : path.substring(0, slash);
    }

    private static String normalize(String path) {

        Deque<String> parts = new ArrayDeque<>();

        for (String part : path.split("/")) {

            if (part.isEmpty() || part.equals(".")) {
                continue;
            }

            if (part.equals("..")) {

                if (!parts.isEmpty()) {
                    parts.removeLast();
                }

            } else {

                parts.addLast(part);
            }
        }

        return String.join("/", parts);
    }
}
