package org.example.sourcecodeanalyser.java;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Mapper-independent, deterministic text rendering of an analysis model: every public getter / record component,
 * null and empty values omitted (what the application's global non_empty setting produces), keys sorted.
 * Two models with the same dump serialize to the same JSON structure.
 */
final class CanonicalDump {

    private CanonicalDump() {
    }

    static String dump(Object value) {
        StringBuilder out = new StringBuilder();
        write(value, 0, out);
        return out.toString();
    }

    private static boolean isEmpty(Object value) {
        return value == null
                || (value instanceof CharSequence text && text.length() == 0)
                || (value instanceof Collection<?> collection && collection.isEmpty())
                || (value instanceof Map<?, ?> map && map.isEmpty());
    }

    private static void write(Object value, int depth, StringBuilder out) {
        String indent = "  ".repeat(depth);
        if (value instanceof CharSequence || value instanceof Number || value instanceof Boolean
                || value instanceof Enum<?> || value instanceof java.nio.file.Path) {
            out.append(indent).append(value).append('\n');
        } else if (value instanceof Collection<?> collection) {
            for (Object element : collection) {
                if (!isEmpty(element)) {
                    out.append(indent).append("-\n");
                    write(element, depth + 1, out);
                }
            }
        } else if (value instanceof Map<?, ?> map) {
            Map<String, Object> sorted = new TreeMap<>();
            map.forEach((k, v) -> sorted.put(String.valueOf(k), v));
            sorted.forEach((k, v) -> {
                if (!isEmpty(v)) {
                    out.append(indent).append(k).append(":\n");
                    write(v, depth + 1, out);
                }
            });
        } else if (value != null) {
            Map<String, Object> properties = new TreeMap<>();
            if (value.getClass().isRecord()) {
                for (RecordComponent component : value.getClass().getRecordComponents()) {
                    properties.put(component.getName(), invoke(component.getAccessor(), value));
                }
            } else {
                List<Method> methods = new ArrayList<>(List.of(value.getClass().getMethods()));
                methods.sort(Comparator.comparing(Method::getName));
                for (Method method : methods) {
                    String name = method.getName();
                    if (method.getParameterCount() != 0 || Modifier.isStatic(method.getModifiers())
                            || method.getDeclaringClass() == Object.class) {
                        continue;
                    }
                    if (name.startsWith("get") && name.length() > 3) {
                        properties.put(Character.toLowerCase(name.charAt(3)) + name.substring(4), invoke(method, value));
                    } else if (name.startsWith("is") && name.length() > 2) {
                        properties.put(Character.toLowerCase(name.charAt(2)) + name.substring(3), invoke(method, value));
                    }
                }
            }
            properties.forEach((k, v) -> {
                if (!isEmpty(v)) {
                    out.append(indent).append(k).append(":\n");
                    write(v, depth + 1, out);
                }
            });
        }
    }

    private static Object invoke(Method method, Object target) {
        try {
            return method.invoke(target);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
