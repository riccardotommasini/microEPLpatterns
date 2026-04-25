package org.example.study.pattern;

import org.example.study.expr.Expr;

import java.util.Optional;

public final class Patterns {
    private Patterns() {
    }

    public static EventBuilder event(String type) {
        return new EventBuilder(type, Optional.empty(), Optional.empty());
    }

    public static Pattern every(Pattern pattern) {
        return pattern.every();
    }

    public static Pattern followedBy(Pattern left, Pattern right) {
        return left.followedBy(right);
    }

    public static Pattern and(Pattern left, Pattern right) {
        return left.and(right);
    }

    public static Pattern or(Pattern left, Pattern right) {
        return left.or(right);
    }

    public record EventBuilder(String type, Optional<String> tag, Optional<Expr> filter) {
        public EventBuilder as(String tag) {
            return new EventBuilder(type, Optional.of(tag), filter);
        }

        public EventBuilder where(Expr filter) {
            return new EventBuilder(type, tag, Optional.of(filter));
        }

        public EventPattern build() {
            return new EventPattern(type, tag, filter);
        }

        public Pattern followedBy(Pattern next) {
            return build().followedBy(next);
        }

        public Pattern and(Pattern other) {
            return build().and(other);
        }

        public Pattern or(Pattern other) {
            return build().or(other);
        }

        public Pattern every() {
            return build().every();
        }
    }
}
