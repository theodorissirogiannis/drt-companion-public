package com.drtheory.companion.core.domain.stats;

import java.util.EnumMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The finds a buff text raises: {@code +24% GEM FIND, +12% ITEM FIND} (a fish buff) gives Gem 24 and Item 12. */
public final class FindBuffText {

    private static final Pattern PART = Pattern.compile("\\+(\\d+(?:\\.\\d+)?)%\\s+(ITEM|GEM|KEY) FIND");

    private FindBuffText() {}

    /** The find parts of the text; empty when it holds none (a Luck fish gives Item and Gem Find, a Bait fish none). */
    public static Map<Find, Double> parse(String buff) {
        Map<Find, Double> out = new EnumMap<>(Find.class);
        Matcher m = PART.matcher(buff.toUpperCase(java.util.Locale.ROOT));
        while (m.find()) {
            Find f = Find.ofName(m.group(2) + " FIND");
            if (f != null) out.merge(f, Double.parseDouble(m.group(1)), Double::sum);
        }
        return out;
    }
}
