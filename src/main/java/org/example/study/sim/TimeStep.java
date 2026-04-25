package org.example.study.sim;

public record TimeStep(long timeMillis) implements InputStep {
    @Override
    public String label() {
        return "time " + timeMillis;
    }
}
