package org.example.study;

import org.example.study.epl.EsperParityHarness;

public final class StudyParityRunner {
    private StudyParityRunner() {
    }

    public static void runCatalogComparison() throws Exception {
        EsperParityHarness harness = new EsperParityHarness();
        int matched = 0;
        for (Scenario scenario : ScenarioCatalog.all()) {
            var result = harness.compare(scenario);
            boolean ok = result.matches();
            if (ok) {
                matched++;
            }
            System.out.println((ok ? "[OK] " : "[DIFF] ") + scenario.id());
            System.out.println("  " + result.statementEpl());
            if (!ok) {
                result.frames().stream()
                    .filter(frame -> !frame.matches())
                    .forEach(frame -> {
                        System.out.println("  frame " + frame.frameIndex() + " " + frame.stepLabel());
                        System.out.println("    simulator=" + frame.simulatorMatches());
                        System.out.println("    esper=" + frame.esperMatches());
                    });
            }
        }
        System.out.println();
        System.out.println("Catalog parity: " + matched + "/" + ScenarioCatalog.all().size() + " scenarios matched Esper.");
    }
}
