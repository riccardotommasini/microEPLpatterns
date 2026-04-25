package org.example.study.pattern;

public record EveryProgressPattern(Pattern remaining, Pattern restart) implements Pattern {
    @Override
    public String debug() {
        return "every-progress(" + remaining.debug() + " then restart " + restart.debug() + ")";
    }
}
