package com.drtheory.companion.core.text;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** The text of a shop's "Buy" dialog (pure, colour codes removed): the confirmation and the "how many" prompt, amounts with or without thousands separators. */
public final class ShopText {
    private static final Pattern CONFIRM =
            Pattern.compile("Buy\\s+(\\d+)x\\s*([^\\n]*?)\\s+for\\s+([\\d,]+)\\s+gems?\\?");
    private static final Pattern MANY =
            Pattern.compile("How many\\?\\s*(\\d+)\\s+to\\s+([\\d,]+),\\s*at\\s+([\\d,]+)\\s+gems?\\s+each");
    private static final Pattern MAX = Pattern.compile("(?i)\\b1\\s+to\\s+([\\d,]+)");

    private ShopText() {}

    /** "Buy 1x Dungeon Key for 1,500 gems?". */
    public record Confirm(int count, String item, long price) {}

    /** "How many? 1 to 64, at 1,200 gems each.": the most that can be bought and the price of one. */
    public record Many(int min, int max, long each) {}

    /** The confirmation in {@code text}, or null. */
    public static @Nullable Confirm confirm(@Nullable String text) {
        if (text == null) return null;
        Matcher m = CONFIRM.matcher(text);
        return m.find() ? new Confirm(Integer.parseInt(m.group(1)), m.group(2).strip(), Text.num(m.group(3))) : null;
    }

    /** The "how many" prompt in {@code text} (priced in gems), or null. */
    public static @Nullable Many many(@Nullable String text) {
        if (text == null) return null;
        Matcher m = MANY.matcher(text);
        return m.find()
                ? new Many(Integer.parseInt(m.group(1)), (int) Text.num(m.group(2)), Text.num(m.group(3)))
                : null;
    }

    /** The most a "1 to N" prompt allows (any currency), or -1 when {@code text} has none. */
    public static long max(@Nullable String text) {
        if (text == null) return -1;
        Matcher m = MAX.matcher(text);
        if (!m.find()) return -1;
        try {
            return Text.num(m.group(1));
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
