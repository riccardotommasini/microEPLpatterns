package org.example.study;

import org.example.study.expr.Expressions;
import org.example.study.epl.PatternEplPrinter;
import org.example.study.pattern.Pattern;
import org.example.study.pattern.Patterns;
import org.junit.Test;

import java.time.Duration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PatternEplPrinterTest {
    private final PatternEplPrinter printer = new PatternEplPrinter();

    @Test
    public void printsSimpleEveryFollowedByEveryPattern() {
        Pattern pattern = Patterns.event("A").as("a").every()
            .followedBy(Patterns.event("B").as("b").every());

        assertEquals("every a=A -> every b=B", printer.toPatternEpl(pattern));
        assertEquals("select * from pattern [every a=A -> every b=B]", printer.toStatementEpl(pattern));
    }

    @Test
    public void printsCorrelatedWithinPattern() {
        Pattern pattern = Patterns.event("A").as("a").every().followedBy(
            Patterns.event("B").as("b")
                .where(Expressions.field("id").eq(Expressions.tag("a", "id")))
                .build()
                .within(Duration.ofSeconds(10))
        );

        assertEquals("every a=A -> b=B(id=a.id) where timer:within(10.0d)", printer.toPatternEpl(pattern));
        assertEquals("select * from pattern [every a=A -> b=B(id=a.id) where timer:within(10.0d)]", printer.toStatementEpl(pattern));
    }

    @Test
    public void printsConjunctionAndDisjunctionPatterns() {
        Pattern andPattern = Patterns.event("A").as("a").every().followedBy(
            Patterns.and(Patterns.event("B").as("b").every(), Patterns.event("C").as("c").build())
        );
        Pattern orPattern = Patterns.or(
            Patterns.event("A").as("a").followedBy(Patterns.event("B").as("b").build()),
            Patterns.event("A").as("a").followedBy(Patterns.event("C").as("c").build())
        );

        assertEquals("every a=A -> every b=B and c=C", printer.toPatternEpl(andPattern));
        assertEquals("(a=A -> b=B) or (a=A -> c=C)", printer.toPatternEpl(orPattern));
        assertTrue(printer.toStatementEpl(orPattern).startsWith("select * from pattern ["));
    }
}
