package com.drtheory.companion.core.domain;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * A boss's ability call in chat: "Harbinger of Chaos: Rampage!" (pure). The name of the line is matched with {@link Bosses#key}.
 *
 * @param boss the boss key ({@link Bosses#CHAOS} ...)
 * @param ability the ability as written, without the closing punctuation ("Rampage")
 */
public record BossCast(String boss, String ability) {

    private static final Pattern LINE = Pattern.compile("^([^:]{3,60}): (.{1,80})$");

    /** The cast a chat line (colour codes removed) says, or null when it is no boss's call. */
    public static @Nullable BossCast parse(@Nullable String clean) {
        if (clean == null) return null;
        Matcher m = LINE.matcher(clean.strip());
        if (!m.matches()) return null;
        String boss = Bosses.key(m.group(1));
        if (boss == null) return null;
        return new BossCast(boss, m.group(2).strip().replaceAll("[.!]+$", ""));
    }
}
