package org.example.study;

import org.example.study.sim.PatternSimulator;
import org.example.study.sim.SimulationTrace;
import org.example.study.visual.DotExporter;
import org.example.study.web.StudyWebServer;
import org.example.study.yaml.YamlScenarioLoader;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class StudyRunner {
    private StudyRunner() {
    }

    public static List<SimulationTrace> generate(Path outputDir) throws Exception {
        return generate(outputDir, ScenarioCatalog.all());
    }

    public static List<SimulationTrace> generateFromYaml(Path yamlPath, Path outputDir) throws Exception {
        return generate(outputDir, new YamlScenarioLoader().load(yamlPath));
    }

    public static List<SimulationTrace> generate(Path outputDir, List<Scenario> scenarios) throws Exception {
        PatternSimulator simulator = new PatternSimulator();
        DotExporter exporter = new DotExporter();
        List<SimulationTrace> traces = scenarios.stream()
            .map(scenario -> simulator.simulate(scenario.id(), scenario.name(), scenario.pattern(), scenario.steps()))
            .toList();
        for (SimulationTrace trace : traces) {
            exporter.writeTrace(trace, outputDir);
        }
        return traces;
    }

    public static void printSummary(List<SimulationTrace> traces, Path outputDir) {
        System.out.println("Generated pattern-study DOT output under " + outputDir.toAbsolutePath());
        for (SimulationTrace trace : traces) {
            var finalFrame = trace.frames().getLast();
            int cumulativeMatches = trace.frames().stream().mapToInt(frame -> frame.matches().size()).sum();
            System.out.println("- " + trace.scenarioName()
                + " active=" + finalFrame.activeCount()
                + " completed=" + finalFrame.completedCount()
                + " expired=" + finalFrame.expiredCount()
                + " matches=" + cumulativeMatches);
        }
    }

    public static void serve(Path outputDir, int port) throws Exception {
        Path defaultYamlDir = Path.of("src/main/resources/scenarios");
        serve(outputDir, port, () -> {
            List<Scenario> builtIn = ScenarioCatalog.builtIn();
            List<Scenario> yaml = new YamlScenarioLoader().load(defaultYamlDir);
            List<Scenario> scenarios = new ArrayList<>(builtIn);
            scenarios.addAll(yaml);
            return new ScenarioSet(
                List.copyOf(scenarios),
                "Reloaded YAML scenarios from " + defaultYamlDir.toAbsolutePath()
                    + " (built-in=" + builtIn.size()
                    + ", yaml=" + yaml.size()
                    + ", total=" + scenarios.size() + ")"
            );
        });
    }

    public static void serveFromYaml(Path yamlPath, Path outputDir, int port) throws Exception {
        serve(outputDir, port, () -> {
            List<Scenario> scenarios = new YamlScenarioLoader().load(yamlPath);
            return new ScenarioSet(
                scenarios,
                "Reloaded YAML scenarios from " + yamlPath.toAbsolutePath() + " (total=" + scenarios.size() + ")"
            );
        });
    }

    private static void serve(Path outputDir, int port, ScenarioSetLoader scenarioLoader) throws Exception {
        DotExporter exporter = new DotExporter();
        StudyWebServer.ReloadAction reloadAction = () -> {
            ScenarioSet scenarioSet = scenarioLoader.load();
            List<SimulationTrace> traces = generate(outputDir, scenarioSet.scenarios());
            return new StudyWebServer.ReloadResult(toTraceMap(traces), scenarioSet.message());
        };
        StudyWebServer.ReloadResult initial = reloadAction.reload();
        StudyWebServer server = new StudyWebServer(initial.traces(), exporter, port, reloadAction);
        server.start();
    }

    private static Map<String, SimulationTrace> toTraceMap(List<SimulationTrace> traces) {
        Map<String, SimulationTrace> byId = new LinkedHashMap<>();
        for (SimulationTrace trace : traces) {
            byId.put(trace.scenarioId(), trace);
        }
        return byId;
    }

    @FunctionalInterface
    private interface ScenarioSetLoader {
        ScenarioSet load() throws Exception;
    }

    private record ScenarioSet(List<Scenario> scenarios, String message) {
    }
}
