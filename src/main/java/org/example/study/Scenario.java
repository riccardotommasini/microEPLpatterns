package org.example.study;

import org.example.study.pattern.Pattern;
import org.example.study.sim.InputStep;

import java.util.List;

public record Scenario(String id, String name, String description, Pattern pattern, List<InputStep> steps) {
}
