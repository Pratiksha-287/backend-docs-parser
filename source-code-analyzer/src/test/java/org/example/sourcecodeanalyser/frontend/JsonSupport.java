package org.example.sourcecodeanalyser.frontend;

import java.lang.reflect.Method;

/**
 * Serializes with whichever Jackson the build provides (Jackson 3 {@code tools.jackson} on Spring Boot 4,
 * otherwise Jackson 2), using a DEFAULT mapper: no inclusion configuration at all, so any omission seen in the
 * output comes from the model classes themselves.
 */
final class JsonSupport {

    private JsonSupport() {
    }

    static String toJson(Object value) {
        try {
            Class<?> mapperClass;
            Object mapper;
            try {
                mapperClass = Class.forName("tools.jackson.databind.json.JsonMapper");
                Object builder = mapperClass.getMethod("builder").invoke(null);
                mapper = builder.getClass().getMethod("build").invoke(builder);
            } catch (ClassNotFoundException jackson3Missing) {
                mapperClass = Class.forName("com.fasterxml.jackson.databind.ObjectMapper");
                mapper = mapperClass.getConstructor().newInstance();
            }
            Method write = null;
            for (Method method : mapper.getClass().getMethods()) {
                if (method.getName().equals("writeValueAsString") && method.getParameterCount() == 1) {
                    write = method;
                    break;
                }
            }
            return (String) write.invoke(mapper, value);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("no Jackson on the test classpath", exception);
        }
    }
}
