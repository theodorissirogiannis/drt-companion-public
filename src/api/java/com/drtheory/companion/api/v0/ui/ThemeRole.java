package com.drtheory.companion.api.v0.ui;

import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The roles a theme colours: a colour token belongs to one role and takes the theme's value for it. A theme file names a
 * role by {@link #key()}. Experimental (API v0).
 */
public enum ThemeRole {
    /** Panel background. */
    BG,
    /** Popup and menu background. */
    BG_POPUP,
    /** Sub-panel background. */
    PANE,
    /** Input field and checkbox well. */
    FIELD,
    /** A row's or chip's fill. */
    ROW,
    /** Edges, frames and rules. */
    EDGE,
    /** Body text and bright values. */
    TEXT,
    /** Labels and secondary text. */
    TEXT_DIM,
    /** Faint text and section titles. */
    TEXT_FAINT,
    /** The accent: selection edges, focus frames, highlights. */
    ACCENT,
    /** Text drawn on an accent fill. */
    ACCENT_TEXT,
    /** On / done. */
    ON,
    /** Off, and the idle frame of a control. */
    OFF,
    /** Good: buffs, full bars. */
    SUCCESS,
    /** Warning amber. */
    WARNING,
    /** Danger: debuffs, low bars, errors. */
    DANGER,
    /** A hovered row's wash (a theme that leaves it out gets {@link #TEXT} at a low alpha). */
    HOVER,
    /** A selected row's wash (a theme that leaves it out gets {@link #ACCENT} at a low alpha). */
    SELECTED;

    /** The name in a theme file: lower case with underscores ({@code bg_popup}). */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The role named {@code key} in a theme file, or null. */
    public static @Nullable ThemeRole ofKey(String key) {
        for (ThemeRole r : values()) if (r.key().equals(key)) return r;
        return null;
    }
}
