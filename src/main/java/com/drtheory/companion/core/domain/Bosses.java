package com.drtheory.companion.core.domain;

import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The T5 dungeon bosses by key (pure): the names DR gives them on a plate and in chat, matched by {@code contains} so level tags, titles
 * and colour prefixes do not matter, and never for their adds, which carry the boss's name in the possessive.
 */
public final class Bosses {
    public static final String CHAOS = "chaos", CARNAGE = "carnage", ATZEIL = "atzeil", WATCHER = "watcher";

    private Bosses() {}

    /** The boss key a chat or entity name belongs to, or null. */
    public static @Nullable String key(@Nullable String name) {
        if (name == null) return null;
        String n = name.toLowerCase(Locale.ROOT);
        // A boss's adds carry its name in the possessive ("Harbinger of Chaos's Bodyguard", "Atzeil's Reflection").
        if (n.contains("'s ") || n.contains("’s ")) return null;
        if (n.contains("harbinger of chaos")) return CHAOS;
        if (n.contains("harbinger of carnage")) return CARNAGE;
        if (n.contains("atzeil")) return ATZEIL;
        if (n.contains("void watcher")) return WATCHER;
        return null;
    }
}
