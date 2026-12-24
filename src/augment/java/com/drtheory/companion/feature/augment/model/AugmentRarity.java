package com.drtheory.companion.feature.augment.model;

import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.ui.Theme;

/** The augment rarities (pure): index 0 is "no rarity", 1..6 are Common to Mythic ({@link Rarity#values()} in order). */
public final class AugmentRarity {

    private static final String[] NAME = new String[7], CODE = new String[7];
    private static final int[] COLOUR = new int[7];

    static {
        NAME[0] = "—";
        CODE[0] = "§8";
        COLOUR[0] = 0xFF555555;
        for (int i = 1; i <= 6; i++) {
            Rarity r = Rarity.values()[i - 1];
            NAME[i] = r.display();
            CODE[i] = "§" + r.code();
            COLOUR[i] = 0xFF000000 | Theme.rarity(r);
        }
    }

    private AugmentRarity() {}

    /** The display name of rarity {@code i} (0..6). */
    public static String name(int i) {
        return NAME[i];
    }

    /** The colour-code prefix of rarity {@code i}. */
    public static String code(int i) {
        return CODE[i];
    }

    /** The ARGB colour of rarity {@code i}. */
    public static int colour(int i) {
        return COLOUR[i];
    }

    /** A stored rarity clamped into 0..6. */
    public static int clamp(int v) {
        return Math.max(0, Math.min(6, v));
    }
}
