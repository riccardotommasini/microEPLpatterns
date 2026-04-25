package org.example.study.pattern;

import java.time.Duration;

public record WithinPattern(Pattern child, Duration duration) implements Pattern {
    @Override
    public String debug() {
        return child.debug() + " where timer:within(" + duration.toSeconds() + " sec)";
    }
}
