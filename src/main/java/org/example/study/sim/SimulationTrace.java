package org.example.study.sim;

import java.util.List;

public record SimulationTrace(String scenarioId, String scenarioName, String patternDebug, List<TraceFrame> frames) {
}
