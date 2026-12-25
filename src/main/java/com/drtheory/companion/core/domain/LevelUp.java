package com.drtheory.companion.core.domain;

import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** DR's level-up lines: "LEVEL UP" then "New Level: 105" (indented, system chat). Pure. */
public final class LevelUp {

    private static final Pattern NEW_LEVEL = Pattern.compile("^\\s*New Level: (\\d{1,4})\\s*$");

    private LevelUp() {}

    /** The new level of a "New Level: N" line (colours removed), or empty for any other line. */
    public static OptionalInt parse(String clean) {
        if (clean == null) return OptionalInt.empty();
        Matcher m = NEW_LEVEL.matcher(clean);
        return m.matches() ? OptionalInt.of(Integer.parseInt(m.group(1))) : OptionalInt.empty();
    }
}
