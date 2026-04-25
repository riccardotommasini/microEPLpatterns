package org.example.study.pattern;

import org.example.study.StudyEvent;
import org.example.study.expr.Expr;

import java.util.Map;
import java.util.Optional;

public record EventPattern(String type, Optional<String> tag, Optional<Expr> filter) implements Pattern {
    public boolean matches(StudyEvent event, Map<String, StudyEvent> bindings) {
        return type.equals(event.type()) && filter.map(expr -> expr.evalBool(event, bindings)).orElse(true);
    }

    public Map<String, StudyEvent> bind(StudyEvent event, Map<String, StudyEvent> bindings) {
        if (tag.isEmpty()) {
            return bindings;
        }
        return new java.util.LinkedHashMap<>() {{
            putAll(bindings);
            put(tag.get(), event);
        }};
    }

    @Override
    public String debug() {
        String tagText = tag.map(value -> value + "=").orElse("");
        String filterText = filter.map(value -> "(" + value + ")").orElse("");
        return tagText + type + filterText;
    }
}
