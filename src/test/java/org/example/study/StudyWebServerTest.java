package org.example.study;

import org.example.study.sim.PatternSimulator;
import org.example.study.sim.SimulationTrace;
import org.example.study.visual.DotExporter;
import org.example.study.web.StudyWebServer;
import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class StudyWebServerTest {
    @Test
    public void indexContainsStepControlsAndVizRenderer() {
        Scenario scenario = ScenarioCatalog.all().getFirst();
        SimulationTrace trace = new PatternSimulator().simulate(scenario.id(), scenario.name(), scenario.pattern(), scenario.steps());
        Map<String, SimulationTrace> traces = new LinkedHashMap<>();
        traces.put(trace.scenarioId(), trace);

        String html = new StudyWebServer(traces, new DotExporter(), 0).indexHtml();
        assertTrue(html.contains("Viz.instance"));
        assertTrue(html.contains("Reload YAML Scenarios"));
        assertTrue(html.contains("/api/reload"));
        assertTrue(html.contains("reload-status"));
        assertTrue(html.contains("reloadScenarios"));
        assertTrue(html.contains("loadScenarios"));
        assertTrue(html.contains("Previous step"));
        assertTrue(html.contains("Next step"));
        assertTrue(html.contains("/api/frame"));
        assertTrue(html.contains("Input Stream"));
        assertTrue(html.contains("eventsLeft"));
        assertTrue(html.contains("renderStream"));
        assertTrue(html.contains("Active Automata"));
        assertTrue(html.contains("renderTimeline"));
        assertTrue(html.contains("frame.timeline"));
        assertTrue(html.contains("Runtime Automata"));
        assertTrue(html.contains("Canonical Automaton"));
        assertTrue(html.contains("Expiration Timeline"));
        assertTrue(html.contains("/api/automaton"));
        assertTrue(html.contains("renderExpirationTimeline"));
        assertTrue(html.contains("expiry-automaton-id"));
        assertTrue(html.contains("Automaton Details"));
        assertTrue(html.contains("renderAutomatonDetails"));
        assertTrue(html.contains("attachAutomatonSelection"));
        assertTrue(html.contains("runtime-graph"));
        assertTrue(html.contains("canonical-graph"));
        assertTrue(html.contains("timeline-panel"));
        assertTrue(html.contains("class=\"right-stack\""));
        assertTrue(html.contains("id=\"stream-panel\""));
        assertTrue(html.contains("class=\"stage\""));
        assertTrue(html.contains("grid-template-columns: minmax(0, 1fr) 460px"));
        assertTrue(html.contains("#canonical-graph svg { width: 100%; height: auto; min-height: 220px; }"));
        assertTrue(html.contains("frame.runtimeDot"));
        assertTrue(html.contains("frame.canonicalDot"));
        assertTrue(html.contains("frame.currentTimeMillis"));
        assertTrue(html.contains("join('\\n')"));
        assertFalse(html.contains("join('\n')"));
    }

    @Test
    public void framePayloadExposesTimeline() {
        Scenario scenario = ScenarioCatalog.builtIn().stream()
            .filter(item -> item.id().equals("every-a-then-every-b"))
            .findFirst()
            .orElseThrow();
        SimulationTrace trace = new PatternSimulator().simulate(scenario.id(), scenario.name(), scenario.pattern(), scenario.steps());
        Map<String, SimulationTrace> traces = new LinkedHashMap<>();
        traces.put(trace.scenarioId(), trace);

        Map<String, Object> payload = new StudyWebServer(traces, new DotExporter(), 0).framePayload(trace, 2);
        assertEquals(2, payload.get("index"));
        assertTrue(payload.containsKey("timeline"));
        assertTrue(payload.containsKey("automata"));
        assertTrue(payload.containsKey("currentTimeMillis"));
        assertTrue(payload.containsKey("runtimeDot"));
        assertTrue(payload.containsKey("canonicalDot"));
        assertTrue(String.valueOf(payload.get("runtimeDot")).contains("cluster_runtime"));
        assertTrue(String.valueOf(payload.get("canonicalDot")).contains("cluster_canonical"));
        assertTrue(String.valueOf(payload.get("dot")).contains("cluster_canonical"));
        @SuppressWarnings("unchecked")
        Map<String, Object> firstTimelineEntry = ((java.util.List<Map<String, Object>>) payload.get("timeline")).getFirst();
        assertTrue(firstTimelineEntry.containsKey("timeMillis"));
    }

    @Test
    public void automatonPayloadExposesDeadlineTimeline() {
        Scenario scenario = ScenarioCatalog.builtIn().stream()
            .filter(item -> item.id().equals("every-a-then-b-within"))
            .findFirst()
            .orElseThrow();
        SimulationTrace trace = new PatternSimulator().simulate(scenario.id(), scenario.name(), scenario.pattern(), scenario.steps());
        Map<String, SimulationTrace> traces = new LinkedHashMap<>();
        traces.put(trace.scenarioId(), trace);

        Map<String, Object> payload = new StudyWebServer(traces, new DotExporter(), 0).automatonPayload(trace, "a2");
        assertEquals(true, payload.get("found"));
        assertEquals(11_000L, payload.get("deadlineMillis"));
        assertEquals("EXPIRED", payload.get("terminalStatus"));
        assertEquals(12_001L, payload.get("terminalObservedTimeMillis"));
        @SuppressWarnings("unchecked")
        var samples = (java.util.List<Map<String, Object>>) payload.get("samples");
        assertTrue(!samples.isEmpty());
        assertTrue(samples.stream().anyMatch(sample -> "EXPIRED".equals(sample.get("status"))));
    }

    @Test
    public void reloadReplacesScenarioCatalogFromHook() {
        Scenario initialScenario = ScenarioCatalog.builtIn().stream()
            .filter(item -> item.id().equals("every-a-then-b"))
            .findFirst()
            .orElseThrow();
        Scenario reloadedScenario = ScenarioCatalog.builtIn().stream()
            .filter(item -> item.id().equals("every-a-then-every-b"))
            .findFirst()
            .orElseThrow();

        Map<String, SimulationTrace> initial = new LinkedHashMap<>();
        initial.put(
            initialScenario.id(),
            new PatternSimulator().simulate(initialScenario.id(), initialScenario.name(), initialScenario.pattern(), initialScenario.steps())
        );
        Map<String, SimulationTrace> reloaded = new LinkedHashMap<>();
        reloaded.put(
            reloadedScenario.id(),
            new PatternSimulator().simulate(reloadedScenario.id(), reloadedScenario.name(), reloadedScenario.pattern(), reloadedScenario.steps())
        );

        StudyWebServer server = new StudyWebServer(
            initial,
            new DotExporter(),
            0,
            () -> new StudyWebServer.ReloadResult(reloaded, "Reloaded from disk")
        );

        assertTrue(server.scenariosPayload().stream().anyMatch(item -> "every-a-then-b".equals(item.get("id"))));

        Map<String, Object> payload = server.reload();

        assertEquals(true, payload.get("success"));
        assertEquals("Reloaded from disk", payload.get("message"));
        assertTrue(server.scenariosPayload().stream().anyMatch(item -> "every-a-then-every-b".equals(item.get("id"))));
        assertTrue(server.scenariosPayload().stream().noneMatch(item -> "every-a-then-b".equals(item.get("id"))));
    }
}
