package org.example.sourcecodeanalyser.discovery;

import org.example.sourcecodeanalyser.model.clientextension.FrontendFileAnalysis;
import org.example.sourcecodeanalyser.model.frontend.FragmentHierarchy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Finds the fragments of a Liferay workspace and describes them.
 *
 * <p>Rule: a folder below {@code fragments/} that contains a file named exactly {@code fragment.json} is a fragment.
 * Folders without it (collections, nested {@code fragments} folders, or loose script folders) are never fragments.
 * Discovery reads the file system directly, so a fragment is found even when the scanner skipped one of its files.</p>
 */
public final class FragmentDiscovery {

    public static final String FRAGMENTS_FOLDER = "fragments";
    public static final String FRAGMENT_FILE = "fragment.json";

    private FragmentDiscovery() {
    }

    /**
     * Builds the tree below {@code <repositoryRoot>/fragments}.
     *
     * @param frontendAnalysis analysis of the repository's frontend files (used to set {@code hasLogic})
     */
    public static List<FragmentHierarchy> discover(Path repositoryRoot, List<FrontendFileAnalysis> frontendAnalysis)
            throws IOException {

        Path root = repositoryRoot.toAbsolutePath().normalize();
        Path fragmentsRoot = root.resolve(FRAGMENTS_FOLDER);
        if (!Files.isDirectory(fragmentsRoot)) {
            return List.of();
        }

        List<Path> fragmentFolders;
        try (Stream<Path> paths = Files.walk(fragmentsRoot)) {
            fragmentFolders = paths
                    .filter(Files::isRegularFile)
                    .filter(file -> file.getFileName().toString().equals(FRAGMENT_FILE))
                    .map(Path::getParent)
                    .distinct()
                    .sorted()
                    .toList();
        }

        Node top = new Node(FRAGMENTS_FOLDER, FRAGMENTS_FOLDER);
        for (Path folder : fragmentFolders) {
            Node current = top;
            Path relative = fragmentsRoot.relativize(folder.toAbsolutePath().normalize());
            for (Path segment : relative) {
                String name = segment.toString();
                Node parent = current;
                current = parent.children.computeIfAbsent(name, n -> new Node(n, parent.path + "/" + n));
            }
            current.fragmentFolder = folder;
        }

        return top.children.values().stream().map(node -> convert(node, frontendAnalysis)).toList();
    }

    /**
     * Drops frontend entries of fragment files that were analyzed but produced no findings (no functions, React or
     * import/export information). They carry nothing but a path, which is what made the documentation fill cells with
     * "none". Failed entries are kept, and everything outside {@code fragments/} is untouched.
     */
    public static List<FrontendFileAnalysis> withoutEmptyFragmentEntries(List<FrontendFileAnalysis> entries) {
        List<FrontendFileAnalysis> kept = new ArrayList<>(entries.size());
        for (FrontendFileAnalysis entry : entries) {
            if (!isInsideFragments(entry) || entry.failed() || hasFindings(entry)) {
                kept.add(entry);
            }
        }
        return kept;
    }

    private static boolean isInsideFragments(FrontendFileAnalysis entry) {
        String path = entry.filePath() == null ? "" : entry.filePath().replace('\\', '/');
        return path.startsWith(FRAGMENTS_FOLDER + "/");
    }

    private static boolean hasFindings(FrontendFileAnalysis entry) {
        return entry.importExportAnalysis() != null
                || entry.functionAnalysis() != null
                || entry.reactAnalysis() != null;
    }

    private static FragmentHierarchy convert(Node node, List<FrontendFileAnalysis> frontendAnalysis) {
        List<FragmentHierarchy> children = node.children.values().stream()
                .map(child -> convert(child, frontendAnalysis))
                .toList();

        if (node.fragmentFolder == null) {
            return FragmentHierarchy.folder(node.name, node.path, children);
        }

        String json = read(node.fragmentFolder.resolve(FRAGMENT_FILE));
        FragmentConfigurationReader.Result configuration =
                FragmentConfigurationReader.read(node.fragmentFolder, stringValue(json, "configurationPath"));
        return new FragmentHierarchy(
                node.name,
                node.path,
                true,
                stringValue(json, "name"),
                stringValue(json, "type"),
                fileNames(node.fragmentFolder),
                hasLogic(node.path, frontendAnalysis),
                configuration == null ? null : configuration.fieldSets(),
                configuration == null ? null : configuration.error(),
                children);
    }

    private static boolean hasLogic(String fragmentPath, List<FrontendFileAnalysis> frontendAnalysis) {
        String prefix = fragmentPath + "/";
        for (FrontendFileAnalysis entry : frontendAnalysis) {
            String path = entry.filePath() == null ? "" : entry.filePath().replace('\\', '/');
            if (path.startsWith(prefix) && !entry.failed() && hasFindings(entry)) {
                return true;
            }
        }
        return false;
    }

    private static List<String> fileNames(Path folder) {
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(Files::isRegularFile).map(file -> file.getFileName().toString()).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    /**
     * Value of a top-level string property. fragment.json files in real workspaces are not always strictly valid JSON
     * (trailing commas), so the two flat string properties are read leniently instead of through a JSON parser.
     */
    static String stringValue(String json, String key) {
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json);
        if (!matcher.find()) {
            return null;
        }
        return matcher.group(1).replace("\\\"", "\"").replace("\\\\", "\\");
    }

    private static final class Node {
        private final String name;
        private final String path;
        private final Map<String, Node> children = new LinkedHashMap<>();
        private Path fragmentFolder;

        private Node(String name, String path) {
            this.name = name;
            this.path = path;
        }
    }
}
