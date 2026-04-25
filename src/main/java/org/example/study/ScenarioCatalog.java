package org.example.study;

import org.example.study.expr.Expressions;
import org.example.study.pattern.Pattern;
import org.example.study.pattern.Patterns;
import org.example.study.sim.EventStep;
import org.example.study.sim.InputStep;
import org.example.study.sim.TimeStep;
import org.example.study.yaml.YamlScenarioLoader;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public final class ScenarioCatalog {
    private ScenarioCatalog() {
    }

    public static Pattern patternById(String patternId) {
        return switch (patternId) {
            case "baseline-a-then-b" -> Patterns.event("A").as("a").followedBy(Patterns.event("B").as("b").build());
            case "every-a-then-b" -> Patterns.event("A").as("a").every().followedBy(Patterns.event("B").as("b").build());
            case "every-group-a-then-b" -> Patterns.every(Patterns.event("A").as("a").followedBy(Patterns.event("B").as("b").build()));
            case "a-then-every-b" -> Patterns.event("A").as("a").followedBy(Patterns.event("B").as("b").every());
            case "every-a-then-every-b" -> Patterns.event("A").every().followedBy(Patterns.event("B").every());
            case "every-a-then-b-within" -> Patterns.event("A").as("a").every().followedBy(Patterns.event("B").as("b").build().within(Duration.ofSeconds(10)));
            case "every-a-then-b-unbounded" -> Patterns.event("A").as("a").every().followedBy(Patterns.event("B").as("b").build());
            case "every-a-then-every-b-and-c", "every-a-then-b-and-c" -> Patterns.event("A").as("a").every().followedBy(
                Patterns.and(Patterns.event("B").as("b").every(), Patterns.event("C").as("c").build())
            );
            case "a-then-b-or-c" -> Patterns.or(
                Patterns.event("A").as("a").followedBy(Patterns.event("B").as("b").build()),
                Patterns.event("A").as("a").followedBy(Patterns.event("C").as("c").build())
            );
            case "correlated-every-a-then-b" -> Patterns.event("A").as("a").every().followedBy(
                Patterns.event("B").as("b")
                    .where(Expressions.field("id").eq(Expressions.tag("a", "id")))
                    .build()
            );
            case "correlated-every-a-then-every-b" -> Patterns.event("A").as("a").every().followedBy(
                Patterns.event("B").as("b")
                    .where(Expressions.field("id").eq(Expressions.tag("a", "id")))
                    .every()
            );
            case "correlated-every-a-then-every-b-then-every-c" -> Patterns.event("A").as("a").every().followedBy(
                Patterns.event("B").as("b")
                    .where(Expressions.field("id").eq(Expressions.tag("a", "id")))
                    .every()
            ).followedBy(
                Patterns.event("C").as("c")
                    .where(Expressions.field("id").eq(Expressions.tag("b", "id")))
                    .every()
            );
            default -> throw new IllegalArgumentException("Unknown patternId: " + patternId);
        };
    }

    public static Scenario findById(String scenarioId) {
        return all().stream()
            .filter(scenario -> scenario.id().equals(scenarioId))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Unknown scenarioId: " + scenarioId));
    }

    public static List<Scenario> all() {
        List<Scenario> scenarios = new ArrayList<>(builtIn());
        scenarios.addAll(yamlBacked());
        return List.copyOf(scenarios);
    }

    public static List<Scenario> builtIn() {
        return List.of(
            scenario(
                "baseline-a-then-b",
                "A -> B baseline",
                "One automaton advances from waiting for A to waiting for B, then completes.",
                patternById("baseline-a-then-b"),
                event(1_000, "A", "id", "1"),
                event(2_000, "B", "id", "1")
            ),
            scenario(
                "every-a-then-b",
                "every A -> B",
                "The left every persists and spawns one B watcher for every A.",
                patternById("every-a-then-b"),
                event(1_000, "A", "id", "1"),
                event(2_000, "A", "id", "2"),
                event(3_000, "B", "id", "x")
            ),
            scenario(
                "every-group-a-then-b",
                "every (A -> B)",
                "The whole sequence restarts only after a complete A-then-B match.",
                patternById("every-group-a-then-b"),
                event(1_000, "A", "id", "1"),
                event(2_000, "A", "id", "2"),
                event(3_000, "B", "id", "x"),
                event(4_000, "B", "id", "y")
            ),
            scenario(
                "a-then-every-b",
                "A -> every B",
                "One A opens a persistent B watcher that emits for every later B.",
                patternById("a-then-every-b"),
                event(1_000, "A", "id", "1"),
                event(2_000, "B", "id", "x"),
                event(3_000, "B", "id", "y")
            ),
            scenario(
                "every-a-then-every-b",
                "every A -> every B",
                "Reference visualization scenario: every A spawns B watchers, and each B watcher emits for every later B.",
                patternById("every-a-then-every-b"),
                event(1_000, "A", "id", "A1"),
                event(2_000, "A", "id", "A2"),
                event(3_000, "B", "id", "B1"),
                event(4_000, "A", "id", "A3"),
                event(5_000, "B", "id", "B2"),
                event(6_000, "B", "id", "B3")
            ),
            scenario(
                "every-a-then-b-within",
                "every A -> B within 10s",
                "Every A spawns a B watcher that expires after ten seconds if no B arrives.",
                patternById("every-a-then-b-within"),
                event(1_000, "A", "id", "1"),
                event(2_000, "A", "id", "2"),
                time(12_001),
                event(13_000, "B", "id", "late")
            ),
            scenario(
                "every-a-then-b-unbounded",
                "every A -> B without within",
                "The same input without within retains all B watchers until a B arrives.",
                patternById("every-a-then-b-unbounded"),
                event(1_000, "A", "id", "1"),
                event(2_000, "A", "id", "2"),
                time(12_001),
                event(13_000, "B", "id", "late")
            ),
            scenario(
                "every-a-then-every-b-and-c",
                "every A -> (B and C)",
                "Every A spawns a conjunction that needs both B and C in either order.",
                patternById("every-a-then-every-b-and-c"),
                event(1_000, "A", "id", "1"),
                event(2_000, "B", "id", "b1"),
                event(3_000, "C", "id", "c1")
            ),
            scenario(
                "a-then-b-or-c",
                "(A -> B) or (A -> C)",
                "Two branches race; either sequence can complete.",
                patternById("a-then-b-or-c"),
                event(1_000, "A", "id", "1"),
                event(2_000, "C", "id", "c1")
            ),
            scenario(
                "correlated-every-a-then-b",
                "every a=A -> b=B(id = a.id)",
                "Each A spawns a B watcher filtered by the prior tagged A id.",
                patternById("correlated-every-a-then-b"),
                event(1_000, "A", "id", "1"),
                event(2_000, "A", "id", "2"),
                event(3_000, "B", "id", "2"),
                event(4_000, "B", "id", "1")
            )
        );
    }

    public static List<Scenario> yamlBacked() {
        Path defaultYamlDir = Path.of("src/main/resources/scenarios");
        try {
            return new YamlScenarioLoader().load(defaultYamlDir);
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException("Unable to load YAML scenarios from " + defaultYamlDir, e);
        }
    }

    private static Scenario scenario(String id, String name, String description, Pattern pattern, InputStep... steps) {
        return new Scenario(id, name, description, pattern, List.of(steps));
    }

    private static EventStep event(long time, String type, Object... keyValues) {
        return new EventStep(time, StudyEvent.of(type, keyValues));
    }

    private static TimeStep time(long time) {
        return new TimeStep(time);
    }
}
