package org.example.study;

import org.example.study.pattern.Pattern;
import org.example.study.pattern.Patterns;
import org.example.study.sim.EventStep;
import org.example.study.sim.PatternSimulator;
import org.example.study.sim.SimulationTrace;
import org.example.study.sim.TimeStep;
import org.junit.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PatternSimulatorTest {
    @Test
    public void everyAThenBSpawnsOneWatcherPerA() {
        Pattern pattern = Patterns.event("A").as("a").every().followedBy(Patterns.event("B").as("b").build());
        SimulationTrace trace = simulate(pattern,
            event(1_000, "A", "id", "1"),
            event(2_000, "A", "id", "2"),
            event(3_000, "B", "id", "x"));

        assertEquals(2, trace.frames().get(1).activeCount());
        assertEquals(3, trace.frames().get(2).activeCount());
        assertEquals(1, trace.frames().getLast().activeCount());
        assertEquals(2, trace.frames().getLast().matches().size());
    }

    @Test
    public void groupedEveryWaitsForWholeSequenceBeforeRestarting() {
        Pattern pattern = Patterns.every(Patterns.event("A").as("a").followedBy(Patterns.event("B").as("b").build()));
        SimulationTrace trace = simulate(pattern,
            event(1_000, "A", "id", "1"),
            event(2_000, "A", "id", "2"),
            event(3_000, "B", "id", "x"),
            event(4_000, "B", "id", "y"));

        assertEquals(1, trace.frames().get(1).activeCount());
        assertEquals(1, trace.frames().get(2).activeCount());
        assertEquals(1, trace.frames().get(3).matches().size());
        assertEquals(0, trace.frames().get(4).matches().size());
    }

    @Test
    public void withinExpiresActivePartialsButKeepsHistory() {
        Pattern pattern = Patterns.event("A").as("a").every()
            .followedBy(Patterns.event("B").as("b").build().within(Duration.ofSeconds(10)));
        SimulationTrace trace = simulate(pattern,
            event(1_000, "A", "id", "1"),
            event(2_000, "A", "id", "2"),
            new TimeStep(12_001));

        var finalFrame = trace.frames().getLast();
        assertEquals(1, finalFrame.activeCount());
        assertEquals(2, finalFrame.expiredCount());
        assertEquals(3, finalFrame.totalHistoricalCount());
    }

    @Test
    public void conjunctionCompletesAfterBothSidesMatch() {
        Pattern pattern = Patterns.event("A").as("a").every()
            .followedBy(Patterns.and(Patterns.event("B").as("b").build(), Patterns.event("C").as("c").build()));
        SimulationTrace trace = simulate(pattern,
            event(1_000, "A", "id", "1"),
            event(2_000, "B", "id", "b"),
            event(3_000, "C", "id", "c"));

        assertEquals(0, trace.frames().get(2).matches().size());
        assertEquals(1, trace.frames().get(3).matches().size());
    }

    @Test
    public void everyAThenEveryBGrowsActiveWatchersAndRecordsSpawnState() {
        Pattern pattern = Patterns.event("A").every().followedBy(Patterns.event("B").every());
        SimulationTrace trace = simulate(pattern,
            event(1_000, "A", "id", "A1"),
            event(2_000, "A", "id", "A2"),
            event(3_000, "B", "id", "B1"),
            event(4_000, "A", "id", "A3"),
            event(5_000, "B", "id", "B2"));

        assertEquals(2, trace.frames().get(1).activeCount());
        assertEquals(3, trace.frames().get(2).activeCount());
        assertEquals(3, trace.frames().get(3).activeCount());
        assertEquals(4, trace.frames().get(4).activeCount());
        assertEquals(3, trace.frames().get(5).matches().size());

        var spawned = trace.frames().get(2).automata().stream()
            .filter(snapshot -> "a3".equals(snapshot.id()))
            .findFirst()
            .orElseThrow();
        assertEquals("a1", spawned.parentId());
        assertEquals("s_every_A", spawned.spawnParentStateId());
        assertEquals("s_every_B", spawned.currentStateId());
        assertTrue(spawned.triggerLabel().contains("A2"));
    }

    @Test
    public void correlatedEveryAThenEveryBThenEveryCUsesBoundIdsAcrossStages() {
        Pattern pattern = ScenarioCatalog.patternById("correlated-every-a-then-every-b-then-every-c");
        SimulationTrace trace = simulate(pattern,
            event(1_000, "A", "id", "1"),
            event(1_100, "A", "id", "2"),
            event(1_200, "B", "id", "1"),
            event(1_300, "C", "id", "2"),
            event(1_400, "C", "id", "1"),
            event(1_500, "B", "id", "2"),
            event(1_600, "C", "id", "2"),
            event(1_700, "B", "id", "1"),
            event(1_800, "C", "id", "1"));

        assertEquals(0, trace.frames().get(4).matches().size());
        assertEquals(1, trace.frames().get(5).matches().size());
        assertEquals(1, trace.frames().get(7).matches().size());
        assertEquals(2, trace.frames().get(9).matches().size());
        assertTrue(trace.patternDebug().contains("c=C(id = b.id)"));
    }

    private SimulationTrace simulate(Pattern pattern, org.example.study.sim.InputStep... steps) {
        return new PatternSimulator().simulate("test", "test", pattern, List.of(steps));
    }

    private EventStep event(long time, String type, Object... keyValues) {
        return new EventStep(time, StudyEvent.of(type, keyValues));
    }
}
