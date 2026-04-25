package org.example.study.sim;

import java.util.List;

public record TraceFrame(
    int index,
    InputStep step,
    List<AutomatonSnapshot> automata,
    List<PatternMatch> matches,
    int activeCount,
    int completedCount,
    int expiredCount,
    int totalHistoricalCount
) {
}
