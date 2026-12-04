package org.example.sourcecodeanalyser.discovery;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Small JSON reader for files that real workspaces keep in a slightly relaxed form: trailing commas and
 * {@code //} or {@code /* *}{@code /} comments are accepted (the Liferay fragment export itself writes strict JSON, hand-edited files often do not).
 * Result types: {@code Map<String,Object>} (insertion order kept), {@code List<Object>}, {@code String},
 * {@code Long}, {@code Double}, {@code Boolean} and {@code null}.
 */
final class LenientJson {

    private final String text;
    private int position;

    private LenientJson(String text) {
        this.text = text;
    }

    /** @throws IllegalArgumentException with the position of the first problem */
    static Object parse(String text) {
        String source = text.startsWith("\uFEFF") ? text.substring(1) : text;
        LenientJson reader = new LenientJson(source);
        reader.skip();
        Object value = reader.value();
        reader.skip();
        if (reader.position < source.length()) {
            throw reader.error("unexpected content after the value");
        }
        return value;
    }

    private Object value() {
        if (position >= text.length()) {
            throw error("unexpected end of file");
        }
        char c = text.charAt(position);
        return switch (c) {
            case '{' -> object();
            case '[' -> array();
            case '"' -> string();
            default -> literal();
        };
    }

    private Map<String, Object> object() {
        Map<String, Object> map = new LinkedHashMap<>();
        position++;
        skip();
        while (true) {
            if (position >= text.length()) {
                throw error("unterminated object");
            }
            if (text.charAt(position) == '}') {
                position++;
                return map;
            }
            if (text.charAt(position) != '"') {
                throw error("property name must be a string");
            }
            String key = string();
            skip();
            if (position >= text.length() || text.charAt(position) != ':') {
                throw error("':' expected");
            }
            position++;
            skip();
            map.put(key, value());
            skip();
            if (position < text.length() && text.charAt(position) == ',') {
                position++;
                skip();
            } else if (position >= text.length() || text.charAt(position) != '}') {
                throw error("',' or '}' expected");
            }
        }
    }

    private List<Object> array() {
        List<Object> list = new ArrayList<>();
        position++;
        skip();
        while (true) {
            if (position >= text.length()) {
                throw error("unterminated array");
            }
            if (text.charAt(position) == ']') {
                position++;
                return list;
            }
            list.add(value());
            skip();
            if (position < text.length() && text.charAt(position) == ',') {
                position++;
                skip();
            } else if (position >= text.length() || text.charAt(position) != ']') {
                throw error("',' or ']' expected");
            }
        }
    }

    private String string() {
        StringBuilder out = new StringBuilder();
        position++;
        while (position < text.length()) {
            char c = text.charAt(position++);
            if (c == '"') {
                return out.toString();
            }
            if (c != '\\') {
                out.append(c);
                continue;
            }
            if (position >= text.length()) {
                break;
            }
            char escaped = text.charAt(position++);
            switch (escaped) {
                case '"', '\\', '/' -> out.append(escaped);
                case 'b' -> out.append('\b');
                case 'f' -> out.append('\f');
                case 'n' -> out.append('\n');
                case 'r' -> out.append('\r');
                case 't' -> out.append('\t');
                case 'u' -> {
                    if (position + 4 > text.length()) {
                        throw error("incomplete \\u escape");
                    }
                    try {
                        out.append((char) Integer.parseInt(text.substring(position, position + 4), 16));
                    } catch (NumberFormatException exception) {
                        throw error("invalid \\u escape");
                    }
                    position += 4;
                }
                default -> throw error("invalid escape \\" + escaped);
            }
        }
        throw error("unterminated string");
    }

    private Object literal() {
        int start = position;
        while (position < text.length() && ",]}".indexOf(text.charAt(position)) < 0
                && !Character.isWhitespace(text.charAt(position))) {
            position++;
        }
        String token = text.substring(start, position);
        switch (token) {
            case "true":
                return Boolean.TRUE;
            case "false":
                return Boolean.FALSE;
            case "null":
                return null;
            case "":
                throw error("value expected");
            default:
                try {
                    return token.matches("-?\\d+") ? (Object) Long.valueOf(token) : (Object) Double.valueOf(token);
                } catch (NumberFormatException exception) {
                    position = start;
                    throw error("invalid value '" + token + "'");
                }
        }
    }

    private void skip() {
        while (position < text.length()) {
            char c = text.charAt(position);
            if (Character.isWhitespace(c)) {
                position++;
            } else if (text.startsWith("//", position)) {
                while (position < text.length() && text.charAt(position) != '\n') {
                    position++;
                }
            } else if (text.startsWith("/*", position)) {
                int end = text.indexOf("*/", position + 2);
                if (end < 0) {
                    throw error("unterminated comment");
                }
                position = end + 2;
            } else {
                return;
            }
        }
    }

    private IllegalArgumentException error(String message) {
        int line = 1;
        int column = 1;
        for (int i = 0; i < Math.min(position, text.length()); i++) {
            if (text.charAt(i) == '\n') {
                line++;
                column = 1;
            } else {
                column++;
            }
        }
        return new IllegalArgumentException(message + " (line " + line + ", column " + column + ")");
    }
}
