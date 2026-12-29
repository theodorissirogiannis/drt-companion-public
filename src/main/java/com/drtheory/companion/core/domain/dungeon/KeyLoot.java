package com.drtheory.companion.core.domain.dungeon;

import com.drtheory.companion.core.domain.DungeonTiers;
import java.time.LocalDate;
import java.util.List;

/** What a dungeon key's loot multiplier is worth: the modifiers' sum and the Transcendent Orbs it should give (pure). */
public final class KeyLoot {

    /** Keys obtained from this date give the full constant per unit of multiplier (see {@link #expectedTransOrbs}). */
    public static final LocalDate FULL_RATE_FROM = LocalDate.of(2026, 12, 27);

    /** The Transcendent Orbs per unit of multiplier above 1, by dungeon tier 1-5, for keys before {@link #FULL_RATE_FROM}. */
    private static final double[] OLD_RATE = {0, 0.5, 0.5, 0.33, 0.2, 0.13};

    /** The same for keys from {@link #FULL_RATE_FROM}. */
    private static final double NEW_RATE = 1.0;

    /** The multiplier is capped here when counting orbs: only the first doubling counts. */
    private static final double MAX_EXCESS = 1;

    private KeyLoot() {}

    /** The loot multiplier of a set of modifier stacks: 1 plus the sum of each stack's {@code loot}. */
    public static double multiplier(List<DungeonModifiers.Modifier> stacks) {
        double m = 1;
        for (DungeonModifiers.Modifier s : stacks) m += s.loot();
        return m;
    }

    /** The Transcendent Orbs a key of {@code baseMultiplier} should give; 0 for an unknown dungeon. */
    public static double expectedTransOrbs(String dungeon, double baseMultiplier, LocalDate keyDate) {
        int tier = DungeonTiers.of(dungeon);
        if (tier == 0) return 0;
        double rate = keyDate != null && !keyDate.isBefore(FULL_RATE_FROM) ? NEW_RATE : OLD_RATE[tier];
        return rate * Math.min(Math.max(baseMultiplier - 1, 0), MAX_EXCESS);
    }
}
