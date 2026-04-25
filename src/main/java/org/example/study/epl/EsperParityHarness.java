package org.example.study.epl;

import com.espertech.esper.common.client.EPCompiled;
import com.espertech.esper.common.client.EventBean;
import com.espertech.esper.common.client.configuration.Configuration;
import com.espertech.esper.compiler.client.CompilerArguments;
import com.espertech.esper.compiler.client.EPCompilerProvider;
import com.espertech.esper.runtime.client.EPDeployment;
import com.espertech.esper.runtime.client.EPRuntime;
import com.espertech.esper.runtime.client.EPRuntimeProvider;
import org.example.study.Scenario;
import org.example.study.StudyEvent;
import org.example.study.pattern.Pattern;
import org.example.study.sim.EventStep;
import org.example.study.sim.InputStep;
import org.example.study.sim.PatternSimulator;
import org.example.study.sim.PatternMatch;
import org.example.study.sim.SimulationTrace;
import org.example.study.sim.TraceFrame;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

public final class EsperParityHarness {
    private final PatternEplPrinter printer = new PatternEplPrinter();

    public EsperParityResult compare(Scenario scenario) throws Exception {
        SimulationTrace simulatorTrace = new PatternSimulator()
            .simulate(scenario.id(), scenario.name(), scenario.pattern(), scenario.steps());
        PatternMetadata metadata = PatternMetadata.from(scenario.pattern());
        String statementEpl = printer.toStatementEpl(scenario.pattern());
        List<FrameComparison> frameComparisons = new ArrayList<>();

        Configuration configuration = new Configuration();
        configuration.getRuntime().getThreading().setInternalTimerEnabled(false);
        registerEventTypes(configuration, scenario.pattern(), scenario.steps());

        String runtimeUri = "parity-" + scenario.id() + "-" + UUID.randomUUID();
        EPRuntime runtime = EPRuntimeProvider.getRuntime(runtimeUri, configuration);
        runtime.initialize();
        runtime.getEventService().clockExternal();
        runtime.getEventService().advanceTime(0L);

        EPDeployment deployment = null;
        try {
            CompilerArguments arguments = new CompilerArguments(configuration);
            arguments.getPath().add(runtime.getRuntimePath());
            EPCompiled compiled = EPCompilerProvider.getCompiler().compile(statementEpl, arguments);
            deployment = runtime.getDeploymentService().deploy(compiled);

            List<String> stepMatches = new ArrayList<>();
            deployment.getStatements()[0].addListener((newData, oldData, statement, runtimeRef) -> {
                if (newData == null) {
                    return;
                }
                for (EventBean row : newData) {
                    stepMatches.add(normalizeEsperMatch(row, metadata.tagsToTypes()));
                }
            });

            for (int i = 0; i < scenario.steps().size(); i++) {
                InputStep step = scenario.steps().get(i);
                stepMatches.clear();
                runtime.getEventService().advanceTime(step.timeMillis());
                if (step instanceof EventStep eventStep) {
                    runtime.getEventService().sendEventMap(new LinkedHashMap<>(eventStep.event().fields()), eventStep.event().type());
                }

                TraceFrame simulatorFrame = simulatorTrace.frames().get(i + 1);
                List<String> simulatorMatches = normalizeSimulatorMatches(simulatorFrame.matches());
                List<String> esperMatches = sortedCopy(stepMatches);
                frameComparisons.add(new FrameComparison(
                    simulatorFrame.index(),
                    step.label(),
                    simulatorMatches,
                    esperMatches
                ));
            }
        } finally {
            if (deployment != null) {
                runtime.getDeploymentService().undeploy(deployment.getDeploymentId());
            }
            runtime.destroy();
        }

        return new EsperParityResult(scenario, statementEpl, simulatorTrace, List.copyOf(frameComparisons));
    }

    private void registerEventTypes(Configuration configuration, Pattern pattern, List<InputStep> steps) {
        PatternMetadata metadata = PatternMetadata.from(pattern);
        Map<String, Map<String, Object>> schemas = new LinkedHashMap<>();
        for (String eventType : metadata.eventTypes()) {
            schemas.put(eventType, new LinkedHashMap<>());
        }
        for (InputStep step : steps) {
            if (!(step instanceof EventStep eventStep)) {
                continue;
            }
            Map<String, Object> schema = schemas.computeIfAbsent(eventStep.event().type(), ignored -> new LinkedHashMap<>());
            eventStep.event().fields().forEach((name, value) -> schema.merge(name, typeOf(value), this::mergeTypes));
        }
        schemas.forEach((eventType, schema) -> configuration.getCommon().addEventType(eventType, schema));
    }

    private Object typeOf(Object value) {
        return value == null ? Object.class : value.getClass();
    }

    private Object mergeTypes(Object left, Object right) {
        return left.equals(right) ? left : Object.class;
    }

    private List<String> normalizeSimulatorMatches(List<PatternMatch> matches) {
        return matches.stream()
            .map(match -> normalizeBindings(match.bindings()))
            .sorted()
            .toList();
    }

    private String normalizeEsperMatch(EventBean row, Map<String, String> tagTypes) {
        String[] properties = row.getEventType().getPropertyNames();
        if (properties.length == 0) {
            return "{}";
        }
        Arrays.sort(properties);
        Map<String, StudyEvent> bindings = new TreeMap<>();
        for (String property : properties) {
            StudyEvent event = asStudyEvent(property, row.get(property), tagTypes);
            if (event != null) {
                bindings.put(property, event);
            }
        }
        return normalizeBindings(bindings);
    }

    private StudyEvent asStudyEvent(String tag, Object value, Map<String, String> tagTypes) {
        if (value == null) {
            return null;
        }
        if (value instanceof EventBean eventBean) {
            Map<String, Object> fields = new LinkedHashMap<>();
            for (String property : eventBean.getEventType().getPropertyNames()) {
                fields.put(property, eventBean.get(property));
            }
            return new StudyEvent(eventBean.getEventType().getName(), fields);
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> fields = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                fields.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return new StudyEvent(tagTypes.getOrDefault(tag, tag), fields);
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("value", value);
        return new StudyEvent(tagTypes.getOrDefault(tag, tag), fields);
    }

    private String normalizeBindings(Map<String, StudyEvent> bindings) {
        if (bindings.isEmpty()) {
            return "{}";
        }
        return bindings.entrySet().stream()
            .sorted(Map.Entry.comparingByKey())
            .map(entry -> entry.getKey() + "=" + entry.getValue())
            .reduce((left, right) -> left + "," + right)
            .map(joined -> "{" + joined + "}")
            .orElse("{}");
    }

    private List<String> sortedCopy(List<String> values) {
        List<String> copy = new ArrayList<>(values);
        copy.sort(String::compareTo);
        return List.copyOf(copy);
    }

    public record FrameComparison(
        int frameIndex,
        String stepLabel,
        List<String> simulatorMatches,
        List<String> esperMatches
    ) {
        public boolean matches() {
            return simulatorMatches.equals(esperMatches);
        }
    }

    public record EsperParityResult(
        Scenario scenario,
        String statementEpl,
        SimulationTrace simulatorTrace,
        List<FrameComparison> frames
    ) {
        public boolean matches() {
            return frames.stream().allMatch(FrameComparison::matches);
        }
    }
}
