package com.drtheory.companion.core.domain.stats;

import org.jspecify.annotations.Nullable;

/** The three loot-chance stats Statistics tracks. */
public enum Find {
    ITEM("Item Find"),
    GEM("Gem Find"),
    KEY("Key Find");

    private final String label;

    Find(String label) {
        this.label = label;
    }

    /** The stat's name in the Profile menu ({@code Item Find}). */
    public String label() {
        return label;
    }

    /** The find a Profile stat name or an item lore name ({@code Item Find}, {@code ITEM FIND}) stands for, else null. */
    public static @Nullable Find ofName(String name) {
        for (Find f : values()) if (f.label.equalsIgnoreCase(name.strip())) return f;
        return null;
    }
}
