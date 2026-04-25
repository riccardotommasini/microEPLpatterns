package org.example.study.sim;

import org.example.study.StudyEvent;
import org.example.study.pattern.AndPattern;
import org.example.study.pattern.AndProgressPattern;
import org.example.study.pattern.EventPattern;
import org.example.study.pattern.EveryPattern;
import org.example.study.pattern.EveryProgressPattern;
import org.example.study.pattern.FollowedByPattern;
import org.example.study.pattern.OrPattern;
import org.example.study.pattern.Pattern;
import org.example.study.pattern.WithinPattern;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Incremental runner for the study-pattern simulator.
 *
 * <p>Unlike {@link PatternSimulator}, which consumes a whole list of steps at once,
 * this class lets callers push one step at a time and inspect the partial trace after
 * each input. This is useful for notebooks, REPLs, tests, and custom UIs that want
 * to observe the automata evolve interactively.</p>
 */
public final class PatternRunner {
    private final String scenarioId;
    private final String scenarioName;
    private final Pattern rootPattern;
    private final String patternDebug;
    private final List<RuntimeAutomaton> automata = new ArrayList<>();
    private final List<TraceFrame> frames = new ArrayList<>();
    private int nextId = 1;
    private int nextFrameIndex = 1;

    public PatternRunner(String scenarioId, String scenarioName, Pattern pattern) {
        this.scenarioId = scenarioId;
        this.scenarioName = scenarioName;
        this.rootPattern = pattern;
        this.patternDebug = pattern.debug();
        automata.add(createAutomaton(null, null, null, pattern, Map.of(), 0L));
        frames.add(frame(0, new TimeStep(0L), List.of(), Set.of()));
    }

    /**
     * Accepts any simulator input step.
     *
     * <p>This is the most general entry point: callers can pass either an
     * {@link EventStep} or a {@link TimeStep}. Use this when the caller already has
     * steps represented in the simulator's own model.</p>
     */
    public TraceFrame accept(InputStep step) {
        Set<String> changed = new LinkedHashSet<>();
        List<PatternMatch> matches = new ArrayList<>();
        expireAutomata(step.timeMillis(), changed);
        if (step instanceof EventStep eventStep) {
            processEvent(eventStep.event(), step.timeMillis(), changed, matches);
        }
        TraceFrame frame = frame(nextFrameIndex++, step, matches, changed);
        frames.add(frame);
        return frame;
    }

    /**
     * Convenience wrapper for {@link #accept(InputStep)} when the caller wants to send
     * a normal event without manually constructing an {@link EventStep}.
     *
     * <p>In short: {@code accept(...)} is generic, while {@code send(...)} is the
     * event-specific shorthand.</p>
     */
    public TraceFrame send(long timeMillis, StudyEvent event) {
        return accept(new EventStep(timeMillis, event));
    }

    /**
     * Convenience wrapper for {@link #accept(InputStep)} when the caller wants to
     * advance time without delivering an event.
     */
    public TraceFrame advanceTime(long timeMillis) {
        return accept(new TimeStep(timeMillis));
    }

    /**
     * Returns the latest frame currently known to the runner.
     */
    public TraceFrame currentFrame() {
        return frames.getLast();
    }

    /**
     * Returns the full trace accumulated so far, including the initial frame at time 0.
     */
    public SimulationTrace currentTrace() {
        return new SimulationTrace(scenarioId, scenarioName, patternDebug, List.copyOf(frames));
    }

    /**
     * Writes the current trace in a compact text form intended for CLI and debugging use.
     */
    public void printCurrentTrace(PrintStream out) {
        out.print(formatCurrentTrace());
    }

