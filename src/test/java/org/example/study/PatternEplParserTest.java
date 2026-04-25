package org.example.study;

import org.example.study.epl.PatternEplParser;
import org.example.study.epl.PatternEplPrinter;
import org.example.study.pattern.Pattern;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PatternEplParserTest {
    private final PatternEplParser parser = new PatternEplParser();
    private final PatternEplPrinter printer = new PatternEplPrinter();

    @Test
    public void parsesEveryFollowedByEveryAndConjunction() {
        Pattern pattern = parser.parsePattern("every a=A -> every b=B and c=C");

        assertEquals("every (a=A) -> (every (b=B) and c=C)", pattern.debug());
        assertEquals("every a=A -> every b=B and c=C", printer.toPatternEpl(pattern));
    }

    @Test
    public void parsesCorrelatedWithinFromFullStatement() {
        Pattern pattern = parser.parsePattern("""
            select * from pattern [
              every a=A ->
              b=B(id = a.id) where timer:within(10.0d)
            ]
            """);

        assertEquals("every (a=A) -> b=B(id = a.id) where timer:within(10 sec)", pattern.debug());
        assertEquals("every a=A -> b=B(id=a.id) where timer:within(10.0d)", printer.toPatternEpl(pattern));
    }

    @Test
    public void parsesOrBranchesWithParentheses() {
        Pattern pattern = parser.parsePattern("(a=A -> b=B) or (a=A -> c=C)");

        assertEquals("(a=A -> b=B or a=A -> c=C)", pattern.debug());
        assertEquals("(a=A -> b=B) or (a=A -> c=C)", printer.toPatternEpl(pattern));
    }

    @Test
    public void parsesBooleanAndInFilterExpressions() {
        String expression = parser.parseExpr("id = a.id and amount >= 10 and status in ('open', 'closed')").toString();

        assertEquals("(id = a.id) and (amount >= 10.0) and (status in ('open', 'closed'))", expression);
    }

    @Test
    public void parsesCatalogPatternEplIntoEquivalentFluentApi() {
        Scenario scenario = ScenarioCatalog.findById("correlated-every-a-then-b");
        Pattern reparsed = parser.parsePattern(printer.toStatementEpl(scenario.pattern()));

        assertEquals(printer.toPatternEpl(scenario.pattern()), printer.toPatternEpl(reparsed));
        assertTrue(reparsed.debug().contains("a.id"));
    }
}
