package org.example.study;

import org.example.study.epl.EsperParityHarness;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertTrue;

public class EsperParityTest {
    @Test
    public void catalogScenariosMatchEsperEvaluation() throws Exception {
        EsperParityHarness harness = new EsperParityHarness();
        List<String> mismatches = new ArrayList<>();

        for (Scenario scenario : ScenarioCatalog.all()) {
            var result = harness.compare(scenario);
            if (result.matches()) {
                continue;
            }
            StringBuilder detail = new StringBuilder()
                .append(scenario.id())
                .append(" -> ")
                .append(result.statementEpl());
            result.frames().stream()
                .filter(frame -> !frame.matches())
                .forEach(frame -> detail.append("\nframe ")
                    .append(frame.frameIndex())
                    .append(" ")
                    .append(frame.stepLabel())
                    .append(" simulator=")
                    .append(frame.simulatorMatches())
                    .append(" esper=")
                    .append(frame.esperMatches()));
            mismatches.add(detail.toString());
        }

        assertTrue("Esper parity mismatches:\n" + String.join("\n\n", mismatches), mismatches.isEmpty());
    }
}