    /**
     * Formats the current trace as plain text.
     */
    public String formatCurrentTrace() {
        StringBuilder builder = new StringBuilder();
        builder.append("Scenario: ").append(scenarioId).append('\n');
        builder.append("Name: ").append(scenarioName).append('\n');
        builder.append("Pattern: ").append(patternDebug).append('\n');
        builder.append("Root Pattern: ").append(rootPattern.debug()).append('\n');
        builder.append('\n');
        for (TraceFrame frame : frames) {
            builder.append("Step ").append(frame.index()).append(": ").append(frame.step().label()).append('\n');
            builder.append("  active=").append(frame.activeCount())
                .append(" completed=").append(frame.completedCount())
                .append(" expired=").append(frame.expiredCount())
                .append(" total=").append(frame.totalHistoricalCount())
                .append('\n');
            String activeAutomata = frame.automata().stream()
                .filter(snapshot -> snapshot.status() == AutomatonStatus.ACTIVE)
                .map(snapshot -> snapshot.id() + "=" + snapshot.label())
                .reduce((left, right) -> left + ", " + right)
                .orElse("(none)");
            builder.append("  active automata: ").append(activeAutomata).append('\n');
            if (frame.matches().isEmpty()) {
                builder.append("  matches: (none)\n");
            } else {
                builder.append("  matches:\n");
                for (PatternMatch match : frame.matches()) {
                    builder.append("    - ").append(formatBindings(match.bindings())).append('\n');
                }
            }
            builder.append('\n');
        }
        return builder.toString();
    }

    private String formatBindings(Map<String, StudyEvent> bindings) {
        if (bindings.isEmpty()) {
            return "{}";
        }
        return bindings.entrySet().stream()
            .sorted(Map.Entry.comparingByKey())
            .map(entry -> entry.getKey() + "=" + entry.getValue())
            .reduce((left, right) -> left + ", " + right)
            .map(joined -> "{" + joined + "}")
            .orElse("{}");
    }

    private void processEvent(
        StudyEvent event,
        long now,
        Set<String> changed,
        List<PatternMatch> matches
    ) {
        List<RuntimeAutomaton> activeAtStart = automata.stream()
            .filter(automaton -> automaton.status == AutomatonStatus.ACTIVE)
            .toList();

        for (RuntimeAutomaton automaton : activeAtStart) {
            if (automaton.status != AutomatonStatus.ACTIVE) {
                continue;
            }
            Advance advance = advance(automaton.pattern, automaton.bindings, event);
            if (!advance.matched()) {
                continue;
            }
            changed.add(automaton.id);
            String spawnParentStateId = automaton.currentStateId();
            String triggerLabel = event.toString();

            if (advance.partials().isEmpty()) {
                automaton.complete("completed by " + event, triggerLabel);
            } else {
                Partial first = advance.partials().getFirst();
                automaton.advanceTo(first.pattern(), first.bindings(), "advanced by " + event, now, triggerLabel);
                for (int i = 1; i < advance.partials().size(); i++) {
                    RuntimeAutomaton spawned = createAutomaton(
                        automaton.id,
                        spawnParentStateId,
                        triggerLabel,
                        advance.partials().get(i).pattern(),
                        advance.partials().get(i).bindings(),
                        now
                    );
                    spawned.history.add("spawned by " + event + " from " + automaton.id);
                    automata.add(spawned);
                    changed.add(spawned.id);
                }
            }

            for (Map<String, StudyEvent> binding : advance.completions()) {
                matches.add(new PatternMatch(automaton.id, Map.copyOf(binding)));
                if (advance.partials().isEmpty()) {
                    automaton.bindings = new LinkedHashMap<>(binding);
                }
            }
        }
    }

    private void expireAutomata(long now, Set<String> changed) {
        for (RuntimeAutomaton automaton : automata) {
            if (automaton.status == AutomatonStatus.ACTIVE && automaton.deadlineMillis != null && now >= automaton.deadlineMillis) {
                automaton.status = AutomatonStatus.EXPIRED;
                automaton.history.add("expired at " + now);
                changed.add(automaton.id);
            }
        }
    }

