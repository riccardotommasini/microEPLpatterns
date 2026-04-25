package org.example.study;

import org.example.study.epl.PatternEplParser;
import org.example.study.epl.PatternEplPrinter;
import org.example.study.pattern.Pattern;
import org.junit.Test;

import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PatternEplBridgeTest {
    @Test
    public void roundTripsCatalogPatternsThroughPrinterAndParser() {
        PatternEplPrinter printer = new PatternEplPrinter();
        PatternEplParser parser = new PatternEplParser();
        Set<String> seen = new LinkedHashSet<>();

        for (Scenario scenario : ScenarioCatalog.all()) {
            String original = printer.toPatternEpl(scenario.pattern());
            if (!seen.add(original)) {
                continue;
            }
            Pattern reparsed = parser.parsePattern(original);
            assertEquals(original, printer.toPatternEpl(reparsed));
        }
    }

    @Test
    public void parsesFullStatementEplBackIntoPattern() {
        Pattern pattern = ScenarioCatalog.patternById("correlated-every-a-then-every-b-then-every-c");
        PatternEplPrinter printer = new PatternEplPrinter();
        PatternEplParser parser = new PatternEplParser();

        String statement = printer.toStatementEpl(pattern);
        Pattern reparsed = parser.parsePattern(statement);

        assertEquals(printer.toPatternEpl(pattern), printer.toPatternEpl(reparsed));
    }

    @Test
    public void builtInCatalogIncludesConsoleExampleScenario() {
        assertTrue(ScenarioCatalog.builtIn().stream().anyMatch(scenario -> scenario.id().equals("every-a-then-every-b-and-c")));
        assertEquals("every-a-then-every-b-and-c", ScenarioCatalog.findById("every-a-then-every-b-and-c").id());
    }
}
