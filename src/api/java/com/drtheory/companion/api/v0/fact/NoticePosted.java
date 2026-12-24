package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/**
 * The core has a short notice for the player (a guard notice, the newer-config warning, a module's health issue): the
 * notifications module shows it as a toast. A module posts its own notices with a {@link NamedFact}
 * ({@code drtcompanion:<module>/notice}, values {@code text} and {@code tone}); the notifications module reads the ones it
 * knows by id.
 *
 * @param text the notice, may hold section-sign colour codes
 * @param tone how loud it is
 */
public record NoticePosted(String text, Tone tone) implements Fact {
    public static final Id ID = Id.of("core", "notice");
    public static final int VERSION = 1;

    /** How the toast is coloured. */
    public enum Tone {
        INFO,
        WARN,
        ERROR,
        /** A reward (a mythic proc): gold, with a glow. */
        GOLD
    }

    @Override
    public Id id() {
        return ID;
    }

    @Override
    public int version() {
        return VERSION;
    }
}
