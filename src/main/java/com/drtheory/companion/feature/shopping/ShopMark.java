package com.drtheory.companion.feature.shopping;

/**
 * The marks an item can carry (pure): Chaosed, Duplicated, Transmuted and Transcended (the "red mythic"). Read from the item's custom
 * data: {@code dr:item_flags} bit 16 and bit 8, {@code dr:transmuted} and {@code dr:mythic} 2.
 */
public enum ShopMark {
    CHAOSED("Chaosed", "C"),
    DUPLICATED("Duplicated", "D"),
    TRANSMUTED("Transmuted", "T"),
    TRANSCENDED("Transcended", "R");

    public final String label;
    /** One letter for the badge on a list row. */
    public final String badge;

    ShopMark(String label, String badge) {
        this.label = label;
        this.badge = badge;
    }

    public boolean on(ShopItem it) {
        return switch (this) {
            case CHAOSED -> it.chaotic();
            case DUPLICATED -> it.duplicated();
            case TRANSMUTED -> it.transmuted();
            case TRANSCENDED -> it.transcended();
        };
    }

    public boolean on(ShopRow r) {
        return switch (this) {
            case CHAOSED -> r.chaotic();
            case DUPLICATED -> r.duplicated();
            case TRANSMUTED -> r.transmuted();
            case TRANSCENDED -> r.transcended();
        };
    }

    /** The colour code of the badge. */
    public String colour() {
        return switch (this) {
            case CHAOSED -> "§5";
            case DUPLICATED -> "§9";
            case TRANSMUTED -> "§b";
            case TRANSCENDED -> "§c";
        };
    }
}
