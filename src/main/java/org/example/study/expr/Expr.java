package org.example.study.expr;

import org.example.study.StudyEvent;

import java.util.Map;

@FunctionalInterface
public interface Expr {
    Object eval(StudyEvent current, Map<String, StudyEvent> bindings);

    default boolean evalBool(StudyEvent current, Map<String, StudyEvent> bindings) {
        Object value = eval(current, bindings);
        return Boolean.TRUE.equals(value);
    }

    default Expr eq(Expr other) {
        return Expressions.eq(this, other);
    }

    default Expr ne(Expr other) {
        return Expressions.ne(this, other);
    }

    default Expr lt(Expr other) {
        return Expressions.lt(this, other);
    }

    default Expr lte(Expr other) {
        return Expressions.lte(this, other);
    }

    default Expr gt(Expr other) {
        return Expressions.gt(this, other);
    }

    default Expr gte(Expr other) {
        return Expressions.gte(this, other);
    }
}
