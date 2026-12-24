package com.drtheory.companion.ui;

import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.Tier;

/**
 * The data colours (RGB): tier, rarity and the item-find gold. They are game data, never themed. The UI palette is
 * {@link CoreTokens}.
 */
public final class Theme {

    /** The title colour of an Item Find proc whose drop has no known rarity. */
    public static final int ITEM_FIND_GOLD = 0xFFAA00;
    /** The glow of a tile that has no tier. */
    public static final int GLOW_NEUTRAL = 0x9CA3AF;

    /** The legacy colour codes of {@link Tier#textRgb()}. */
    private static final char[] TIER_CODE = {'7', 'f', 'a', 'b', 'd', 'e'};
    /** The webapp's tier swatch colours (TIER_CONFIG_COLORS) on the map's tier filters and region paint. */
    private static final int[] TIER_SWATCH = {0xA3A3A3, 0xA06540, 0x777777, 0xCED4DA, 0x33EBCB, 0xFFD700};
    /** The webapp's TIER_GLOW: the outline colour of mob, chest and ore icons. */
    private static final int[] TIER_GLOW = {GLOW_NEUTRAL, 0xD4896C, 0x3DF07A, 0x2BD4F5, 0xD957F5, 0xFFC233};
    /** Rarity colours, indexed by {@link Rarity#ordinal()} (rarity verified from the 26.3 lore styles). */
    private static final int[] RARITY = {0xAAAAAA, 0x55FF55, 0x55FFFF, 0xAA00AA, 0xFFFF55, 0xFFAA00, 0xAA0000};

    /** The tier's chat / HUD colour (RGB); grey for {@link Tier#NONE}. */
    public static int tierText(Tier tier) {
        return tier.textRgb();
    }

    /** The legacy colour code ({@code 'f'}, {@code 'a'} ...) of {@link #tierText}; {@code '7'} for {@link Tier#NONE}. */
    public static char tierCode(Tier tier) {
        return TIER_CODE[tier.number()];
    }

    /** The tier's swatch colour (RGB) on the map's filters and paint. */
    public static int tierSwatch(Tier tier) {
        return TIER_SWATCH[tier.number()];
    }

    /** The tier's icon outline colour (RGB); {@link #GLOW_NEUTRAL} for {@link Tier#NONE}. */
    public static int tierGlow(Tier tier) {
        return TIER_GLOW[tier.number()];
    }

    /** The rarity's colour (RGB); grey for null (an item without a known rarity). */
    public static int rarity(Rarity rarity) {
        return rarity == null ? RARITY[0] : RARITY[rarity.ordinal()];
    }

    private Theme() {}
}
