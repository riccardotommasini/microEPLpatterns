package org.example.study.pattern;

public record EveryPattern(Pattern child) implements Pattern {
    @Override
    public String debug() {
        return "every (" + child.debug() + ")";
    }
}
