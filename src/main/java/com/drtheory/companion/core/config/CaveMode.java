package com.drtheory.companion.core.config;

import com.drtheory.companion.core.domain.world.MapWorld;
import java.util.Locale;

/**
 * The "Map caves" setting: when underground layers (caves and height bands) are scanned. AUTO = while the player is
 * underground or in Avalon City, ALWAYS = for every chunk scanned, NEVER = not at all. Pure.
 */
public enum CaveMode {
    AUTO,
    ALWAYS,
    NEVER;

    /** Parses the stored text ("auto" / "always" / "never", any case); anything else is AUTO. */
    public static CaveMode parse(String s) {
        if (s != null) for (CaveMode m : values()) if (m.name().equalsIgnoreCase(s.trim())) return m;
        return AUTO;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public CaveMode next() {
        return values()[(ordinal() + 1) % values().length];
    }

    /** Whether underground layers are scanned right now. */
    public boolean scanUnderground(boolean playerUnderground, String world) {
        return switch (this) {
            case ALWAYS -> true;
            case NEVER -> false;
            case AUTO -> playerUnderground || MapWorld.isInterior(world);
        };
    }
}
