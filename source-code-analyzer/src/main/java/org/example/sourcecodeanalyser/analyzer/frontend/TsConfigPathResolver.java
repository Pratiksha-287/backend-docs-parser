package org.example.sourcecodeanalyser.analyzer.frontend;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Resolves TypeScript path aliases ({@code compilerOptions.paths} and {@code baseUrl} of tsconfig.json or
 * jsconfig.json), including values inherited through relative {@code extends}. Pure: configuration files are read by
 * the caller through a loader function, all paths are repository-relative with {@code /} separators.
 */
public final class TsConfigPathResolver {

    private static final int MAX_EXTENDS_DEPTH = 6;

    /**
     * Effective configuration of one tsconfig.
     *
     * @param dir       folder of the tsconfig ("" for the repository root)
     * @param baseDir   folder baseUrl points to, or {@code null}
     * @param paths     alias pattern to target patterns
     * @param pathsBase folder the targets of {@code paths} are relative to
     */
    public record PathConfig(String dir, String baseDir, Map<String, List<String>> paths, String pathsBase) {

        public boolean isUseful() {
            return baseDir != null || (paths != null && !paths.isEmpty());
        }
    }

    private TsConfigPathResolver() {
    }

    /**
     * @param file   repository-relative path of the tsconfig/jsconfig
     * @param loader returns the parsed JSON object of a repository-relative file, or {@code null} when it does not
     *               exist or is not valid
     */
    public static PathConfig load(String file, Function<String, Map<String, Object>> loader) {
        Merged merged = merge(file, loader, 0);
        if (merged == null) {
            return null;
        }
        String pathsBase = merged.baseDir() != null ? merged.baseDir() : merged.pathsDir();
        return new PathConfig(parent(file), merged.baseDir(), merged.paths(), pathsBase);
    }

    private record Merged(String baseDir, Map<String, List<String>> paths, String pathsDir) {
    }

    private static Merged merge(String file, Function<String, Map<String, Object>> loader, int depth) {

        Map<String, Object> config = loader.apply(file);
        if (config == null) {
            return null;
        }

        String baseDir = null;
        Map<String, List<String>> paths = Map.of();
        String pathsDir = null;

        if (depth < MAX_EXTENDS_DEPTH) {
            for (String parentFile : extendsOf(file, config)) {
                Merged parent = merge(parentFile, loader, depth + 1);
                if (parent != null) {
                    if (parent.baseDir() != null) {
                        baseDir = parent.baseDir();
                    }
                    if (!parent.paths().isEmpty()) {
                        paths = parent.paths();
                        pathsDir = parent.pathsDir();
                    }
                }
            }
        }

        if (config.get("compilerOptions") instanceof Map<?, ?> options) {
            if (options.get("baseUrl") instanceof String baseUrl) {
                baseDir = normalize(join(parent(file), baseUrl));
            }
            if (options.get("paths") instanceof Map<?, ?> declared) {
                Map<String, List<String>> own = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : declared.entrySet()) {
                    List<String> targets = new ArrayList<>();
                    if (entry.getValue() instanceof List<?> list) {
                        list.forEach(target -> targets.add(String.valueOf(target)));
                    }
                    own.put(String.valueOf(entry.getKey()), targets);
                }
                paths = own;
                pathsDir = parent(file);
            }
        }
        return new Merged(baseDir, paths, pathsDir);
    }

    private static List<String> extendsOf(String file, Map<String, Object> config) {
        List<String> result = new ArrayList<>();
        Object value = config.get("extends");
        List<?> values = value instanceof List<?> list ? list : value == null ? List.of() : List.of(value);
        for (Object item : values) {
            String extended = String.valueOf(item);
            if (extended.startsWith(".")) {
                String path = normalize(join(parent(file), extended));
                result.add(path.endsWith(".json") ? path : path + ".json");
            }
        }
        return result;
    }

    /**
     * Candidate files (without extension handling) an import may refer to, nearest tsconfig first. The caller checks
     * which candidate exists.
     */
    public static List<String> candidates(List<PathConfig> configs, String fromPath, String specifier) {

        if (configs == null || configs.isEmpty() || specifier == null || specifier.isEmpty()
                || specifier.startsWith(".")) {
            return List.of();
        }

        List<String> candidates = new ArrayList<>();
        configs.stream()
                .filter(config -> config.dir().isEmpty() || fromPath.startsWith(config.dir() + "/"))
                .sorted(Comparator.comparingInt((PathConfig config) -> config.dir().length()).reversed())
                .forEach(config -> {

                    String bestPattern = null;
                    String bestCapture = null;
                    int bestLength = -1;
                    for (String pattern : config.paths() == null ? List.<String>of() : config.paths().keySet()) {
                        String capture = match(pattern, specifier);
                        if (capture != null && prefixLength(pattern) > bestLength) {
                            bestPattern = pattern;
                            bestCapture = capture;
                            bestLength = prefixLength(pattern);
                        }
                    }
                    if (bestPattern != null) {
                        for (String target : config.paths().get(bestPattern)) {
                            candidates.add(normalize(join(config.pathsBase(), target.replace("*", bestCapture))));
                        }
                    }
                    if (config.baseDir() != null) {
                        candidates.add(normalize(join(config.baseDir(), specifier)));
                    }
                });
        return candidates;
    }

    /** The text matched by {@code *}, "" for an exact pattern, or {@code null} when the pattern does not match. */
    static String match(String pattern, String specifier) {
        int star = pattern.indexOf('*');
        if (star < 0) {
            return pattern.equals(specifier) ? "" : null;
        }
        String prefix = pattern.substring(0, star);
        String suffix = pattern.substring(star + 1);
        if (specifier.length() >= prefix.length() + suffix.length()
                && specifier.startsWith(prefix) && specifier.endsWith(suffix)) {
            return specifier.substring(prefix.length(), specifier.length() - suffix.length());
        }
        return null;
    }

    private static int prefixLength(String pattern) {
        int star = pattern.indexOf('*');
        return star < 0 ? pattern.length() : star;
    }

    static String parent(String file) {
        int slash = file.lastIndexOf('/');
        return slash < 0 ? "" : file.substring(0, slash);
    }

    static String join(String base, String relative) {
        if (relative.startsWith("/")) {
            return relative.substring(1);
        }
        return base == null || base.isEmpty() ? relative : base + "/" + relative;
    }

    static String normalize(String path) {
        List<String> parts = new ArrayList<>();
        for (String part : path.replace('\\', '/').split("/")) {
            if (part.isEmpty() || part.equals(".")) {
                continue;
            }
            if (part.equals("..")) {
                if (!parts.isEmpty()) {
                    parts.remove(parts.size() - 1);
                }
            } else {
                parts.add(part);
            }
        }
        return String.join("/", parts);
    }
}
