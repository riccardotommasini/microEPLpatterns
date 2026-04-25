package org.example.study;

import org.example.study.epl.PatternEplPrinter;
import org.example.study.sim.AutomatonStatus;
import org.example.study.sim.PatternMatch;
import org.example.study.sim.PatternSimulator;

import java.util.Map;

public final class StudyConsoleExample {
    private StudyConsoleExample() {
    }

    public static void run(String scenarioId) {
        Scenario scenario = ScenarioCatalog.findById(scenarioId);
        PatternEplPrinter printer = new PatternEplPrinter();
        var trace = new PatternSimulator().simulate(scenario.id(), scenario.name(), scenario.pattern(), scenario.steps());

        System.out.println("Scenario: " + scenario.id());
        System.out.println("Name: " + scenario.name());
        System.out.println("Description: " + scenario.description());
        System.out.println("DSL: " + scenario.pattern().debug());
        System.out.println("EPL pattern: " + printer.toPatternEpl(scenario.pattern()));
        System.out.println("EPL statement: " + printer.toStatementEpl(scenario.pattern()));
        System.out.println();

        for (var frame : trace.frames()) {
            System.out.println("Step " + frame.index() + ": " + frame.step().label());
            System.out.println("  active=" + frame.activeCount()
                + " completed=" + frame.completedCount()
                + " expired=" + frame.expiredCount()
                + " total=" + frame.totalHistoricalCount());

            String activeAutomata = frame.automata().stream()
                .filter(snapshot -> snapshot.status() == AutomatonStatus.ACTIVE)
                .map(snapshot -> snapshot.id() + "=" + snapshot.label())
                .reduce((left, right) -> left + ", " + right)
                .orElse("(none)");
            System.out.println("  active automata: " + activeAutomata);

            if (frame.matches().isEmpty()) {
                System.out.println("  matches: (none)");
            } else {
                System.out.println("  matches:");
                for (PatternMatch match : frame.matches()) {
                    System.out.println("    - " + formatBindings(match.bindings()));
                }
            }
            System.out.println();
        }
    }

    private static String formatBindings(Map<String, StudyEvent> bindings) {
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
}
