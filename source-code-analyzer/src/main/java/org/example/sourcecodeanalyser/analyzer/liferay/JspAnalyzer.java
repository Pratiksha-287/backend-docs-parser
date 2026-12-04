package org.example.sourcecodeanalyser.analyzer.liferay;

import org.example.sourcecodeanalyser.model.liferay.JspFileAnalysis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Describes the structure of a JSP from its directives, tags and scriptlets. The page is tokenized with patterns, not
 * executed: JSP is HTML mixed with Java, so what is reported is what the page declares (tag libraries, includes, the
 * portlet URLs it builds, the language keys it shows, the form fields it posts), not what it renders.
 */
public final class JspAnalyzer {

    private static final int MAX_ITEMS = 40;

    private static final Pattern JSP_COMMENT = Pattern.compile("<%--(.*?)--%>", Pattern.DOTALL);
    private static final Pattern DIRECTIVE = Pattern.compile("<%@\\s*(\\w+)\\b(.*?)%>", Pattern.DOTALL);
    private static final Pattern ATTRIBUTE = Pattern.compile("([\\w:.-]+)\\s*=\\s*(\"([^\"]*)\"|'([^']*)')");
    private static final Pattern TAG = Pattern.compile("<([a-zA-Z][\\w-]*):([\\w-]+)");
    private static final Pattern URL_TAG = Pattern.compile("<portlet:(actionURL|renderURL|resourceURL)\\b([^>]*)>");
    private static final Pattern PORTLET_PARAM = Pattern.compile(
            "<portlet:param\\s+name\\s*=\\s*\"(mvc[A-Za-z]*|javax\\.portlet\\.action|cmd)\"\\s+value\\s*=\\s*\"([^\"]*)\"");
    private static final Pattern MESSAGE_KEY = Pattern.compile(
            "<liferay-ui:(?:message|error|success|alert)\\b[^>]*?\\bkey\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern LANGUAGE_UTIL = Pattern.compile("LanguageUtil\\.get\\([^,\"]*,\\s*\"([^\"]+)\"");
    private static final Pattern FORM_FIELD = Pattern.compile(
            "<aui:(?:input|select|field-wrapper|fieldset|button)\\b[^>]*?\\bname\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern DYNAMIC_INCLUDE = Pattern.compile(
            "<(?:jsp:include|liferay-util:include)\\b[^>]*?\\bpage\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern REACT_MODULE = Pattern.compile(
            "<react:component\\b[^>]*?\\bmodule\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern SCRIPTLET = Pattern.compile("<%(?![@=!\\-])");
    private static final Pattern EXPRESSION = Pattern.compile("<%=");
    private static final Pattern EL = Pattern.compile("\\$\\{");

    /** HTML-like prefixes that are not tag libraries. */
    private static final Set<String> NOT_TAG_LIBRARIES = Set.of("xml", "xsl", "xs", "svg", "o", "v", "w");

    public JspFileAnalysis analyze(String filePath, String content) {

        // Comments may contain markup that is not part of the page.
        String description = description(content);
        String source = JSP_COMMENT.matcher(content).replaceAll("");

        String contentType = null;
        Set<String> imports = new LinkedHashSet<>();
        Set<String> taglibs = new LinkedHashSet<>();
        Set<String> includes = new LinkedHashSet<>();

        Matcher directive = DIRECTIVE.matcher(source);
        while (directive.find()) {
            String kind = directive.group(1);
            Map<String, String> attributes = attributes(directive.group(2));
            switch (kind) {
                case "page" -> {
                    if (attributes.containsKey("contentType")) {
                        contentType = attributes.get("contentType");
                    }
                    if (attributes.containsKey("import")) {
                        for (String type : attributes.get("import").split(",")) {
                            if (!type.isBlank()) {
                                imports.add(type.strip());
                            }
                        }
                    }
                }
                case "taglib" -> {
                    String prefix = attributes.get("prefix");
                    String uri = attributes.get("uri");
                    if (prefix != null && uri != null) {
                        taglibs.add(prefix + "=" + uri);
                    }
                }
                case "include" -> {
                    if (attributes.containsKey("file")) {
                        includes.add(attributes.get("file"));
                    }
                }
                default -> {
                }
            }
        }
        addAll(includes, DYNAMIC_INCLUDE, source);

        Map<String, Integer> counted = new LinkedHashMap<>();
        Matcher tag = TAG.matcher(source);
        while (tag.find()) {
            if (!NOT_TAG_LIBRARIES.contains(tag.group(1))) {
                counted.merge(tag.group(1) + ":" + tag.group(2), 1, Integer::sum);
            }
        }
        Map<String, Integer> tags = new LinkedHashMap<>();
        counted.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(MAX_ITEMS)
                .forEach(entry -> tags.put(entry.getKey(), entry.getValue()));

        Set<String> portletUrls = new LinkedHashSet<>();
        Matcher url = URL_TAG.matcher(source);
        while (url.find()) {
            String name = attributes(url.group(2)).get("name");
            portletUrls.add(name == null ? url.group(1) : url.group(1) + ":" + name);
        }

        Set<String> commands = new LinkedHashSet<>();
        Matcher param = PORTLET_PARAM.matcher(source);
        while (param.find()) {
            commands.add(param.group(1) + "=" + param.group(2));
        }

        Set<String> messageKeys = new LinkedHashSet<>();
        addAll(messageKeys, MESSAGE_KEY, source);
        addAll(messageKeys, LANGUAGE_UTIL, source);

        Set<String> formFields = new LinkedHashSet<>();
        addAll(formFields, FORM_FIELD, source);

        Set<String> reactModules = new LinkedHashSet<>();
        addAll(reactModules, REACT_MODULE, source);

        return new JspFileAnalysis(
                filePath,
                description,
                contentType,
                cap(imports),
                cap(taglibs),
                cap(includes),
                tags,
                cap(portletUrls),
                cap(commands),
                cap(messageKeys),
                cap(formFields),
                cap(reactModules),
                positive(count(SCRIPTLET, source)),
                positive(count(EXPRESSION, source)),
                positive(count(EL, source)),
                null);
    }

    public JspFileAnalysis failed(String filePath, String message) {
        return new JspFileAnalysis(filePath, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, message);
    }

    /**
     * First line of the first leading JSP comment that is not a license header. Only comments that open the file
     * (separated by whitespace) are considered.
     */
    private static String description(String content) {
        Matcher comment = JSP_COMMENT.matcher(content);
        int position = 0;
        while (comment.find() && content.substring(position, comment.start()).isBlank()) {
            position = comment.end();
            String text = comment.group(1);
            String lower = text.toLowerCase();
            if (lower.contains("copyright") || lower.contains("license")) {
                continue;
            }
            String line = text.lines().map(String::strip).filter(l -> !l.isEmpty() && !l.startsWith("*"))
                    .findFirst().orElse("");
            if (!line.isEmpty()) {
                return line.length() <= 160 ? line : line.substring(0, 159) + "\u2026";
            }
        }
        return null;
    }

    private static Map<String, String> attributes(String text) {
        Map<String, String> attributes = new LinkedHashMap<>();
        Matcher matcher = ATTRIBUTE.matcher(text);
        while (matcher.find()) {
            attributes.put(matcher.group(1), matcher.group(3) != null ? matcher.group(3) : matcher.group(4));
        }
        return attributes;
    }

    private static void addAll(Set<String> target, Pattern pattern, String source) {
        Matcher matcher = pattern.matcher(source);
        while (matcher.find()) {
            target.add(matcher.group(1));
        }
    }

    private static int count(Pattern pattern, String source) {
        Matcher matcher = pattern.matcher(source);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private static Integer positive(int count) {
        return count > 0 ? count : null;
    }

    private static List<String> cap(Set<String> values) {
        List<String> list = new ArrayList<>(values);
        return list.size() <= MAX_ITEMS ? list : new ArrayList<>(list.subList(0, MAX_ITEMS));
    }
}
