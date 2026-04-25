package org.example.study;

import org.example.study.sim.EventStep;
import org.example.study.yaml.YamlScenarioLoader;
import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class YamlScenarioLoaderTest {
    @Test
    public void loadsScenariosFromSingleYamlFile() throws Exception {
        List<Scenario> scenarios = new YamlScenarioLoader().load(Path.of("src/main/resources/scenarios/correlation.yaml"));

        assertEquals(2, scenarios.size());
        assertEquals("yaml-correlated-every", scenarios.get(0).id());
        assertEquals("every (a=A) -> b=B(id = a.id)", scenarios.get(0).pattern().debug());
        assertEquals(4, scenarios.get(0).steps().size());
        assertTrue(scenarios.get(0).steps().get(0) instanceof EventStep);
    }

    @Test
    public void loadsAllYamlFilesFromDirectory() throws Exception {
        List<Scenario> scenarios = new YamlScenarioLoader().load(Path.of("src/main/resources/scenarios"));

        assertTrue(scenarios.size() >= 9);
        assertTrue(scenarios.stream().anyMatch(scenario -> scenario.id().equals("yaml-every-within-expires")));
        assertTrue(scenarios.stream().anyMatch(scenario -> scenario.id().equals("yaml-a-then-every-b")));
        assertTrue(scenarios.stream().anyMatch(scenario -> scenario.id().equals("yaml-file-long-within")));
        assertTrue(scenarios.stream().anyMatch(scenario -> scenario.id().equals("yaml-inline-every-a-then-every-b-and-c")));
    }

    @Test
    public void loadsCsvBackedScenarioStreams() throws Exception {
        List<Scenario> scenarios = new YamlScenarioLoader().load(Path.of("src/main/resources/scenarios/file-backed-streams.yaml"));

        Scenario within = scenarios.stream()
            .filter(scenario -> scenario.id().equals("yaml-file-long-within"))
            .findFirst()
            .orElseThrow();
        Scenario correlated = scenarios.stream()
            .filter(scenario -> scenario.id().equals("yaml-file-long-correlated"))
            .findFirst()
            .orElseThrow();
        Scenario correlatedTriple = scenarios.stream()
            .filter(scenario -> scenario.id().equals("yaml-file-correlated-every-a-then-every-b-then-every-c"))
            .findFirst()
            .orElseThrow();

        assertEquals(30, within.steps().size());
        assertEquals(32, correlated.steps().size());
        assertEquals(36, correlatedTriple.steps().size());
        assertTrue(within.steps().get(0) instanceof EventStep);
        assertEquals("every (a=A) -> b=B(id = a.id)", correlated.pattern().debug());
        assertEquals("every (a=A) -> every (b=B(id = a.id)) -> every (c=C(id = b.id))", correlatedTriple.pattern().debug());
    }

    @Test
    public void loadsInlinePatternExpressionsFromYaml() throws Exception {
        List<Scenario> scenarios = new YamlScenarioLoader().load(Path.of("src/main/resources/scenarios/inline-patterns.yaml"));

        Scenario everyAnd = scenarios.stream()
            .filter(scenario -> scenario.id().equals("yaml-inline-every-a-then-every-b-and-c"))
            .findFirst()
            .orElseThrow();
        Scenario correlatedWithin = scenarios.stream()
            .filter(scenario -> scenario.id().equals("yaml-inline-correlated-within"))
            .findFirst()
            .orElseThrow();

        assertEquals("every (a=A) -> (every (b=B) and c=C)", everyAnd.pattern().debug());
        assertEquals("every (a=A) -> b=B(id = a.id) where timer:within(10 sec)", correlatedWithin.pattern().debug());
        assertEquals(3, everyAnd.steps().size());
    }

    @Test
    public void rejectsYamlThatDefinesBothPatternIdAndPattern() throws Exception {
        Path tempFile = Files.createTempFile("yaml-pattern-conflict", ".yaml");
        try {
            Files.writeString(tempFile, """
                scenarios:
                  - id: invalid
                    patternId: every-a-then-b
                    pattern: every a=A -> b=B
                    stream:
                      - time: 1000
                        type: A
                """);

            try {
                new YamlScenarioLoader().load(tempFile);
                fail("Expected loader to reject both patternId and pattern");
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage().contains("exactly one of patternId or pattern"));
            }
        } finally {
            try {
                Files.deleteIfExists(tempFile);
            } catch (IOException ignored) {
            }
        }
    }
}
