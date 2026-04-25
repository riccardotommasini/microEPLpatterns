package org.example.study.pattern;

public record OrPattern(Pattern left, Pattern right) implements Pattern {
    @Override
    public String debug() {
        return "(" + left.debug() + " or " + right.debug() + ")";
    }
}
