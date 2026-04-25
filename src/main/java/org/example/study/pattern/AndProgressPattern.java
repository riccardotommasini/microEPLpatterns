package org.example.study.pattern;

public record AndProgressPattern(Pattern left, Pattern right, boolean leftDone, boolean rightDone) implements Pattern {
    @Override
    public String debug() {
        return "(" + (leftDone ? "done" : left.debug()) + " and " + (rightDone ? "done" : right.debug()) + ")";
    }
}
