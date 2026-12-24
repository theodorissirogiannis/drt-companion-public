package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.DataPalettes;
import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.core.id.Id;

/** The hud module's colour tokens ({@code drtcompanion:hud/<name>}): the colours its HUD elements share. */
public final class HudTokens {

    private static final Id OWNER = Id.parse("drtcompanion:hud");

    /** Legacy grey (the section 7 colour) of HUD labels. */
    public static final ColourToken GREY_TEXT = ColourToken.of(OWNER, "grey_text", 0xFFAAAAAA, ThemeRole.TEXT_DIM);

    /** Health bar light shades (high, low): the fixed health palette, a theme never tints a health bar. */
    public static final ColourToken HP_GREEN = DataPalettes.HEALTH_FULL;

    public static final ColourToken HP_RED = DataPalettes.HEALTH_LOW;

    /** Bar light, middle health. */
    public static final ColourToken BAR_YELLOW = ColourToken.fixed(OWNER, "bar_yellow", 0xFFEAB308);

    /** The panel colour head headhunter. */
    public static final ColourToken HEAD_HEADHUNTER = ColourToken.fixed(OWNER, "head_headhunter", 0xFF5EEAD4);

    /** The panel colour head hot zone. */
    public static final ColourToken HEAD_HOT_ZONE = ColourToken.fixed(OWNER, "head_hot_zone", 0xFFFB923C);

    /** The panel colour head dungeon. */
    public static final ColourToken HEAD_DUNGEON = ColourToken.fixed(OWNER, "head_dungeon", 0xFFC084FC);

    /** The panel colour head rift tear. */
    public static final ColourToken HEAD_RIFT_TEAR = ColourToken.fixed(OWNER, "head_rift_tear", 0xFFA78BFA);

    /** The panel colour head tierlock. */
    public static final ColourToken HEAD_TIERLOCK = ColourToken.fixed(OWNER, "head_tierlock", 0xFF67E8F9);

    /** The panel colour head quest. */
    public static final ColourToken HEAD_QUEST = ColourToken.fixed(OWNER, "head_quest", 0xFFFDE68A);

    /** The panel colour head refinery. */
    public static final ColourToken HEAD_REFINERY = ColourToken.fixed(OWNER, "head_refinery", 0xFFFDBA74);

    /** The panel colour head default. */
    public static final ColourToken HEAD_DEFAULT = ColourToken.fixed(OWNER, "head_default", 0xFF93C5FD);

    /** The panel colour party unknown light. */
    public static final ColourToken PARTY_UNKNOWN_LIGHT =
            ColourToken.of(OWNER, "party_unknown_light", 0xFF888888, ThemeRole.TEXT_DIM);

    /** The panel colour party unknown dark. */
    public static final ColourToken PARTY_UNKNOWN_DARK =
            ColourToken.of(OWNER, "party_unknown_dark", 0xFF555555, ThemeRole.TEXT_FAINT);

    /** The backing of a nameplate card's head line. */
    public static final ColourToken PLATE_HEAD_BACK =
            ColourToken.of(OWNER, "plate_head_back", 0x80101318, ThemeRole.BG);

    /** The backing of a nameplate card's health bar. */
    public static final ColourToken PLATE_BAR_BACK =
            ColourToken.of(OWNER, "plate_bar_back", 0x90151821, ThemeRole.PANE);

    /** The darker half of the mini quest progress bar. */
    public static final ColourToken QUEST_BAR_DARK =
            ColourToken.of(OWNER, "quest_bar_dark", 0xFF15803D, ThemeRole.SUCCESS);

    /** Bar shade, high health. */
    public static final ColourToken BAR_GREEN_DARK = ColourToken.fixed(OWNER, "bar_green_dark", 0xFF16A34A);

    /** Bar shade, middle health. */
    public static final ColourToken BAR_YELLOW_DARK = ColourToken.fixed(OWNER, "bar_yellow_dark", 0xFFCA8A04);

    /** Highlight gold (the webapp tier glow of tier 5). */
    public static final ColourToken HIGHLIGHT_GOLD =
            ColourToken.of(OWNER, "highlight_gold", 0xFFFFC233, ThemeRole.WARNING);

    /** Legacy red (the section c colour) of HUD values. */
    public static final ColourToken TEXT_RED = ColourToken.of(OWNER, "text_red", 0xFFFF5555, ThemeRole.DANGER);

