package org.example.study.sim;

public sealed interface InputStep permits EventStep, TimeStep {
    long timeMillis();

    String label();
}
