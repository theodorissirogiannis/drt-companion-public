package com.drtheory.companion.core.domain.profile;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One line of a stat's breakdown: where a share of the total comes from.
 *
 * @param label the source as the tooltip names it (a wrapped label already joined), e.g. {@code [+6] Lucky Helmet of Thorns}
 * @param kind what it comes from
 * @param value its share (the midpoint of a range such as {@code +5 - 5})
 */
public record Source(String label, SourceKind kind, double value) {

    private static final Pattern GEAR = Pattern.compile("^\\[\\+(\\d+)] (.+)$");

    /** The item's plus for a gear source, else -1. */
    public int gearPlus() {
        Matcher m = GEAR.matcher(label);
        return m.matches() ? Integer.parseInt(m.group(1)) : -1;
    }

    /** The item's name without its {@code [+N]} prefix for a gear source, else the label. */
    public String gearName() {
        Matcher m = GEAR.matcher(label);
        return m.matches() ? m.group(2) : label;
    }
}
