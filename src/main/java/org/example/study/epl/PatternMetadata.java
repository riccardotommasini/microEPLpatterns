package org.example.study.epl;

import org.example.study.pattern.AndPattern;
import org.example.study.pattern.AndProgressPattern;
import org.example.study.pattern.EventPattern;
import org.example.study.pattern.EveryPattern;
import org.example.study.pattern.EveryProgressPattern;
import org.example.study.pattern.FollowedByPattern;
import org.example.study.pattern.OrPattern;
import org.example.study.pattern.Pattern;
import org.example.study.pattern.WithinPattern;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

public record PatternMetadata(Set<String> eventTypes, Map<String, String> tagsToTypes) {
    public static PatternMetadata from(Pattern pattern) {
        Set<String> eventTypes = new LinkedHashSet<>();
        Map<String, String> tagsToTypes = new LinkedHashMap<>();
        collect(pattern, eventTypes, tagsToTypes);
        return new PatternMetadata(Set.copyOf(eventTypes), Map.copyOf(tagsToTypes));
    }

    private static void collect(Pattern pattern, Set<String> eventTypes, Map<String, String> tagsToTypes) {
        if (pattern instanceof EventPattern event) {
            eventTypes.add(event.type());
            event.tag().ifPresent(tag -> tagsToTypes.put(tag, event.type()));
            return;
        }
        if (pattern instanceof FollowedByPattern followedBy) {
            collect(followedBy.left(), eventTypes, tagsToTypes);
            collect(followedBy.right(), eventTypes, tagsToTypes);
            return;
        }
        if (pattern instanceof EveryPattern every) {
            collect(every.child(), eventTypes, tagsToTypes);
            return;
        }
        if (pattern instanceof AndPattern and) {
            collect(and.left(), eventTypes, tagsToTypes);
            collect(and.right(), eventTypes, tagsToTypes);
            return;
        }
        if (pattern instanceof OrPattern or) {
            collect(or.left(), eventTypes, tagsToTypes);
            collect(or.right(), eventTypes, tagsToTypes);
            return;
        }
        if (pattern instanceof WithinPattern within) {
            collect(within.child(), eventTypes, tagsToTypes);
            return;
        }
        if (pattern instanceof EveryProgressPattern progress) {
            collect(progress.remaining(), eventTypes, tagsToTypes);
            collect(progress.restart(), eventTypes, tagsToTypes);
            return;
        }
        if (pattern instanceof AndProgressPattern progress) {
            collect(progress.left(), eventTypes, tagsToTypes);
            collect(progress.right(), eventTypes, tagsToTypes);
        }
    }
}
