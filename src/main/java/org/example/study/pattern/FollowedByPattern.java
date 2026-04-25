package org.example.study.pattern;

public record FollowedByPattern(Pattern left, Pattern right) implements Pattern {
    @Override
    public String debug() {
        return left.debug() + " -> " + right.debug();
    }
}
