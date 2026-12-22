package com.learningplatform.study.model;

import java.util.List;
import java.util.Map;

/** Short names for the parts of a JSON schema. Every property is required. */
public final class Schema {
    public static final Map<String, Object> TEXT = Map.of("type", "string");
    public static final Map<String, Object> NUMBER = Map.of("type", "integer");

    private Schema() {}

    public static Map<String, Object> object(Map<String, Object> properties) {
        return Map.of("type", "object", "properties", properties, "required", properties.keySet().stream().sorted().toList());
    }

    public static Map<String, Object> list(Map<String, Object> items) {
        return Map.of("type", "array", "items", items);
    }

    public static Map<String, Object> oneOf(String... values) {
        return Map.of("type", "string", "enum", List.of(values));
    }
}
