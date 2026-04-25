package org.example.study;

import org.example.study.expr.Expressions;
import org.example.study.pattern.Pattern;
import org.example.study.pattern.Patterns;
import org.junit.Test;

import java.time.Duration;

import static org.junit.Assert.assertTrue;

public class PatternDslTest {
    @Test
    public void rendersReadableDebugText() {
        Pattern pattern = Patterns.event("A").as("a").every()
            .followedBy(Patterns.event("B").as("b")
                .where(Expressions.field("id").eq(Expressions.tag("a", "id")))
                .build()
                .within(Duration.ofSeconds(10)));

        String debug = pattern.debug();
        assertTrue(debug.contains("every"));
        assertTrue(debug.contains("a=A"));
        assertTrue(debug.contains("b=B(id = a.id)"));
        assertTrue(debug.contains("timer:within(10 sec)"));
    }
}