    /** Hunger bar light, bar shade. */
    public static final ColourToken AMBER_DARK = ColourToken.of(OWNER, "amber_dark", 0xFFD97706, ThemeRole.WARNING);

    /** Mount HP bar: dark lower half, light upper half (translucent like every frame fill). */
    public static final ColourToken MOUNT_BAR_DARK = ColourToken.fixed(OWNER, "mount_bar_dark", 0xA092400E);

    public static final ColourToken MOUNT_BAR_LIGHT = ColourToken.fixed(OWNER, "mount_bar_light", 0xA0D97706);

    /** Action bar slot border (a translucent black) and the light edge along a slot's top. */
    public static final ColourToken SLOT_BORDER = ColourToken.fixed(OWNER, "slot_border", 0x90000000);

    public static final ColourToken SLOT_EDGE = ColourToken.of(OWNER, "slot_edge", 0x40FFFFFF, ThemeRole.EDGE);

    /** Profession bar (held pickaxe or rod): dark lower half, light upper half. */
    public static final ColourToken PROF_BAR_DARK = ColourToken.fixed(OWNER, "prof_bar_dark", 0xFF0369A1);

    public static final ColourToken PROF_BAR_LIGHT = ColourToken.fixed(OWNER, "prof_bar_light", 0xFF0EA5E9);

    /** Player XP bar: dark lower half, light upper half. */
    public static final ColourToken XP_BAR_DARK = ColourToken.fixed(OWNER, "xp_bar_dark", 0xFF6D28D9);

    public static final ColourToken XP_BAR_LIGHT = ColourToken.fixed(OWNER, "xp_bar_light", 0xFF8B5CF6);

    /** Level badge left of the XP bar. */
    public static final ColourToken XP_BADGE = ColourToken.fixed(OWNER, "xp_badge", 0x903B2A0A);

    /** Beacon and bakery buff rows. */
    public static final ColourToken BEACON_BAR = ColourToken.fixed(OWNER, "beacon_bar", 0xFF06B6D4);

    public static final ColourToken BAKERY_BAR = ColourToken.fixed(OWNER, "bakery_bar", 0xFFF97316);

    /** Saturation line on top of the hunger bar. */
    public static final ColourToken SATURATION = ColourToken.fixed(OWNER, "saturation", 0xFFFDE047);

    /** Energy and mana crescents around the crosshair: filled energy, filled mana, empty part. */
    public static final ColourToken RING_ENERGY = ColourToken.of(OWNER, "ring_energy", 0xFF4ADE80, ThemeRole.ON);

    public static final ColourToken RING_MANA = ColourToken.fixed(OWNER, "ring_mana", 0xFF60A5FA);

    public static final ColourToken RING_EMPTY = ColourToken.of(OWNER, "ring_empty", 0xFF7F1D1D, ThemeRole.DANGER);

    /** Durability pop: the dark red wash behind the item (its alpha fades with the pop). */
    public static final ColourToken DURABILITY_WASH = ColourToken.fixed(OWNER, "durability_wash", 0xFF2A0A0A);

    /** Ability timer bars: the two caster colours (the others are the shared red, amber and green). */
    public static final ColourToken ABILITY_BLUE = ColourToken.fixed(OWNER, "ability_blue", 0xFF60A5FA);

    public static final ColourToken ABILITY_PURPLE = ColourToken.fixed(OWNER, "ability_purple", 0xFFA855F7);

    /** Quest progress bar. */
    public static final ColourToken PROGRESS_BLUE =
            ColourToken.of(OWNER, "progress_blue", 0xFF4F6BFF, ThemeRole.ACCENT);

    /** HUD panel background. */
    public static final ColourToken PANEL = ColourToken.of(OWNER, "panel", 0x70101318, ThemeRole.BG);

    /** Light HUD panel background. */
    public static final ColourToken PANEL_LIGHT = ColourToken.of(OWNER, "panel_light", 0x60101318, ThemeRole.BG);

    /** Thin bar track. */
    public static final ColourToken TRACK = ColourToken.of(OWNER, "track", 0x80151821, ThemeRole.PANE);

    /** Bar background. */
    public static final ColourToken BAR_BACK = ColourToken.of(OWNER, "bar_back", 0x60151821, ThemeRole.PANE);

    private HudTokens() {}
}
