package com.drtheory.companion.core.domain.profile;

import java.util.List;

/**
 * One stat of the Profile menu: its total and the breakdown of it.
 *
 * @param name e.g. {@code Item Find}
 * @param totalText the total as shown ({@code 57%}, {@code 66.31/s}, {@code 607 - 619})
 * @param total the number in it (the midpoint of a range)
 * @param unit what follows the number ({@code %}, {@code /s}, {@code %/s} or empty)
 * @param sources the breakdown, in the order shown
 */
public record StatLine(String name, String totalText, double total, String unit, List<Source> sources) {
    public StatLine {
        sources = List.copyOf(sources);
    }

    /** The sum of the sources of {@code kind}. */
    public double sum(SourceKind kind) {
        double s = 0;
        for (Source x : sources) if (x.kind() == kind) s += x.value();
        return s;
    }

    /** The sources that are not timed buffs. */
    public List<Source> permanent() {
        return sources.stream().filter(s -> s.kind() != SourceKind.BUFF).toList();
    }
}