    private RuntimeAutomaton createAutomaton(
        String parentId,
        String spawnParentStateId,
        String triggerLabel,
        Pattern pattern,
        Map<String, StudyEvent> bindings,
        long now
    ) {
        Long deadline = null;
        Pattern activePattern = pattern;
        if (pattern instanceof WithinPattern within) {
            activePattern = within.child();
            deadline = now + within.duration().toMillis();
        }
        RuntimeAutomaton automaton = new RuntimeAutomaton(
            "a" + nextId++,
            parentId,
            spawnParentStateId,
            triggerLabel,
            activePattern,
            bindings,
            now,
            deadline
        );
        automaton.history.add("created at " + now);
        if (deadline != null) {
            automaton.history.add("deadline " + deadline);
        }
        return automaton;
    }

    private TraceFrame frame(
        int index,
        InputStep step,
        List<PatternMatch> matches,
        Set<String> changed
    ) {
        List<AutomatonSnapshot> snapshots = automata.stream()
            .map(automaton -> automaton.snapshot(changed.contains(automaton.id)))
            .toList();
        int active = (int) snapshots.stream().filter(snapshot -> snapshot.status() == AutomatonStatus.ACTIVE).count();
        int completed = (int) snapshots.stream().filter(snapshot -> snapshot.status() == AutomatonStatus.COMPLETED).count();
        int expired = (int) snapshots.stream().filter(snapshot -> snapshot.status() == AutomatonStatus.EXPIRED).count();
        return new TraceFrame(index, step, snapshots, List.copyOf(matches), active, completed, expired, snapshots.size());
    }

    private Advance advance(Pattern pattern, Map<String, StudyEvent> bindings, StudyEvent event) {
        if (pattern instanceof EventPattern eventPattern) {
            if (!eventPattern.matches(event, bindings)) {
                return Advance.noMatch();
            }
            return Advance.complete(eventPattern.bind(event, bindings));
        }
        if (pattern instanceof FollowedByPattern followedBy) {
            Advance left = advance(followedBy.left(), bindings, event);
            if (!left.matched()) {
                return Advance.noMatch();
            }
            List<Partial> partials = new ArrayList<>();
            for (Partial partial : left.partials()) {
                partials.add(new Partial(new FollowedByPattern(partial.pattern(), followedBy.right()), partial.bindings()));
            }
            for (Map<String, StudyEvent> completedBindings : left.completions()) {
                partials.add(new Partial(followedBy.right(), completedBindings));
            }
            return new Advance(true, partials, List.of());
        }
        if (pattern instanceof EveryPattern every) {
            Advance child = advance(every.child(), bindings, event);
            if (!child.matched()) {
                return Advance.noMatch();
            }
            List<Partial> partials = new ArrayList<>();
            for (Partial partial : child.partials()) {
                partials.add(new Partial(new EveryProgressPattern(partial.pattern(), every.child()), partial.bindings()));
            }
            if (!child.completions().isEmpty()) {
                partials.add(new Partial(every, bindings));
            }
            return new Advance(true, partials, child.completions());
        }
        if (pattern instanceof EveryProgressPattern progress) {
            Advance child = advance(progress.remaining(), bindings, event);
            if (!child.matched()) {
                return Advance.noMatch();
            }
            List<Partial> partials = new ArrayList<>();
            for (Partial partial : child.partials()) {
                partials.add(new Partial(new EveryProgressPattern(partial.pattern(), progress.restart()), partial.bindings()));
            }
            if (!child.completions().isEmpty()) {
                partials.add(new Partial(new EveryPattern(progress.restart()), Map.of()));
            }
            return new Advance(true, partials, child.completions());
        }
        if (pattern instanceof AndPattern and) {
            return advance(new AndProgressPattern(and.left(), and.right(), false, false), bindings, event);
        }
        if (pattern instanceof AndProgressPattern progress) {
            return advanceAnd(progress, bindings, event);
        }
        if (pattern instanceof OrPattern or) {
            Advance left = advance(or.left(), bindings, event);
            Advance right = advance(or.right(), bindings, event);
            if (!left.matched() && !right.matched()) {
                return Advance.noMatch();
            }
            List<Partial> partials = new ArrayList<>();
            partials.addAll(left.partials());
            partials.addAll(right.partials());
            List<Map<String, StudyEvent>> completions = new ArrayList<>();
            completions.addAll(left.completions());
            completions.addAll(right.completions());
            return new Advance(true, partials, completions);
        }
        if (pattern instanceof WithinPattern within) {
            return advance(within.child(), bindings, event);
        }
        throw new IllegalArgumentException("Unsupported pattern " + pattern);
    }

