package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.io.Lang;

/**
 * When a movable HUD element is drawn: Always, Only chat (while the chat is open) or Preview (always, filled with sample data so its
 * layout and position can be checked without the real event). Stored as a small int under the element's {@code chatOnly} key (0 / 1 / 2,
 * so a saved "chat only" stays chat only). Pure.
 */
public enum HudVisibility {
    ALWAYS,
    CHAT,
    PREVIEW;

    /** The mode's name (lang key {@code drtcompanion.hud.visibility.<mode>}: always, chat, preview). */
    public String label() {
        return Lang.get("drtcompanion.hud.visibility." + name().toLowerCase(java.util.Locale.ROOT));
    }

    /** The stored int as a mode; anything unknown is Always. */
    public static HudVisibility of(int stored) {
        return stored == 1 ? CHAT : stored == 2 ? PREVIEW : ALWAYS;
    }

    public int stored() {
        return ordinal();
    }

    /** The mode after this one (Always → Only chat → Preview → Always). */
    public HudVisibility next() {
        return values()[(ordinal() + 1) % values().length];
    }

    /** The mode before this one. */
    public HudVisibility previous() {
        return values()[(ordinal() + values().length - 1) % values().length];
    }

    /** Whether the element draws now: Only chat needs the chat (or the HUD editor) open. */
    public boolean shown(boolean chatOpen, boolean editing) {
        return this != CHAT || chatOpen || editing;
    }

    /** Whether the element draws its sample data instead of the real one. */
    public boolean sample() {
        return this == PREVIEW;
    }
}
