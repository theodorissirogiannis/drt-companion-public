package com.drtheory.companion.core.domain;

/**
 * A Dungeon Realms tier, T1 to T5, or {@link #NONE} for anything that has no tier (level 0, an unknown colour, a
 * number outside 1..5). The number is what the mod stores on disk.
 */
public enum Tier {
    NONE(0),
    T1(1),
    T2(2),
    T3(3),
    T4(4),
    T5(5);

    /** Tier colours in chat and on the HUD (RGB), indexed by number: DR's tier name colours (grey, white, green, aqua, light purple, yellow). */
    private static final int[] TEXT_RGB = {0xAAAAAA, 0xFFFFFF, 0x55FF55, 0x55FFFF, 0xFF55FF, 0xFFFF55};

    private final int number;

    Tier(int number) {
        this.number = number;
    }

    /** 0 for {@link #NONE}, else 1..5. */
    public int number() {
        return number;
    }

    /** The tier's chat / HUD colour (RGB); grey for {@link #NONE}. */
    public int textRgb() {
        return TEXT_RGB[number];
    }

    /** The tier with this number; {@link #NONE} for anything outside 1..5. */
    public static Tier of(int number) {
        return number >= 1 && number <= 5 ? values()[number] : NONE;
    }

    /** T1 is levels 1-20, T2 21-40, T3 41-60, T4 61-80, T5 81 and up; {@link #NONE} for level 0 or less. */
    public static Tier fromLevel(int level) {
        return level <= 0 ? NONE : of(Math.min(5, (level - 1) / 20 + 1));
    }

    /** The tier a legacy colour code stands for ({@code f a b d e}, also the dark variants), else {@link #NONE}. */
    public static Tier fromColourCode(char code) {
        return switch (Character.toLowerCase(code)) {
            case 'f' -> T1;
            case 'a', '2' -> T2;
            case 'b', '3' -> T3;
            case 'd', '5' -> T4;
            case 'e', '6' -> T5;
            default -> NONE;
        };
    }

    /** The tier a name colour (RGB, alpha ignored) stands for, else {@link #NONE}. */
    public static Tier fromRgb(int rgb) {
        return switch (rgb & 0xFFFFFF) {
            case 0xFFFFFF -> T1;
            case 0x55FF55, 0x00AA00 -> T2;
            case 0x55FFFF, 0x00AAAA -> T3;
            case 0xFF55FF, 0xAA00AA -> T4;
            case 0xFFFF55, 0xFFAA00 -> T5;
            default -> NONE;
        };
    }
}
