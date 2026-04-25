package org.example.study.sim;

import org.example.study.StudyEvent;

public record EventStep(long timeMillis, StudyEvent event) implements InputStep {
    @Override
    public String label() {
        return "event " + event;
    }
}
