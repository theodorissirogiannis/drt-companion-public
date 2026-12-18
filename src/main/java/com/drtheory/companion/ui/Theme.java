package com.drtheory.companion.ui;

import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.Tier;

/** The mod's palette (ARGB): the colours the panels, menus and HUD share. */
public final class Theme {

    /** Panel background. */
    public static final int BG = 0xE00D1017;
    /** Popup and menu background (more opaque than {@link #BG}). */
    public static final int POPUP = 0xF00D1017;
    /** Input field and checkbox well. */
    public static final int FIELD = 0xFF0D1017;
    /** Sub-panel background. */
    public static final int PANE = 0xC0141923;
    /** The accent: selection edges, focus frames, highlights. */
    public static final int ACCENT = 0xFF38BDF8;
    /** A selected row's wash. */
    public static final int SEL = 0x6038BDF8;
    /** A hovered row's wash. */
    public static final int HOVER = 0x30FFFFFF;
    /** A hovered tab or button's wash. */
    public static final int HOVER_STRONG = 0x60FFFFFF;
    /** A selected or idle row's fill. */
    public static final int ROW = 0xFF1E293B;
    /** On / done. */
    public static final int ON = 0xFF4ADE80;
    /** Off, and the idle frame of a control. */
    public static final int OFF = 0xFF3A4150;
    /** Body text. */
    public static final int TEXT = 0xFFE5E7EB;
    /** Labels and hovered frames. */
    public static final int MUTED = 0xFF8B93A7;
    /** Bright values and titles. */
    public static final int VALUE = 0xFFF1F3F8;

    /** The glow of a tile that has no tier. */
    public static final int GLOW_NEUTRAL = 0x9CA3AF;

    /** Tier colours in chat and on the HUD, indexed by {@link Tier#number()}: DR's tier name colours (white, green, aqua, light purple, yellow). */
    private static final int[] TIER_TEXT = {0xAAAAAA, 0xFFFFFF, 0x55FF55, 0x55FFFF, 0xFF55FF, 0xFFFF55};
    /** The legacy colour codes of {@link #TIER_TEXT}. */
    private static final char[] TIER_CODE = {'7', 'f', 'a', 'b', 'd', 'e'};
    /** The webapp's tier swatch colours (TIER_CONFIG_COLORS) on the map's tier filters and region paint. */
    private static final int[] TIER_SWATCH = {0xA3A3A3, 0xA06540, 0x777777, 0xCED4DA, 0x33EBCB, 0xFFD700};
    /** The webapp's TIER_GLOW: the outline colour of mob, chest and ore icons. */
    private static final int[] TIER_GLOW = {GLOW_NEUTRAL, 0xD4896C, 0x3DF07A, 0x2BD4F5, 0xD957F5, 0xFFC233};
    /** Rarity colours, indexed by {@link Rarity#ordinal()} (rarity verified from the 26.3 lore styles). */
    private static final int[] RARITY = {0xAAAAAA, 0x55FF55, 0x55FFFF, 0xAA00AA, 0xFFFF55, 0xFFAA00, 0xAA0000};

    /** The tier's chat / HUD colour (RGB); grey for {@link Tier#NONE}. */
    public static int tierText(Tier tier) {
        return TIER_TEXT[tier.number()];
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
