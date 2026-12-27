package com.drtheory.companion.core.text;

import com.drtheory.companion.core.domain.event.GemEvent.GemsSpent;
import com.drtheory.companion.core.domain.event.GemEvent.Purchase;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** The gem and purchase chat lines DR prints after a charge (pure, colour codes already removed): one reader for capture, shops and the augment tools. */
public final class GemLines {
    /** The charge line, for rule tables that match patterns. */
    public static final Pattern SPENT = Pattern.compile("^-([\\d,]+) ?G$");
    /** The "You bought" line, for rule tables that match patterns. */
    public static final Pattern BOUGHT = Pattern.compile("^You bought (\\d+) ?x ?(.+?)\\.$");

    private GemLines() {}

    /** "-250G" / "-1,250 G": the gems a charge took, or null when the line is none. */
    public static @Nullable GemsSpent spent(@Nullable String clean) {
        if (clean == null) return null;
        Matcher m = SPENT.matcher(clean.strip());
        return m.matches() ? new GemsSpent(Text.num(m.group(1))) : null;
    }

    /** "You bought 3x Dungeon Key." / "You bought 3 x Dungeon Key.": the item and amount, or null when the line is none. */
    public static @Nullable Purchase bought(@Nullable String clean) {
        if (clean == null) return null;
        Matcher m = BOUGHT.matcher(clean.strip());
        return m.matches() ? new Purchase(m.group(2), Long.parseLong(m.group(1))) : null;
    }
}
