package com.drtheory.companion.ui;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.core.id.Id;

/**
 * The core colour tokens ({@code drtcompanion:core/<name>}): UI colours the menus and panels share beyond the base palette. Each
 * names the {@link ThemeRole} whose colour it takes under a theme; the black, the scrims and the experience gold are fixed.
 */
public final class CoreTokens {

    private static final Id OWNER = Id.parse("drtcompanion:core");

    /** Opaque white: text on dark panels. */
    public static final ColourToken WHITE = ColourToken.of(OWNER, "white", 0xFFFFFFFF, ThemeRole.TEXT);

    /** Opaque black: outlines and the base of an opaque RGB mask. */
    public static final ColourToken BLACK = ColourToken.fixed(OWNER, "black", 0xFF000000);

    /** Danger red: debuffs, low bars, errors. */
    public static final ColourToken RED = ColourToken.of(OWNER, "red", 0xFFEF4444, ThemeRole.DANGER);

    /** Good green: buffs, full bars, done. */
    public static final ColourToken GREEN = ColourToken.of(OWNER, "green", 0xFF22C55E, ThemeRole.SUCCESS);

    /** Warning amber. */
    public static final ColourToken AMBER = ColourToken.of(OWNER, "amber", 0xFFF59E0B, ThemeRole.WARNING);

    /** Soft red: off state, crashed. */
    public static final ColourToken RED_SOFT = ColourToken.of(OWNER, "red_soft", 0xFFF87171, ThemeRole.DANGER);

    /** Dark red: the shade of a red bar. */
    public static final ColourToken RED_DARK = ColourToken.of(OWNER, "red_dark", 0xFFB91C1C, ThemeRole.DANGER);

    /** Strong red: a required checkbox. */
    public static final ColourToken RED_STRONG = ColourToken.of(OWNER, "red_strong", 0xFFDC2626, ThemeRole.DANGER);

    /** Idle tab and dropdown text. */
    public static final ColourToken TAB_TEXT = ColourToken.of(OWNER, "tab_text", 0xFFA0A8B8, ThemeRole.TEXT_DIM);

    /** Yellow: selection, quest title. */
    public static final ColourToken YELLOW = ColourToken.of(OWNER, "yellow", 0xFFFACC15, ThemeRole.WARNING);

    /** Slate grey: an untranslated mark. */
    public static final ColourToken SLATE = ColourToken.of(OWNER, "slate", 0xFF94A3B8, ThemeRole.TEXT_DIM);

    /** Dropdown edge. */
    public static final ColourToken SLATE_EDGE = ColourToken.of(OWNER, "slate_edge", 0xFF475569, ThemeRole.EDGE);

    /** Dropdown hovered row. */
    public static final ColourToken SLATE_HOVER = ColourToken.of(OWNER, "slate_hover", 0xFF334155, ThemeRole.HOVER);

    /** Dropdown selected row. */
    public static final ColourToken SLATE_SELECTED =
            ColourToken.of(OWNER, "slate_selected", 0xFF1E3A5F, ThemeRole.SELECTED);

    /** Button and chip fill. */
    public static final ColourToken CHIP = ColourToken.of(OWNER, "chip", 0xE0263040, ThemeRole.ROW);

    /** Idle tab fill (editor). */
    public static final ColourToken CHIP_IDLE = ColourToken.of(OWNER, "chip_idle", 0x40263040, ThemeRole.ROW);

    /** Idle tab fill. */
    public static final ColourToken TAB_IDLE = ColourToken.of(OWNER, "tab_idle", 0x40141923, ThemeRole.PANE);

    /** Black scrim, 50 percent. */
    public static final ColourToken SCRIM_50 = ColourToken.fixed(OWNER, "scrim_50", 0x80000000);

    /** Black scrim, 25 percent. */
    public static final ColourToken SCRIM_25 = ColourToken.fixed(OWNER, "scrim_25", 0x40000000);

    /** Black scrim, 19 percent. */
    public static final ColourToken SCRIM_19 = ColourToken.fixed(OWNER, "scrim_19", 0x30000000);

    /** Black scrim, 38 percent. */
    public static final ColourToken SCRIM_38 = ColourToken.fixed(OWNER, "scrim_38", 0x60000000);

    /** Black scrim, 75 percent. */
    public static final ColourToken SCRIM_75 = ColourToken.fixed(OWNER, "scrim_75", 0xC0000000);

    /** Panel background. */
    public static final ColourToken BG = ColourToken.of(OWNER, "bg", 0xE00D1017, ThemeRole.BG);

    /** Popup and menu background. */
    public static final ColourToken POPUP = ColourToken.of(OWNER, "popup", 0xF00D1017, ThemeRole.BG_POPUP);

    /** Input field and checkbox well. */
    public static final ColourToken FIELD = ColourToken.of(OWNER, "field", 0xFF0D1017, ThemeRole.FIELD);

    /** Sub-panel background. */
    public static final ColourToken PANE = ColourToken.of(OWNER, "pane", 0xC0141923, ThemeRole.PANE);

    /** Selection edges, focus frames, highlights. */
    public static final ColourToken ACCENT = ColourToken.of(OWNER, "accent", 0xFF38BDF8, ThemeRole.ACCENT);

    /** The text on an accent fill (the open tab). */
    public static final ColourToken ACCENT_TEXT =
            ColourToken.of(OWNER, "accent_text", FIELD.defaultArgb(), ThemeRole.ACCENT_TEXT);

    /** A selected row's wash. */
    public static final ColourToken SEL = ColourToken.of(OWNER, "sel", 0x6038BDF8, ThemeRole.SELECTED);

