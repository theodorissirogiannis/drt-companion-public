package com.drtheory.companion.core.domain;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DR does not kill a player in a dungeon or a rift passage: it eliminates them ("[Dungeon] &lt;name&gt; has been eliminated.",
 * "[Rift Passage] &lt;name&gt; has been eliminated.", system chat), with no death-penalty line and no death of the player entity.
 * Pure.
 */
public final class Elimination {

    private static final Pattern LINE = Pattern.compile("^\\[(Dungeon|Rift Passage)] (\\S+) has been eliminated\\.$");

    private Elimination() {}

    /** The eliminated player's name of an elimination line (colours removed), or null for any other line. */
    public static String who(String clean) {
        if (clean == null) return null;
        Matcher m = LINE.matcher(clean.trim());
        return m.matches() ? m.group(2) : null;
    }

    /** Whether the line is the elimination of {@code me}. */
    public static boolean isOf(String clean, String me) {
        return me != null && me.equals(who(clean));
    }
}
