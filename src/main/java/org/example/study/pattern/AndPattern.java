package org.example.study.pattern;

public record AndPattern(Pattern left, Pattern right) implements Pattern {
    @Override
    public String debug() {
        return "(" + left.debug() + " and " + right.debug() + ")";
    }
}
