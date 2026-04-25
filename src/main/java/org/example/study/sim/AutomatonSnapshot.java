package org.example.study.sim;

import org.example.study.StudyEvent;
import org.example.study.pattern.Pattern;

import java.util.List;
import java.util.Map;

public record AutomatonSnapshot(
    String id,
    String parentId,
    String spawnParentStateId,
    Pattern pattern,
    String label,
    String currentStateId,
    String currentStateLabel,
    AutomatonStatus status,
    Map<String, StudyEvent> bindings,
    long startTimeMillis,
    Long deadlineMillis,
    List<String> history,
    String triggerLabel,
    boolean changedInFrame
) {
}
