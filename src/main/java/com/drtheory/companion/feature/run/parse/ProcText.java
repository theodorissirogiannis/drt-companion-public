package com.drtheory.companion.feature.run.parse;

import com.drtheory.companion.core.domain.ProcKind;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads DR's proc lines ("Your Item Find resulted in a drop.", "Your Gem Find resulted in gems.", "Your Key Find resulted
 * in a vault key.", "&lt;Player&gt;'s Global Loot Buff resulted in a drop.") into a kind, for the sounds and the choice of
 * where the line goes.
 */
public final class ProcText {

    /** A proc line: the source the line names and what came of it. */
    public record Proc(ProcKind kind, String source, String result) {}

    private static final Pattern OWN = Pattern.compile("^Your (.+?) resulted in (?:an? )?(.+?)\\.$");
    private static final Pattern BUFF =
            Pattern.compile("^(.+?)'s ((?:Global )?Loot Buff) resulted in (?:an? )?(.+?)\\.$");

    private ProcText() {}

    /** The proc a clean (colour-free) system line is, or empty. */
    public static Optional<Proc> read(String clean) {
        if (clean == null) return Optional.empty();
        String s = clean.trim();
        Matcher m = OWN.matcher(s);
        if (m.matches()) return Optional.of(new Proc(ProcKind.ofSource(m.group(1)), m.group(1), m.group(2)));
        m = BUFF.matcher(s);
        if (m.matches()) return Optional.of(new Proc(ProcKind.LOOT_BUFF, m.group(2), m.group(3)));
        return Optional.empty();
    }
}
