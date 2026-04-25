package org.example.study.expr;

import org.example.study.StudyEvent;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

public final class Expressions {
    private Expressions() {
    }

    public static Expr val(Object value) {
        return new NamedExpr(format(value), (current, bindings) -> value);
    }

    public static Expr field(String name) {
        return new NamedExpr(name, (current, bindings) -> current.field(name));
    }

    public static Expr tag(String tag, String field) {
        return new NamedExpr(tag + "." + field, (current, bindings) -> {
            StudyEvent event = bindings.get(tag);
            return event == null ? null : event.field(field);
        });
    }

    public static Expr eq(Expr left, Expr right) {
        return binary(left, "=", right, Objects::equals);
    }

    public static Expr ne(Expr left, Expr right) {
        return binary(left, "!=", right, (a, b) -> !Objects.equals(a, b));
    }

    public static Expr lt(Expr left, Expr right) {
        return binary(left, "<", right, (a, b) -> compare(a, b) < 0);
    }

    public static Expr lte(Expr left, Expr right) {
        return binary(left, "<=", right, (a, b) -> compare(a, b) <= 0);
    }

    public static Expr gt(Expr left, Expr right) {
        return binary(left, ">", right, (a, b) -> compare(a, b) > 0);
    }

    public static Expr gte(Expr left, Expr right) {
        return binary(left, ">=", right, (a, b) -> compare(a, b) >= 0);
    }

    public static Expr in(Expr value, Expr... options) {
        String text = value + " in (" + Arrays.stream(options).map(Object::toString).collect(Collectors.joining(", ")) + ")";
        return new NamedExpr(text, (current, bindings) -> {
            Object candidate = value.eval(current, bindings);
            for (Expr option : options) {
                if (Objects.equals(candidate, option.eval(current, bindings))) {
                    return true;
                }
            }
            return false;
        });
    }

    public static Expr and(Expr... expressions) {
        return new NamedExpr(join(" and ", expressions), (current, bindings) -> {
            for (Expr expression : expressions) {
                if (!expression.evalBool(current, bindings)) {
                    return false;
                }
            }
            return true;
        });
    }

    public static Expr or(Expr... expressions) {
        return new NamedExpr(join(" or ", expressions), (current, bindings) -> {
            for (Expr expression : expressions) {
                if (expression.evalBool(current, bindings)) {
                    return true;
                }
            }
            return false;
        });
    }

    public static Expr not(Expr expression) {
        return new NamedExpr("not (" + expression + ")", (current, bindings) -> !expression.evalBool(current, bindings));
    }

    private static Expr binary(Expr left, String op, Expr right, BinaryPredicate predicate) {
        return new NamedExpr(left + " " + op + " " + right,
            (current, bindings) -> predicate.test(left.eval(current, bindings), right.eval(current, bindings)));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static int compare(Object left, Object right) {
        if (left instanceof Number leftNumber && right instanceof Number rightNumber) {
            return Double.compare(leftNumber.doubleValue(), rightNumber.doubleValue());
        }
        if (left instanceof Comparable comparable && right != null) {
            return comparable.compareTo(right);
        }
        throw new IllegalArgumentException("Cannot compare " + left + " and " + right);
    }

    private static String join(String separator, Expr[] expressions) {
        return Arrays.stream(expressions).map(expr -> "(" + expr + ")").collect(Collectors.joining(separator));
    }

    private static String format(Object value) {
        if (value instanceof String text) {
            return "'" + text + "'";
        }
        if (value instanceof List<?> list) {
            return list.toString();
        }
        return String.valueOf(value);
    }

    private interface BinaryPredicate {
        boolean test(Object left, Object right);
    }

    private record NamedExpr(String text, Expr delegate) implements Expr {
        @Override
        public Object eval(StudyEvent current, Map<String, StudyEvent> bindings) {
            return delegate.eval(current, bindings);
        }

        @Override
        public String toString() {
            return text;
        }
    }
}
