package com.drtheory.companion.feature.map.atlas;

import java.util.Locale;

/**
 * A region's alignment under the owner's webapp naming: the atlas files say SAFE / WILD / CHAOTIC, the webapp (and so the map) says
 * Lawful / Wilderness / Chaotic, plus Warzone (none in the data yet; the switch stays). Colours are the webapp's. Pure.
 */
public enum Alignment {
    LAWFUL("Lawful", "SAFE", 0x84CC16),
    WILDERNESS("Wilderness", "WILD", 0xFACC15),
    CHAOTIC("Chaotic", "CHAOTIC", 0xEF4444),
    WARZONE("Warzone", "WARZONE", 0x991B1B);

    public final String label;
    /** The atlas files' word for it. */
    public final String atlas;

    public final int rgb;

    Alignment(String label, String atlas, int rgb) {
        this.label = label;
        this.atlas = atlas;
        this.rgb = rgb;
    }

    /** The alignment of an atlas word ("SAFE", "wild", "Lawful" ...), or null when it is none of them. */
    public static Alignment of(String word) {
        if (word == null) return null;
        String w = word.strip().toUpperCase(Locale.ROOT);
        for (Alignment a : values())
            if (a.atlas.equals(w) || a.label.toUpperCase(Locale.ROOT).equals(w)) return a;
        return null;
    }

    /**
     * The alignment of DR's region tab zone icon ({@code align_safe / wild / lawless / chaotic / war}: "safe", "wild", "lawless", "chaotic",
     * "war"), or null. "lawless" has no alignment of its own in the webapp's four.
     */
    public static Alignment ofZoneIcon(String zone) {
        if (zone == null) return null;
        return switch (zone) {
            case "safe" -> LAWFUL;
            case "wild" -> WILDERNESS;
            case "chaotic" -> CHAOTIC;
            case "war" -> WARZONE;
            default -> null;
        };
    }

    /** The label of an atlas word, or the word as it is when unknown. */
    public static String label(String word) {
        Alignment a = of(word);
        return a != null ? a.label : word;
    }
}
