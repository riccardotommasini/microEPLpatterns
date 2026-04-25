package org.example.study.sim;

import org.example.study.StudyEvent;

import java.util.Map;

public record PatternMatch(String automatonId, Map<String, StudyEvent> bindings) {
}
