package org.example.study;

import org.junit.Test;

import static org.junit.Assert.assertTrue;

public class ScenarioCatalogTest {
    @Test
    public void allIncludesYamlBackedScenarios() {
        assertTrue(ScenarioCatalog.all().stream().anyMatch(scenario -> scenario.id().equals("yaml-file-long-within")));
        assertTrue(ScenarioCatalog.all().stream().anyMatch(scenario -> scenario.id().equals("yaml-correlated-every")));
    }

    @Test
    public void builtInRemainsAvailableSeparately() {
        assertTrue(ScenarioCatalog.builtIn().stream().anyMatch(scenario -> scenario.id().equals("every-a-then-b")));
        assertTrue(ScenarioCatalog.builtIn().stream().anyMatch(scenario -> scenario.id().equals("every-a-then-every-b")));
        assertTrue(ScenarioCatalog.builtIn().stream().anyMatch(scenario -> scenario.id().equals("every-a-then-every-b-and-c")));
        assertTrue(ScenarioCatalog.builtIn().stream().noneMatch(scenario -> scenario.id().equals("yaml-file-long-within")));
    }
}
