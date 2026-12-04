package org.example.sourcecodeanalyser.analyzer.liferay;

import org.example.sourcecodeanalyser.model.liferay.LanguageFileAnalysis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads Liferay language files ({@code Language.properties}, {@code Language_xx.properties}). */
public final class LanguageBundleAnalyzer {

    private static final Pattern FILE_NAME = Pattern.compile("^Language(?:_([A-Za-z]{2,3}(?:_[A-Za-z0-9]{2,4})?))?\\.properties$");
    private static final int SAMPLE_SIZE = 40;
    private static final int MAX_GROUPS = 15;

    /** {@code true} for the default file ({@code Language.properties}), not for a translation. */
    public static boolean isDefaultFile(String fileName) {
        return "".equals(localeOf(fileName));
    }

    /** @return the locale ({@code ""} for the default file) or {@code null} when the name is not a language file */
    public static String localeOf(String fileName) {
        Matcher matcher = FILE_NAME.matcher(fileName);
        if (!matcher.matches()) {
            return null;
        }
        return matcher.group(1) == null ? "" : matcher.group(1);
    }

    /** Key/value pairs in file order; comments, blank lines and line continuations are handled. */
    public static Map<String, String> parse(String content) {
        Map<String, String> entries = new LinkedHashMap<>();
        StringBuilder pending = null;
        for (String raw : content.split("\\R", -1)) {
            String line = raw;
            if (pending != null) {
                line = pending + line.stripLeading();
                pending = null;
            } else {
                String stripped = line.stripLeading();
                if (stripped.isEmpty() || stripped.startsWith("#") || stripped.startsWith("!")) {
                    continue;
                }
                line = stripped;
            }
            if (endsWithContinuation(line)) {
                pending = new StringBuilder(line.substring(0, line.length() - 1));
                continue;
            }
            int separator = separatorIndex(line);
            String key = (separator < 0 ? line : line.substring(0, separator)).strip();
            String value = separator < 0 ? "" : line.substring(separator + 1).strip();
            if (!key.isEmpty()) {
                entries.put(key, value);
            }
        }
        if (pending != null) {
            String line = pending.toString();
            int separator = separatorIndex(line);
            String key = (separator < 0 ? line : line.substring(0, separator)).strip();
            if (!key.isEmpty()) {
                entries.put(key, separator < 0 ? "" : line.substring(separator + 1).strip());
            }
        }
        return entries;
    }

    /**
     * @param defaultFile  content of Language.properties, or {@code null} when only translations exist
     * @param locales      locales of the translation files, sorted
     */
    public LanguageFileAnalysis analyze(String filePath, String defaultFile, List<String> locales) {

        Map<String, String> entries = parse(defaultFile == null ? "" : defaultFile);

        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String key : entries.keySet()) {
            counts.merge(prefix(key), 1, Integer::sum);
        }
        Map<String, Integer> groups = new LinkedHashMap<>();
        counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(MAX_GROUPS)
                .forEach(entry -> groups.put(entry.getKey(), entry.getValue()));

        Map<String, String> sample = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            if (sample.size() >= SAMPLE_SIZE) {
                break;
            }
            sample.put(entry.getKey(), limit(entry.getValue()));
        }

        List<String> otherKeys = new ArrayList<>();
        for (String key : entries.keySet()) {
            if (!sample.containsKey(key)) {
                otherKeys.add(key);
            }
        }

        return new LanguageFileAnalysis(
                filePath, entries.size(), groups, sample, otherKeys, new ArrayList<>(locales), null);
    }

    public LanguageFileAnalysis failed(String filePath, String message) {
        return new LanguageFileAnalysis(filePath, 0, null, null, null, message);
    }

    private static String prefix(String key) {
        int end = key.length();
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (c == '.' || c == '-') {
                end = i;
                break;
            }
        }
        return key.substring(0, end);
    }

    private static boolean endsWithContinuation(String line) {
        int backslashes = 0;
        for (int i = line.length() - 1; i >= 0 && line.charAt(i) == '\\'; i--) {
            backslashes++;
        }
        return backslashes % 2 == 1;
    }

    private static int separatorIndex(String line) {
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\\') {
                i++;
            } else if (c == '=' || c == ':') {
                return i;
            }
        }
        return -1;
    }

    private static String limit(String text) {
        return text.length() <= 120 ? text : text.substring(0, 119) + "…";
    }
}
