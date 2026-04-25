package org.example.study.visual;

import org.example.study.pattern.AndPattern;
import org.example.study.pattern.AndProgressPattern;
import org.example.study.pattern.EventPattern;
import org.example.study.pattern.EveryPattern;
import org.example.study.pattern.EveryProgressPattern;
import org.example.study.pattern.FollowedByPattern;
import org.example.study.pattern.OrPattern;
import org.example.study.pattern.Pattern;
import org.example.study.pattern.WithinPattern;
import org.example.study.sim.AutomatonSnapshot;
import org.example.study.sim.AutomatonStatus;
import org.example.study.sim.SimulationTrace;
import org.example.study.sim.TraceFrame;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class DotExporter {
    private static final String MATCH = "s_match";

    public void writeTrace(SimulationTrace trace, Path outputDir) throws IOException {
        Path scenarioDir = outputDir.resolve(trace.scenarioId());
        Files.createDirectories(scenarioDir);
        Files.writeString(scenarioDir.resolve("final.dot"), toDot(trace.frames().getLast(), trace));
        for (TraceFrame frame : trace.frames()) {
            Files.writeString(scenarioDir.resolve("frame-%03d.dot".formatted(frame.index())), toDot(frame, trace));
        }
    }

    public String toDot(TraceFrame frame, SimulationTrace trace) {
        boolean referencePattern = isEveryAThenEveryB(trace);
        List<VisualAutomaton> automata = visualAutomata(frame);
        StringBuilder dot = new StringBuilder();
        dot.append("digraph PatternStudy {\n");
        dot.append("  rankdir=TB;\n");
        dot.append("  compound=true;\n");
        dot.append("  graph [fontname=\"Menlo\", nodesep=\"0.6\", ranksep=\"0.9\", label=\"")
            .append(escape(trace.scenarioName())).append("\\n")
            .append(escape(trace.patternDebug())).append("\\nstep ")
            .append(frame.index()).append(": ").append(escape(frame.step().label())).append("\", labelloc=t];\n");
        dot.append("  node [shape=box, style=\"rounded,filled\", fontname=\"Menlo\"];\n");
        dot.append("  edge [fontname=\"Menlo\"];\n");
        renderCanonical(dot, trace, referencePattern, true);
        renderMeta(dot, frame);
        renderRuntime(dot, automata);
        renderRuntimeOrdering(dot, automata, true);
        renderSpawnEdges(dot, frame, automataById(automata));
        dot.append("}\n");
        return dot.toString();
    }

    public String toCanonicalDot(TraceFrame frame, SimulationTrace trace) {
        boolean referencePattern = isEveryAThenEveryB(trace);
        StringBuilder dot = new StringBuilder();
        dot.append("digraph PatternStudyCanonical {\n");
        dot.append("  rankdir=LR;\n");
        dot.append("  graph [fontname=\"Menlo\", pad=\"0.45\", nodesep=\"0.9\", ranksep=\"1.0\", margin=\"0.12\"];\n");
        dot.append("  node [shape=box, style=\"rounded,filled\", fontname=\"Menlo\", fontsize=17, penwidth=1.8];\n");
        dot.append("  edge [fontname=\"Menlo\", fontsize=14, penwidth=1.6, arrowsize=1.0];\n");
        renderCanonical(dot, trace, referencePattern, false);
        dot.append("}\n");
        return dot.toString();
    }

    public String toRuntimeDot(TraceFrame frame, SimulationTrace trace) {
        List<VisualAutomaton> automata = visualAutomata(frame);
        StringBuilder dot = new StringBuilder();
        dot.append("digraph PatternStudyRuntime {\n");
        dot.append("  rankdir=TB;\n");
        dot.append("  compound=true;\n");
        dot.append("  graph [fontname=\"Menlo\", nodesep=\"0.65\", ranksep=\"0.95\", label=\"Runtime automata\\nstep ")
            .append(frame.index()).append(": ").append(escape(frame.step().label())).append("\", labelloc=t];\n");
        dot.append("  node [shape=box, style=\"rounded,filled\", fontname=\"Menlo\"];\n");
        dot.append("  edge [fontname=\"Menlo\"];\n");
        renderRuntime(dot, automata);
        renderMeta(dot, frame);
        renderRuntimeOrdering(dot, automata, true);
        renderSpawnEdges(dot, frame, automataById(automata));
        dot.append("}\n");
        return dot.toString();
    }

    private void renderMeta(StringBuilder dot, TraceFrame frame) {
        dot.append("  meta [shape=note, fillcolor=\"#fff8dc\", label=\"active=")
            .append(frame.activeCount())
            .append("\\ncompleted=").append(frame.completedCount())
            .append("\\nexpired=").append(frame.expiredCount())
            .append("\\ntotal=").append(frame.totalHistoricalCount())
            .append("\\nmatches=").append(frame.matches().size())
            .append("\"];\n");
    }

    private void renderCanonical(StringBuilder dot, SimulationTrace trace, boolean referencePattern, boolean showTitle) {
        dot.append("  subgraph cluster_canonical {\n");
        dot.append("    color=\"#243447\";\n");
        dot.append("    style=\"rounded\";\n");
        dot.append("    penwidth=1.8;\n");
        dot.append("    margin=18;\n");
        if (showTitle) {
            dot.append("    label=\"Canonical operator automaton\";\n");
        }
        if (referencePattern) {
            dot.append("    c_init [shape=point, width=0.22, label=\"\"];\n");
            dot.append("    c_start [label=\"0\", shape=circle, width=1.0, height=1.0, fillcolor=\"#f7f7f7\"];\n");
            dot.append("    c_every_A [label=\"1\\nevery A\", shape=circle, width=1.2, height=1.2, fillcolor=\"#dbeafe\"];\n");
            dot.append("    c_every_B [label=\"2\\nevery B\", shape=circle, width=1.2, height=1.2, fillcolor=\"#dcfce7\"];\n");
            dot.append("    c_match [label=\"3\\nmatch\", shape=doublecircle, width=1.2, height=1.2, fillcolor=\"#e7f7df\"];\n");
            dot.append("    c_init -> c_start [label=\"\"];\n");
            dot.append("    c_start -> c_every_A [label=\"activate\"];\n");
            dot.append("    c_every_A -> c_every_A [label=\"A: restart every A\"];\n");
            dot.append("    c_every_A -> c_every_B [label=\"A: spawn B watcher\"];\n");
            dot.append("    c_every_B -> c_match [label=\"B: emit match\"];\n");
            dot.append("    c_every_B -> c_every_B [label=\"B: restart every B\"];\n");
        } else {
            dot.append("    c_pattern [label=\"").append(escape(trace.patternDebug()))
                .append("\", fillcolor=\"#f7f7f7\", margin=\"0.28,0.18\"];\n");
        }
        dot.append("  }\n");
    }

    private void renderRuntime(StringBuilder dot, List<VisualAutomaton> automata) {
        dot.append("  subgraph cluster_runtime {\n");
        dot.append("    label=\"Runtime automata instances\";\n");
        dot.append("    color=\"#8b8b8b\";\n");
        dot.append("    style=\"rounded\";\n");
        for (VisualAutomaton automaton : automata) {
            renderAutomaton(dot, automaton);
        }
        dot.append("  }\n");
    }

    private void renderRuntimeOrdering(StringBuilder dot, List<VisualAutomaton> automata, boolean includeMeta) {
        for (int i = 0; i < automata.size() - 1; i++) {
            dot.append("  ").append(entryNodeId(automata.get(i).id()))
                .append(" -> ")
                .append(entryNodeId(automata.get(i + 1).id()))
                .append(" [style=invis, weight=120, minlen=2];\n");
        }
        if (includeMeta && !automata.isEmpty()) {
            dot.append("  ").append(entryNodeId(automata.getLast().id()))
                .append(" -> meta [style=invis, weight=40, minlen=2];\n");
        }
    }

    private List<VisualAutomaton> visualAutomata(TraceFrame frame) {
        return frame.automata().stream()
            .sorted((left, right) -> Integer.compare(numericId(left.id()), numericId(right.id())))
            .map(this::runtimeAutomaton)
            .toList();
    }

    private VisualAutomaton runtimeAutomaton(AutomatonSnapshot snapshot) {
        PatternSkeleton skeleton = skeleton(snapshot.pattern(), "p", semanticEntryStateId(snapshot.pattern()), BuildMode.DEFAULT);
        LinkedHashMap<String, VisualState> states = new LinkedHashMap<>();
        for (VisualState state : skeleton.states()) {
            boolean current = snapshot.status() != AutomatonStatus.COMPLETED && state.id().equals(skeleton.entryStateId());
            states.put(state.id(), new VisualState(state.id(), state.label(), current, state.accepting(), state.preview()));
        }
        List<VisualTransition> transitions = new ArrayList<>(skeleton.transitions());
        if (!skeleton.exits().isEmpty()) {
            states.put(MATCH, new VisualState(MATCH, "F", snapshot.status() == AutomatonStatus.COMPLETED, true, false));
            for (PendingTransition exit : skeleton.exits()) {
                transitions.add(new VisualTransition(exit.fromStateId(), MATCH, exit.label(), exit.dashed()));
            }
        } else if (snapshot.status() == AutomatonStatus.COMPLETED) {
            states.put(MATCH, new VisualState(MATCH, "F", true, true, false));
        }
        return new VisualAutomaton(snapshot.id(), clusterLabel(snapshot), snapshot.status(), skeleton.entryStateId(), List.copyOf(states.values()), transitions);
    }

    private PatternSkeleton skeleton(Pattern pattern, String prefix, String entryOverride, BuildMode mode) {
        Pattern activePattern = unwrap(pattern);
        if (activePattern instanceof EventPattern eventPattern) {
            return eventSkeleton(eventPattern, prefix, entryOverride, mode == BuildMode.PREVIEW);
        }
        if (activePattern instanceof EveryPattern every) {
            return mode == BuildMode.SPAWN_SOURCE
                ? spawningEverySkeleton(every, prefix, entryOverride)
                : everySkeleton(every, prefix, entryOverride, mode == BuildMode.PREVIEW);
        }
        if (activePattern instanceof EveryProgressPattern progress) {
            return mode == BuildMode.SPAWN_SOURCE
                ? spawningProgressSkeleton(progress, prefix, entryOverride)
                : everyProgressSkeleton(progress, prefix, entryOverride, mode == BuildMode.PREVIEW);
        }
        if (activePattern instanceof FollowedByPattern followedBy) {
            BuildMode leftMode = isSpawnSource(followedBy.left()) && mode != BuildMode.PREVIEW
                ? BuildMode.SPAWN_SOURCE
                : mode;
            PatternSkeleton left = skeleton(followedBy.left(), prefix + "_left", entryOverride, leftMode);
            if (left.exits().isEmpty()) {
                if (mode != BuildMode.PREVIEW && isSpawnSource(followedBy.left())) {
                    PatternSkeleton preview = skeleton(followedBy.right(), prefix + "_preview", null, BuildMode.PREVIEW);
                    return appendPreview(left, preview, spawnPreviewLabel(followedBy.left()));
                }
                return left;
            }
            PatternSkeleton right = skeleton(followedBy.right(), prefix + "_right", null, mode);
            return compose(left, right);
        }
        if (activePattern instanceof OrPattern orPattern) {
            return orSkeleton(orPattern, prefix, entryOverride, mode == BuildMode.PREVIEW);
        }
        if (activePattern instanceof AndPattern || activePattern instanceof AndProgressPattern) {
            String stateId = entryOverride == null ? prefix + "_and" : entryOverride;
            return new PatternSkeleton(
                List.of(state(stateId, stateLabel(activePattern), false, mode == BuildMode.PREVIEW)),
                List.of(),
                stateId,
                List.of()
            );
        }
        String stateId = entryOverride == null ? prefix + "_current" : entryOverride;
        return new PatternSkeleton(
            List.of(state(stateId, stateLabel(activePattern), false, mode == BuildMode.PREVIEW)),
            List.of(),
            stateId,
            List.of()
        );
    }

    private PatternSkeleton eventSkeleton(EventPattern eventPattern, String prefix, String entryOverride, boolean preview) {
        String stateId = entryOverride == null ? prefix + "_event" : entryOverride;
        return new PatternSkeleton(
            List.of(state(stateId, "wait " + eventPattern.type(), false, preview)),
            List.of(),
            stateId,
            List.of(new PendingTransition(stateId, eventPattern.type(), preview))
        );
    }

    private PatternSkeleton everySkeleton(EveryPattern every, String prefix, String entryOverride, boolean preview) {
        Pattern child = unwrap(every.child());
        if (child instanceof EventPattern eventPattern) {
            String stateId = entryOverride == null ? prefix + "_every" : entryOverride;
            return new PatternSkeleton(
                List.of(state(stateId, "every " + eventPattern.type(), false, preview)),
                List.of(new VisualTransition(stateId, stateId, eventPattern.type() + " / emit", preview)),
                stateId,
                List.of()
            );
        }
        PatternSkeleton childSkeleton = skeleton(child, prefix + "_every_child", entryOverride, preview ? BuildMode.PREVIEW : BuildMode.DEFAULT);
        List<VisualTransition> transitions = new ArrayList<>(childSkeleton.transitions());
        for (PendingTransition exit : childSkeleton.exits()) {
            transitions.add(new VisualTransition(exit.fromStateId(), childSkeleton.entryStateId(), exit.label() + " / emit + restart", preview));
        }
        return new PatternSkeleton(childSkeleton.states(), transitions, childSkeleton.entryStateId(), List.of());
    }

    private PatternSkeleton spawningEverySkeleton(EveryPattern every, String prefix, String entryOverride) {
        Pattern child = unwrap(every.child());
        if (child instanceof EventPattern eventPattern) {
            String stateId = entryOverride == null ? prefix + "_spawn_every" : entryOverride;
            return new PatternSkeleton(
                List.of(state(stateId, "every " + eventPattern.type(), false, false)),
                List.of(new VisualTransition(stateId, stateId, eventPattern.type() + " / spawn", false)),
                stateId,
                List.of()
            );
        }
        PatternSkeleton childSkeleton = skeleton(child, prefix + "_spawn_child", entryOverride, BuildMode.DEFAULT);
        List<VisualTransition> transitions = new ArrayList<>(childSkeleton.transitions());
        for (PendingTransition exit : childSkeleton.exits()) {
            transitions.add(new VisualTransition(exit.fromStateId(), childSkeleton.entryStateId(), exit.label() + " / spawn + restart", false));
        }
        return new PatternSkeleton(childSkeleton.states(), transitions, childSkeleton.entryStateId(), List.of());
    }

    private PatternSkeleton everyProgressSkeleton(EveryProgressPattern progress, String prefix, String entryOverride, boolean preview) {
        PatternSkeleton remaining = skeleton(progress.remaining(), prefix + "_remaining", entryOverride, preview ? BuildMode.PREVIEW : BuildMode.DEFAULT);
        PatternSkeleton restart = skeleton(progress.restart(), prefix + "_restart", null, preview ? BuildMode.PREVIEW : BuildMode.DEFAULT);
        return loopingRestartSkeleton(remaining, restart, " / emit + restart", preview);
    }

    private PatternSkeleton spawningProgressSkeleton(EveryProgressPattern progress, String prefix, String entryOverride) {
        PatternSkeleton remaining = skeleton(progress.remaining(), prefix + "_remaining", entryOverride, BuildMode.DEFAULT);
        PatternSkeleton restart = skeleton(progress.restart(), prefix + "_restart", null, BuildMode.DEFAULT);
        return loopingRestartSkeleton(remaining, restart, " / spawn + restart", false);
    }

    private PatternSkeleton loopingRestartSkeleton(PatternSkeleton remaining, PatternSkeleton restart, String suffix, boolean preview) {
        LinkedHashMap<String, VisualState> states = new LinkedHashMap<>();
        remaining.states().forEach(state -> states.put(state.id(), state));
        restart.states().forEach(state -> states.put(state.id(), state));
        List<VisualTransition> transitions = new ArrayList<>(remaining.transitions());
        transitions.addAll(restart.transitions());
        for (PendingTransition exit : remaining.exits()) {
            transitions.add(new VisualTransition(exit.fromStateId(), restart.entryStateId(), exit.label() + suffix, preview));
        }
        return new PatternSkeleton(List.copyOf(states.values()), transitions, remaining.entryStateId(), List.of());
    }

    private PatternSkeleton orSkeleton(OrPattern orPattern, String prefix, String entryOverride, boolean preview) {
        String stateId = entryOverride == null ? prefix + "_or" : entryOverride;
        PatternSkeleton left = skeleton(orPattern.left(), prefix + "_left", null, preview ? BuildMode.PREVIEW : BuildMode.DEFAULT);
        PatternSkeleton right = skeleton(orPattern.right(), prefix + "_right", null, preview ? BuildMode.PREVIEW : BuildMode.DEFAULT);
        LinkedHashMap<String, VisualState> states = new LinkedHashMap<>();
        states.put(stateId, state(stateId, "choice", false, preview));
        left.states().forEach(state -> states.put(state.id(), state));
        right.states().forEach(state -> states.put(state.id(), state));
        List<VisualTransition> transitions = new ArrayList<>();
        transitions.add(new VisualTransition(stateId, left.entryStateId(), "epsilon", true));
        transitions.add(new VisualTransition(stateId, right.entryStateId(), "epsilon", true));
        transitions.addAll(left.transitions());
        transitions.addAll(right.transitions());
        List<PendingTransition> exits = new ArrayList<>(left.exits());
        exits.addAll(right.exits());
        return new PatternSkeleton(List.copyOf(states.values()), transitions, stateId, exits);
    }

    private PatternSkeleton appendPreview(PatternSkeleton base, PatternSkeleton preview, String label) {
        LinkedHashMap<String, VisualState> states = new LinkedHashMap<>();
        base.states().forEach(state -> states.put(state.id(), state));
        preview.states().forEach(state -> states.put(state.id(), state));
        List<VisualTransition> transitions = new ArrayList<>(base.transitions());
        transitions.addAll(preview.transitions());
        transitions.add(new VisualTransition(base.entryStateId(), preview.entryStateId(), label, true));
        return new PatternSkeleton(List.copyOf(states.values()), transitions, base.entryStateId(), List.of());
    }

    private PatternSkeleton compose(PatternSkeleton left, PatternSkeleton right) {
        LinkedHashMap<String, VisualState> states = new LinkedHashMap<>();
        left.states().forEach(state -> states.put(state.id(), state));
        right.states().forEach(state -> states.put(state.id(), state));
        List<VisualTransition> transitions = new ArrayList<>(left.transitions());
        transitions.addAll(right.transitions());
        for (PendingTransition exit : left.exits()) {
            transitions.add(new VisualTransition(exit.fromStateId(), right.entryStateId(), exit.label(), exit.dashed()));
        }
        return new PatternSkeleton(List.copyOf(states.values()), transitions, left.entryStateId(), right.exits());
    }

    private void renderAutomaton(StringBuilder dot, VisualAutomaton automaton) {
        dot.append("    subgraph cluster_").append(automaton.id()).append(" {\n");
        dot.append("      label=\"").append(escape(automaton.label())).append("\";\n");
        dot.append("      color=\"").append(statusColor(automaton.status())).append("\";\n");
        dot.append("      style=\"").append(automaton.status() == AutomatonStatus.EXPIRED ? "rounded,dashed" : "rounded").append("\";\n");
        dot.append("      penwidth=1.8;\n");
        dot.append("      margin=16;\n");
        dot.append("      ").append(entryNodeId(automaton.id())).append(" [shape=point, width=0.16, label=\"\"];\n");
        Map<String, VisualState> stateById = new LinkedHashMap<>();
        for (VisualState state : automaton.states()) {
            stateById.put(state.id(), state);
            dot.append("      ").append(nodeId(automaton.id(), state.id())).append(" [label=\"")
                .append(escape(state.label())).append("\", ")
                .append(stateStyle(automaton.status(), state.current(), state.accepting(), state.preview()))
                .append("];\n");
        }
        dot.append("      { rank=same; ").append(entryNodeId(automaton.id())).append(";");
        for (VisualState state : automaton.states()) {
            dot.append(" ").append(nodeId(automaton.id(), state.id())).append(";");
        }
        dot.append(" }\n");
        dot.append("      ").append(entryNodeId(automaton.id())).append(" -> ")
            .append(nodeId(automaton.id(), automaton.entryStateId()))
            .append(" [label=\"\"];\n");
        for (VisualTransition transition : automaton.transitions()) {
            boolean previewEdge = stateById.getOrDefault(transition.fromStateId(), state("", "", false, false, false)).preview()
                || stateById.getOrDefault(transition.toStateId(), state("", "", false, false, false)).preview();
            dot.append("      ").append(nodeId(automaton.id(), transition.fromStateId()))
                .append(" -> ")
                .append(nodeId(automaton.id(), transition.toStateId()))
                .append(" [label=\"").append(escape(transition.label())).append("\"");
            if (transition.dashed() || previewEdge) {
                dot.append(", style=dashed");
            }
            if (previewEdge) {
                dot.append(", color=\"#9ca3af\", fontcolor=\"#6b7280\"");
            }
            dot.append("];\n");
        }
        dot.append("    }\n");
    }

    private void renderSpawnEdges(StringBuilder dot, TraceFrame frame, Map<String, VisualAutomaton> automataById) {
        for (VisualSpawn spawn : visualSpawns(frame)) {
            VisualAutomaton child = automataById.get(spawn.childAutomatonId());
            if (child == null) {
                continue;
            }
            dot.append("  ").append(nodeId(spawn.parentAutomatonId(), spawn.parentStateId()))
                .append(" -> ")
                .append(nodeId(child.id(), child.entryStateId()))
                .append(" [label=\"").append(escape(spawn.label()))
                .append("\", style=dashed, color=\"#d97706\", constraint=false, minlen=2, ltail=cluster_")
                .append(spawn.parentAutomatonId())
                .append(", lhead=cluster_").append(child.id())
                .append("];\n");
        }
    }

    private List<VisualSpawn> visualSpawns(TraceFrame frame) {
        return frame.automata().stream()
            .filter(child -> child.parentId() != null && child.spawnParentStateId() != null)
            .map(child -> new VisualSpawn(
                child.parentId(),
                child.spawnParentStateId(),
                child.id(),
                child.triggerLabel() == null ? "spawn" : "spawn: " + child.triggerLabel()
            ))
            .toList();
    }

    private Map<String, VisualAutomaton> automataById(List<VisualAutomaton> automata) {
        LinkedHashMap<String, VisualAutomaton> byId = new LinkedHashMap<>();
        for (VisualAutomaton automaton : automata) {
            byId.put(automaton.id(), automaton);
        }
        return byId;
    }

    private String clusterLabel(AutomatonSnapshot snapshot) {
        return snapshot.id() + " [" + snapshot.status() + "]";
    }

    private String stateStyle(AutomatonStatus status, boolean current) {
        return stateStyle(status, current, false, false);
    }

    private String stateStyle(AutomatonStatus status, boolean current, boolean accepting, boolean preview) {
        if (preview) {
            String shape = accepting ? "doublecircle" : "circle";
            return "shape=\"" + shape + "\", fillcolor=\"#eceff3\", color=\"#98a1ad\", fontcolor=\"#5b6470\", penwidth=\"1.4\"";
        }
        String fill = current ? "#fff2a8" : "#f7f7f7";
        if (status == AutomatonStatus.COMPLETED && current) {
            fill = "#dcfce7";
        }
        if (status == AutomatonStatus.EXPIRED) {
            fill = current ? "#e5e7eb" : "#f3f4f6";
        }
        String shape = accepting ? "doublecircle" : "circle";
        String penwidth = current ? "3" : "1.6";
        return "shape=\"" + shape + "\", fillcolor=\"" + fill + "\", color=\"" + statusColor(status) + "\", penwidth=\"" + penwidth + "\"";
    }

    private String statusColor(AutomatonStatus status) {
        return switch (status) {
            case ACTIVE -> "#2f5597";
            case COMPLETED -> "#2e7d32";
            case EXPIRED -> "#777777";
        };
    }

    private String semanticEntryStateId(Pattern pattern) {
        Pattern activePattern = unwrap(pattern);
        if (activePattern instanceof FollowedByPattern followedBy) {
            return semanticEntryStateId(followedBy.left());
        }
        if (activePattern instanceof EveryProgressPattern progress) {
            return semanticEntryStateId(progress.remaining());
        }
        if (activePattern instanceof EveryPattern every) {
            return "s_every_" + eventName(every.child());
        }
        if (activePattern instanceof EventPattern eventPattern) {
            return "s_" + sanitize(eventPattern.type());
        }
        if (activePattern instanceof AndPattern || activePattern instanceof AndProgressPattern) {
            return "s_and";
        }
        if (activePattern instanceof OrPattern) {
            return "s_or";
        }
        return "s_current";
    }

    private String stateLabel(Pattern pattern) {
        Pattern activePattern = unwrap(pattern);
        if (activePattern instanceof FollowedByPattern followedBy) {
            return stateLabel(followedBy.left());
        }
        if (activePattern instanceof EveryProgressPattern progress) {
            return stateLabel(progress.remaining());
        }
        if (activePattern instanceof EveryPattern every) {
            return "every " + eventName(every.child());
        }
        if (activePattern instanceof EventPattern eventPattern) {
            return "wait " + eventPattern.type();
        }
        if (activePattern instanceof AndPattern || activePattern instanceof AndProgressPattern) {
            return "and";
        }
        if (activePattern instanceof OrPattern) {
            return "or";
        }
        return activePattern.debug();
    }

    private boolean isSpawnSource(Pattern pattern) {
        Pattern activePattern = unwrap(pattern);
        return activePattern instanceof EveryPattern || activePattern instanceof EveryProgressPattern;
    }

    private String spawnPreviewLabel(Pattern pattern) {
        return eventName(pattern) + " / spawn";
    }

    private Pattern unwrap(Pattern pattern) {
        if (pattern instanceof WithinPattern within) {
            return unwrap(within.child());
        }
        return pattern;
    }

    private String eventName(Pattern pattern) {
        Pattern activePattern = unwrap(pattern);
        if (activePattern instanceof EventPattern eventPattern) {
            return sanitize(eventPattern.type());
        }
        if (activePattern instanceof FollowedByPattern followedBy) {
            return eventName(followedBy.left());
        }
        if (activePattern instanceof EveryPattern every) {
            return eventName(every.child());
        }
        if (activePattern instanceof EveryProgressPattern progress) {
            return eventName(progress.remaining());
        }
        return "state";
    }

    private String entryNodeId(String automatonId) {
        return sanitize(automatonId + "_entry");
    }

    private String nodeId(String automatonId, String stateId) {
        return sanitize(automatonId + "_" + stateId);
    }

    private int numericId(String automatonId) {
        if (automatonId != null && automatonId.startsWith("a")) {
            try {
                return Integer.parseInt(automatonId.substring(1));
            } catch (NumberFormatException ignored) {
            }
        }
        return Integer.MAX_VALUE;
    }

    private boolean isEveryAThenEveryB(SimulationTrace trace) {
        return trace.patternDebug().equals("every (A) -> every (B)");
    }

    private String sanitize(String value) {
        return value.replaceAll("[^A-Za-z0-9_]", "_");
    }

    private String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }

    private enum BuildMode {
        DEFAULT,
        SPAWN_SOURCE,
        PREVIEW
    }

    private record PendingTransition(String fromStateId, String label, boolean dashed) {
    }

    private record PatternSkeleton(
        List<VisualState> states,
        List<VisualTransition> transitions,
        String entryStateId,
        List<PendingTransition> exits
    ) {
    }

    private VisualState state(String id, String label, boolean accepting, boolean preview) {
        return state(id, label, false, accepting, preview);
    }

    private VisualState state(String id, String label, boolean current, boolean accepting, boolean preview) {
        return new VisualState(id, label, current, accepting, preview);
    }
}
