package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;
import org.jspecify.annotations.Nullable;

/**
 * A line the ability timers act on: the player's own ability activated / worn off, or an ability on cooldown. Version 2 adds
 * the parsed {@code ability} (the class ability's name as "Death's Grasp", null for an artifact or an unknown name) and the
 * {@code kind} of line; {@code clean} and {@code player} are as in version 1, and {@link #AbilityUsed(String, String)} leaves
 * the new fields unset (null) for code that builds the fact from the two.
 */
public record AbilityUsed(
        String clean,
        String player,
        @Nullable String ability,
        @Nullable Kind kind) implements Fact {
    public static final Id ID = Id.of("ability", "used");
    public static final int VERSION = 2;

    /** What the line says. */
    public enum Kind {
        ACTIVATED,
        WORN_OFF,
        COOLDOWN
    }

    /** A line whose ability and kind are not parsed. */
    public AbilityUsed(String clean, String player) {
        this(clean, player, null, null);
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