    private Advance advanceAnd(AndProgressPattern progress, Map<String, StudyEvent> bindings, StudyEvent event) {
        List<AndState> states = List.of(new AndState(progress.left(), progress.right(), progress.leftDone(), progress.rightDone(), bindings, false));
        if (!progress.leftDone()) {
            states = advanceAndSide(states, true, event);
        }
        if (!progress.rightDone()) {
            states = advanceAndSide(states, false, event);
        }

        List<Partial> partials = new ArrayList<>();
        List<Map<String, StudyEvent>> completions = new ArrayList<>();
        boolean matched = false;
        for (AndState state : states) {
            if (!state.changed()) {
                continue;
            }
            matched = true;
            if (state.leftDone() && state.rightDone()) {
                completions.add(state.bindings());
            } else {
                partials.add(new Partial(new AndProgressPattern(state.left(), state.right(), state.leftDone(), state.rightDone()), state.bindings()));
            }
        }
        return matched ? new Advance(true, partials, completions) : Advance.noMatch();
    }

    private List<AndState> advanceAndSide(List<AndState> states, boolean leftSide, StudyEvent event) {
        List<AndState> next = new ArrayList<>();
        for (AndState state : states) {
            Pattern side = leftSide ? state.left() : state.right();
            Advance sideAdvance = advance(side, state.bindings(), event);
            next.add(state);
            for (Partial partial : sideAdvance.partials()) {
                next.add(state.replace(leftSide, partial.pattern(), false, partial.bindings()));
            }
            for (Map<String, StudyEvent> complete : sideAdvance.completions()) {
                next.add(state.replace(leftSide, side, true, complete));
            }
        }
        return next;
    }

    private record Partial(Pattern pattern, Map<String, StudyEvent> bindings) {
    }

    private record Advance(boolean matched, List<Partial> partials, List<Map<String, StudyEvent>> completions) {
        private static Advance noMatch() {
            return new Advance(false, List.of(), List.of());
        }

        private static Advance complete(Map<String, StudyEvent> bindings) {
            return new Advance(true, List.of(), List.of(bindings));
        }
    }

    private record AndState(
        Pattern left,
        Pattern right,
        boolean leftDone,
        boolean rightDone,
        Map<String, StudyEvent> bindings,
        boolean changed
    ) {
        private AndState replace(boolean leftSide, Pattern newPattern, boolean done, Map<String, StudyEvent> newBindings) {
            if (leftSide) {
                return new AndState(newPattern, right, done, rightDone, newBindings, true);
            }
            return new AndState(left, newPattern, leftDone, done, newBindings, true);
        }
    }

    private static final class RuntimeAutomaton {
        private final String id;
        private final String parentId;
        private final String spawnParentStateId;
        private final long startTimeMillis;
        private final Long deadlineMillis;
        private final List<String> history = new ArrayList<>();
        private String triggerLabel;
        private Pattern pattern;
        private Map<String, StudyEvent> bindings;
        private AutomatonStatus status = AutomatonStatus.ACTIVE;

