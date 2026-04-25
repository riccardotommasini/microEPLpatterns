package org.example.study.pattern;

import java.time.Duration;

public sealed interface Pattern permits EventPattern, FollowedByPattern, EveryPattern, EveryProgressPattern, AndPattern, OrPattern, WithinPattern, AndProgressPattern {
    String debug();

    default Pattern followedBy(Pattern next) {
        return new FollowedByPattern(this, next);
    }

    default Pattern and(Pattern other) {
        return new AndPattern(this, other);
    }

    default Pattern or(Pattern other) {
        return new OrPattern(this, other);
    }

    default Pattern every() {
        return new EveryPattern(this);
    }

    default Pattern within(Duration duration) {
        return new WithinPattern(this, duration);
    }
}
