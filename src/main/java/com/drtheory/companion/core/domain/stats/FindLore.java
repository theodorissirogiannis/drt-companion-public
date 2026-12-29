package com.drtheory.companion.core.domain.stats;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * An item's Item, Gem or Key Find lore line: {@code ITEM FIND: +8% (6-10)}, with an augment {@code ITEM FIND: +8% +2% (6-10)}.
 *
 * @param find which stat
 * @param value the item's share, its roll plus any augment
 */
public record FindLore(Find find, double value) {

    private static final Pattern LINE = Pattern.compile(
            "^\\s*(ITEM|GEM|KEY) FIND: \\+(\\d+(?:\\.\\d+)?)%((?:\\s+\\+\\d+(?:\\.\\d+)?%)*)(?:\\s*\\(.*\\))?\\s*$");
    private static final Pattern PLUS = Pattern.compile("\\+(\\d+(?:\\.\\d+)?)%");

    /** The find in one lore line, or null when it is not one. */
    public static @Nullable FindLore of(String loreLine) {
        Matcher m = LINE.matcher(loreLine);
        if (!m.matches()) return null;
        Find f = Find.ofName(m.group(1) + " FIND");
        if (f == null) return null;
        double v = Double.parseDouble(m.group(2));
        Matcher a = PLUS.matcher(m.group(3));
        while (a.find()) v += Double.parseDouble(a.group(1));
        return new FindLore(f, v);
    }
}
