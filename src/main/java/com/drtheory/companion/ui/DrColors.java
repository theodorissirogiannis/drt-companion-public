package com.drtheory.companion.ui;

/** Chat-text helpers for the tier and rarity bars; the colours themselves are {@link Theme}'s. */
public final class DrColors {

    /** "||" in colour, rest dark gray: e.g. bars(3, 'b') = §b|||§8|| */
    public static String bars(int filled, char code) {
        filled = Math.max(0, Math.min(5, filled));
        StringBuilder b = new StringBuilder("§").append(code);
        for (int i = 0; i < filled; i++) b.append('|');
        b.append("§8");
        for (int i = filled; i < 5; i++) b.append('|');
        return b.toString();
    }

    private DrColors() {}
}
