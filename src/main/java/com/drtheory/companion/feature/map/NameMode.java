package com.drtheory.companion.feature.map;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The minimap's "Player names" setting: no names, names while the Tab key (the player's own player-list bind) is held, or
 * always. A party member's name shows whenever the setting is not off, Tab or not. Pure.
 */
public enum NameMode {
    OFF("off"),
    TAB("tab"),
    ALWAYS("always");

    /** At most this many names are drawn at once (party members first, then the nearest). */
    public static final int MAX_NAMES = 15;

    private final String id;

    NameMode(String id) {
        this.id = id;
    }

    /** The stored text; anything unknown is {@link #TAB}, the default. */
    public static NameMode parse(String s) {
        if (s != null) for (NameMode m : values()) if (m.id.equalsIgnoreCase(s.trim())) return m;
        return TAB;
    }

    public String id() {
        return id;
    }

    /** The label of the Settings row. */
    public String label() {
        return switch (this) {
            case OFF -> "Off";
            case TAB -> "While Tab held";
            case ALWAYS -> "Always";
        };
    }

    public NameMode next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public NameMode previous() {
        return values()[(ordinal() + values().length - 1) % values().length];
    }

    /** Whether a player's name is drawn: party members whenever the mode is on, everyone else per the mode. */
    public boolean shows(boolean tabHeld, boolean party) {
        return switch (this) {
            case OFF -> false;
            case TAB -> tabHeld || party;
            case ALWAYS -> true;
        };
    }

    /** A player the minimap could name: {@code dist} in blocks from the local player. */
    public record Cand(String name, double dist, boolean party) {}

    /** The names to draw: party members first, then the nearest others, {@code max} in all, in that priority order. */
    public List<Cand> pick(List<Cand> all, boolean tabHeld, int max) {
        List<Cand> out = new ArrayList<>();
        for (Cand c : all) if (shows(tabHeld, c.party())) out.add(c);
        out.sort(Comparator.comparing((Cand c) -> !c.party()).thenComparingDouble(Cand::dist));
        return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
    }
}
