package org.example.study.sim;

import org.example.study.pattern.Pattern;

import java.util.List;

public final class PatternSimulator {
    public SimulationTrace simulate(String scenarioId, String scenarioName, Pattern pattern, List<InputStep> steps) {
        PatternRunner runner = new PatternRunner(scenarioId, scenarioName, pattern);
        for (InputStep step : steps) {
            runner.accept(step);
        }
        return runner.currentTrace();
    }
}
