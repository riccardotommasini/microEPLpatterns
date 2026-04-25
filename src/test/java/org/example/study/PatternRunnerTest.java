package org.example.study;

import org.example.study.sim.EventStep;
import org.example.study.sim.PatternRunner;
import org.example.study.sim.PatternSimulator;
import org.example.study.sim.SimulationTrace;
import org.example.study.sim.TraceFrame;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PatternRunnerTest {
    @Test
    public void incrementalRunnerMatchesBatchSimulatorFrameByFrame() {
        // This pins the incremental API to the existing batch semantics so we do not
        // accidentally create two different interpretations of the same pattern language.
        Scenario scenario = ScenarioCatalog.findById("every-a-then-every-b-and-c");
        PatternRunner runner = new PatternRunner(scenario.id(), scenario.name(), scenario.pattern());
        SimulationTrace batchTrace = new PatternSimulator()
            .simulate(scenario.id(), scenario.name(), scenario.pattern(), scenario.steps());

        assertEquals(batchTrace.frames().getFirst(), runner.currentFrame());

        for (int i = 0; i < scenario.steps().size(); i++) {
            TraceFrame incrementalFrame = runner.accept(scenario.steps().get(i));
            TraceFrame batchFrame = batchTrace.frames().get(i + 1);
            assertEquals(batchFrame.activeCount(), incrementalFrame.activeCount());
            assertEquals(batchFrame.completedCount(), incrementalFrame.completedCount());
            assertEquals(batchFrame.expiredCount(), incrementalFrame.expiredCount());
            assertEquals(batchFrame.matches(), incrementalFrame.matches());
            assertEquals(batchFrame.automata(), incrementalFrame.automata());
        }

        assertEquals(batchTrace, runner.currentTrace());
    }

    @Test
    public void currentTraceCanBePrintedAtAnyPoint() throws Exception {
        // The text form is meant for notebook/CLI exploration, so this test keeps it
        // useful before and after a match without forcing callers into the WebUI.
        PatternRunner runner = new PatternRunner(
            "printable",
            "printable",
            ScenarioCatalog.patternById("every-a-then-every-b-and-c")
        );

        runner.send(1_000, StudyEvent.of("A", "id", "1"));
        String midTrace = runner.formatCurrentTrace();
        assertTrue(midTrace.contains("Step 1: event A{id=1}"));
        assertTrue(midTrace.contains("active automata"));
        assertTrue(midTrace.contains("matches: (none)"));

        runner.accept(new EventStep(2_000, StudyEvent.of("B", "id", "b1")));
        runner.send(3_000, StudyEvent.of("C", "id", "c1"));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        runner.printCurrentTrace(new PrintStream(out, true, StandardCharsets.UTF_8));
        String printed = out.toString(StandardCharsets.UTF_8);

        assertTrue(printed.contains("Step 3: event C{id=c1}"));
        assertTrue(printed.contains("{a=A{id=1}, b=B{id=b1}, c=C{id=c1}}"));
    }
}
