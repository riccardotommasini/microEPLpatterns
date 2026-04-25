package org.example.study;

import java.util.LinkedHashMap;
import java.util.Map;

public record StudyEvent(String type, Map<String, Object> fields) {
    public StudyEvent {
        fields = Map.copyOf(fields);
    }

    public static StudyEvent of(String type, Object... keyValues) {
        if (keyValues.length % 2 != 0) {
            throw new IllegalArgumentException("keyValues must contain an even number of values");
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            fields.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return new StudyEvent(type, fields);
    }

    public Object field(String name) {
        return fields.get(name);
    }

    @Override
    public String toString() {
        return type + fields;
    }
}
