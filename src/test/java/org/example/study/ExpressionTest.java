package org.example.study;

import org.example.study.expr.Expressions;
import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ExpressionTest {
    @Test
    public void evaluatesFieldsTaggedReferencesComparisonsAndBooleanOperators() {
        StudyEvent current = StudyEvent.of("B", "id", "42", "amount", 12);
        StudyEvent tagged = StudyEvent.of("A", "id", "42", "amount", 10);
        Map<String, StudyEvent> bindings = Map.of("a", tagged);

        assertTrue(Expressions.field("id").eq(Expressions.tag("a", "id")).evalBool(current, bindings));
        assertTrue(Expressions.field("amount").gt(Expressions.val(10)).evalBool(current, bindings));
        assertTrue(Expressions.in(Expressions.field("id"), Expressions.val("41"), Expressions.val("42")).evalBool(current, bindings));
        assertTrue(Expressions.and(
            Expressions.field("id").eq(Expressions.tag("a", "id")),
            Expressions.field("amount").gte(Expressions.val(12))
        ).evalBool(current, bindings));
        assertTrue(Expressions.or(
            Expressions.field("id").eq(Expressions.val("missing")),
            Expressions.field("amount").lt(Expressions.val(20))
        ).evalBool(current, bindings));
        assertTrue(Expressions.not(Expressions.field("id").ne(Expressions.val("42"))).evalBool(current, bindings));
        assertFalse(Expressions.field("amount").lte(Expressions.val(5)).evalBool(current, bindings));
    }
}