    /** A hovered row's wash. */
    public static final ColourToken HOVER = ColourToken.of(OWNER, "hover", 0x30FFFFFF, ThemeRole.HOVER);

    /** A hovered tab or button's wash. */
    public static final ColourToken HOVER_STRONG = ColourToken.of(OWNER, "hover_strong", 0x60FFFFFF, ThemeRole.HOVER);

    /** A selected or idle row's fill. */
    public static final ColourToken ROW = ColourToken.of(OWNER, "row", 0xFF1E293B, ThemeRole.ROW);

    /** On / done. */
    public static final ColourToken ON = ColourToken.of(OWNER, "on", 0xFF4ADE80, ThemeRole.ON);

    /** Off, and the idle frame of a control. */
    public static final ColourToken OFF = ColourToken.of(OWNER, "off", 0xFF3A4150, ThemeRole.OFF);

    /** Body text. */
    public static final ColourToken TEXT = ColourToken.of(OWNER, "text", 0xFFE5E7EB, ThemeRole.TEXT);

    /** Labels and hovered frames. */
    public static final ColourToken MUTED = ColourToken.of(OWNER, "muted", 0xFF8B93A7, ThemeRole.TEXT_DIM);

    /** Bright values and titles. */
    public static final ColourToken VALUE = ColourToken.of(OWNER, "value", 0xFFF1F3F8, ThemeRole.TEXT);

    /** Section titles and other faint text. */
    /** Labels at a small HUD scale. */
    public static final ColourToken LABEL_BOOST = ColourToken.of(OWNER, "label_boost", 0xFFC9D0DF, ThemeRole.TEXT);

    /** Section titles at a small HUD scale. */
    public static final ColourToken MUTED_BOOST = ColourToken.of(OWNER, "muted_boost", 0xFFA3ACC0, ThemeRole.TEXT_DIM);

    public static final ColourToken FAINT = ColourToken.of(OWNER, "faint", 0xFF5D6577, ThemeRole.TEXT_FAINT);

    /** Thin rule between panel sections. */
    public static final ColourToken DIVIDER = ColourToken.of(OWNER, "divider", 0x22FFFFFF, ThemeRole.EDGE);

    /** Combat estimates title. */
    public static final ColourToken COMBAT_GOLD = ColourToken.of(OWNER, "combat_gold", 0xFFD4A72C, ThemeRole.WARNING);

    /** Combat line, good. */
    public static final ColourToken COMBAT_GOOD = ColourToken.of(OWNER, "combat_good", 0xFF3FB950, ThemeRole.SUCCESS);

    /** Combat line, bad. */
    public static final ColourToken COMBAT_BAD = ColourToken.of(OWNER, "combat_bad", 0xFFDA3633, ThemeRole.DANGER);

    /** Combat line, neutral. */
    public static final ColourToken NEUTRAL_GREY =
            ColourToken.of(OWNER, "neutral_grey", 0xFFB0B6C2, ThemeRole.TEXT_DIM);

    /** Experience gold. */
    public static final ColourToken EXP_GOLD = ColourToken.fixed(OWNER, "exp_gold", 0xFFFFAA00);

    /** Dark HUD panel background. */
    public static final ColourToken HUD_PANEL_DARK = ColourToken.of(OWNER, "hud_panel_dark", 0xC0101318, ThemeRole.BG);

    /** Settings row description text. */
    public static final ColourToken DESC_TEXT = ColourToken.of(OWNER, "desc_text", 0xFF7C8596, ThemeRole.TEXT_DIM);

    /** The scroll thumb while hovered or dragged. */
    public static final ColourToken SCROLL_THUMB_HOT =
            ColourToken.of(OWNER, "scroll_thumb_hot", 0xB0FFFFFF, ThemeRole.HOVER);

    /** A hovered panel button. */
    public static final ColourToken CHIP_HOVER = ColourToken.of(OWNER, "chip_hover", 0xFF2B6CB0, ThemeRole.HOVER);

    /** The well of a read-only text field. */
    public static final ColourToken FIELD_DISABLED =
            ColourToken.of(OWNER, "field_disabled", 0xFF1A1D24, ThemeRole.FIELD);

    /** A hovered checkbox mark. */
    public static final ColourToken CHECK_HOVER = ColourToken.of(OWNER, "check_hover", 0xFFB0B8C8, ThemeRole.TEXT_DIM);

    /** The guild chat channel's colour (a per-channel identity colour). */
    public static final ColourToken CHAT_GUILD = ColourToken.fixed(OWNER, "chat_guild", 0xFF22D3EE);
    /** The party chat channel's colour. */
    public static final ColourToken CHAT_PARTY = ColourToken.fixed(OWNER, "chat_party", 0xFFE879F9);
    /** The private messages channel's colour. */
    public static final ColourToken CHAT_MESSAGES = ColourToken.fixed(OWNER, "chat_messages", 0xFF9CA3AF);

    /** The layout editor's help line. */
    public static final ColourToken LAYOUT_HINT = ColourToken.of(OWNER, "layout_hint", 0xFFB0B8C4, ThemeRole.TEXT_DIM);

    /** The layout editor's "only in chat" visibility button. */
    public static final ColourToken LAYOUT_CHAT_MODE = ColourToken.fixed(OWNER, "layout_chat_mode", 0xE0A16207);

    /** The layout editor's "preview" visibility button. */
    public static final ColourToken LAYOUT_PREVIEW_MODE = ColourToken.fixed(OWNER, "layout_preview_mode", 0xE07E22CE);

    private CoreTokens() {}
}
