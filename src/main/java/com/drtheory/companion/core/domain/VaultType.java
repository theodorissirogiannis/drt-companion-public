package com.drtheory.companion.core.domain;

/** The kind of a vault, from the colour of the "The key unlocks a nearby vault" line. */
public enum VaultType {
    FOOD,
    NORMAL,
    ELITE,
    UNKNOWN;

    /** The type a legacy colour code stands for: a food vault is green, a normal one white, an elite one purple. */
    public static VaultType fromColourCode(char code) {
        return switch (code) {
            case 'a' -> FOOD;
            case 'f' -> NORMAL;
            case 'd', '5' -> ELITE;
            default -> UNKNOWN;
        };
    }
}
