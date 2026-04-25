package org.example.study;

import org.example.study.pattern.Patterns;
import org.example.study.sim.EventStep;
import org.example.study.sim.PatternSimulator;
import org.example.study.visual.DotExporter;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertTrue;

public class DotExporterTest {
    @Test
    public void exportsStableDotWithStatusStyling() {
        var pattern = Patterns.event("A").as("a").followedBy(Patterns.event("B").as("b").build());
        var trace = new PatternSimulator().simulate("dot", "DOT", pattern, List.of(
            new EventStep(1_000, StudyEvent.of("A", "id", "1"))
        ));

        String dot = new DotExporter().toDot(trace.frames().getLast(), trace);
        assertTrue(dot.contains("digraph PatternStudy"));
        assertTrue(dot.contains("a1"));
        assertTrue(dot.contains("ACTIVE"));
        assertTrue(dot.contains("fillcolor"));
    }

    @Test
    public void exportsSplitReferenceViewWithSpawnEdges() {
        var pattern = Patterns.event("A").every().followedBy(Patterns.event("B").every());
        var trace = new PatternSimulator().simulate("reference", "every A -> every B", pattern, List.of(
            new EventStep(1_000, StudyEvent.of("A", "id", "A1")),
            new EventStep(2_000, StudyEvent.of("A", "id", "A2"))
        ));

        DotExporter exporter = new DotExporter();
        String dot = exporter.toDot(trace.frames().getLast(), trace);
        String canonicalDot = exporter.toCanonicalDot(trace.frames().getLast(), trace);
        String runtimeDot = exporter.toRuntimeDot(trace.frames().getLast(), trace);
        assertTrue(dot.contains("cluster_canonical"));
        assertTrue(dot.contains("cluster_runtime"));
        assertTrue(dot.contains("Runtime automata instances"));
        assertTrue(runtimeDot.contains("rankdir=TB"));
        assertTrue(runtimeDot.contains("a1_s_every_A -> a2_s_every_B"));
        assertTrue(runtimeDot.contains("constraint=false"));
        assertTrue(runtimeDot.contains("a1_p_preview_every [label=\"every B\""));
        assertTrue(runtimeDot.contains("A / spawn"));
        assertTrue(runtimeDot.contains("B / emit"));
        assertTrue(runtimeDot.contains("spawn: A{id=A2}"));
        assertTrue(runtimeDot.contains("a1_entry -> a2_entry [style=invis"));
        assertTrue(dot.contains("label=\"a1 [ACTIVE]\""));
        assertTrue(!dot.contains("bindings="));
        assertTrue(canonicalDot.contains("cluster_canonical"));
        assertTrue(!canonicalDot.contains("cluster_runtime"));
        assertTrue(!canonicalDot.contains("Canonical operator automaton"));
        assertTrue(canonicalDot.contains("fontsize=17"));
        assertTrue(runtimeDot.contains("cluster_runtime"));
        assertTrue(!runtimeDot.contains("cluster_canonical"));
    }

    @Test
    public void runtimeViewTruncatesAtSpawnSourceForTripleEveryChain() {
        var pattern = ScenarioCatalog.patternById("correlated-every-a-then-every-b-then-every-c");
        var trace = new PatternSimulator().simulate("triple", "triple", pattern, List.of(
            new EventStep(1_000, StudyEvent.of("A", "id", "order-100")),
            new EventStep(1_100, StudyEvent.of("A", "id", "order-200")),
            new EventStep(1_200, StudyEvent.of("B", "id", "order-100"))
        ));

        String runtimeDot = new DotExporter().toRuntimeDot(trace.frames().getLast(), trace);
        assertTrue(runtimeDot.contains("a1_s_every_A [label=\"every A\""));
        assertTrue(!runtimeDot.contains("a1_p_right_every"));
        assertTrue(runtimeDot.contains("a2_s_every_B [label=\"every B\""));
        assertTrue(!runtimeDot.contains("a2_p_right_every"));
    }
}