        private RuntimeAutomaton(
            String id,
            String parentId,
            String spawnParentStateId,
            String triggerLabel,
            Pattern pattern,
            Map<String, StudyEvent> bindings,
            long startTimeMillis,
            Long deadlineMillis
        ) {
            this.id = id;
            this.parentId = parentId;
            this.spawnParentStateId = spawnParentStateId;
            this.triggerLabel = triggerLabel;
            this.pattern = pattern;
            this.bindings = new LinkedHashMap<>(bindings);
            this.startTimeMillis = startTimeMillis;
            this.deadlineMillis = deadlineMillis;
        }

        private void advanceTo(Pattern nextPattern, Map<String, StudyEvent> nextBindings, String reason, long now, String triggerLabel) {
            Pattern activePattern = nextPattern;
            Long ignoredDeadline = null;
            if (nextPattern instanceof WithinPattern within) {
                activePattern = within.child();
                ignoredDeadline = now + within.duration().toMillis();
            }
            this.pattern = activePattern;
            this.bindings = new LinkedHashMap<>(nextBindings);
            this.triggerLabel = triggerLabel;
            this.history.add(reason + " -> " + activePattern.debug());
            if (ignoredDeadline != null) {
                this.history.add("nested deadline requested " + ignoredDeadline + " (spawned branches carry deadlines)");
            }
        }

        private void complete(String reason, String triggerLabel) {
            this.status = AutomatonStatus.COMPLETED;
            this.triggerLabel = triggerLabel;
            this.history.add(reason);
        }

        private String currentStateId() {
            if (status == AutomatonStatus.COMPLETED) {
                return "s_match";
            }
            return stateId(pattern);
        }

        private String currentStateLabel() {
            if (status == AutomatonStatus.COMPLETED) {
                return "match";
            }
            return stateLabel(pattern);
        }

        private AutomatonSnapshot snapshot(boolean changedInFrame) {
            return new AutomatonSnapshot(
                id,
                parentId,
                spawnParentStateId,
                pattern,
                pattern.debug(),
                currentStateId(),
                currentStateLabel(),
                status,
                Map.copyOf(bindings),
                startTimeMillis,
                deadlineMillis,
                List.copyOf(history),
                triggerLabel,
                changedInFrame
            );
        }

        private String stateId(Pattern pattern) {
            Pattern activePattern = pattern instanceof WithinPattern within ? within.child() : pattern;
            if (activePattern instanceof FollowedByPattern followedBy) {
                return stateId(followedBy.left());
            }
            if (activePattern instanceof EveryProgressPattern progress) {
                return stateId(progress.remaining());
            }
            if (activePattern instanceof EveryPattern every) {
                return "s_every_" + eventName(every.child());
            }
            if (activePattern instanceof EventPattern eventPattern) {
                return "s_" + sanitize(eventPattern.type());
            }
            if (activePattern instanceof AndProgressPattern || activePattern instanceof AndPattern) {
                return "s_and";
            }
            if (activePattern instanceof OrPattern) {
                return "s_or";
            }
            return "s_current";
        }

        private String stateLabel(Pattern pattern) {
            Pattern activePattern = pattern instanceof WithinPattern within ? within.child() : pattern;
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
            if (activePattern instanceof AndProgressPattern || activePattern instanceof AndPattern) {
                return "and";
            }
            if (activePattern instanceof OrPattern) {
                return "or";
            }
            return activePattern.debug();
        }

        private String eventName(Pattern pattern) {
            Pattern activePattern = pattern instanceof WithinPattern within ? within.child() : pattern;
            if (activePattern instanceof EventPattern eventPattern) {
                return sanitize(eventPattern.type());
            }
            if (activePattern instanceof FollowedByPattern followedBy) {
                return eventName(followedBy.left());
            }
            if (activePattern instanceof EveryPattern every) {
                return eventName(every.child());
            }
            return "state";
        }

        private String sanitize(String value) {
            return value.replaceAll("[^A-Za-z0-9_]", "_");
        }
    }
}
