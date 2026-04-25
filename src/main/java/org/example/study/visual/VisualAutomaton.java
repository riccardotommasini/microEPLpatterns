package org.example.study.visual;

import org.example.study.sim.AutomatonStatus;

import java.util.List;

public record VisualAutomaton(
    String id,
    String label,
    AutomatonStatus status,
    String entryStateId,
    List<VisualState> states,
    List<VisualTransition> transitions
) {
}
