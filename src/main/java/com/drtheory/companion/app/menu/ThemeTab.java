package com.drtheory.companion.app.menu;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.theme.ThemeDef;
import com.drtheory.companion.core.theme.ThemeEngine;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** The Theme tab without drawing: the cards of each group and their grid, the hue slider and the accent's hex text. */
final class ThemeTab {

    /** A theme card's size and the gap between cards. */
    static final int CARD_W = 100, CARD_H = 34, GAP = 4;

    /** The left and right margin of the cards inside the list. */
    static final int MARGIN_L = 10, MARGIN_R = 16;

    /** The saturation and value of a slider hue. */
    private static final double SATURATION = 0.72, VALUE = 0.98;

    private ThemeTab() {}

    /** The themes of a group (dark or light), in the catalogue's order. */
    static List<ThemeDef> group(boolean dark) {
        List<ThemeDef> out = new ArrayList<>();
        for (ThemeDef d : ThemeEngine.available()) if (d.dark() == dark) out.add(d);
        return out;
    }

    /** The theme {@code id} of the catalogue, or null. */
    static @Nullable ThemeDef find(@Nullable String id) {
        if (id == null) return null;
        for (ThemeDef d : ThemeEngine.available()) if (d.id().equals(id)) return d;
        return null;
    }

    /** How many cards fit in a row of a window {@code pw} wide. */
    static int columns(int pw) {
        int room = pw - MARGIN_L - MARGIN_R;
        return Math.max(1, (room + GAP) / (CARD_W + GAP));
    }

    /** The height of a group of {@code count} cards in a window {@code pw} wide. */
    static int cardsHeight(int count, int pw) {
        int rows = (count + columns(pw) - 1) / columns(pw);
        return Math.max(1, rows) * (CARD_H + GAP) + GAP;
    }

    /** The left edge of card {@code i} relative to the list's left edge, and its top relative to the row's top. */
    static int[] cardOrigin(int i, int pw) {
        int cols = columns(pw);
        return new int[] {MARGIN_L + (i % cols) * (CARD_W + GAP), GAP + (i / cols) * (CARD_H + GAP)};
    }

    /** The index of the card under ({@code rx}, {@code ry}) (relative to the row's left and top), or -1. */
    static int cardAt(int count, int pw, double rx, double ry) {
        for (int i = 0; i < count; i++) {
            int[] o = cardOrigin(i, pw);
            if (rx >= o[0] && rx < o[0] + CARD_W && ry >= o[1] && ry < o[1] + CARD_H) return i;
        }
        return -1;
    }

    /** Makes the theme {@code id} the active one (live: the setting's change listener redraws every token). */
    static void apply(String id) {
        CompanionConfig.update(Settings.THEME, id);
    }

    /** Sets the custom accent to the colour of {@code hue}. */
    static void applyHue(int hue) {
        CompanionConfig.update(Settings.THEME_ACCENT, hueHex(hue));
    }

    // ---- the accent: hue slider and hex text ----

    /** Whether {@code v} is {@code #RRGGBB}. */
    static boolean validHex(@Nullable String v) {
        return v != null && v.matches("#[0-9a-fA-F]{6}");
    }

    /** The RGB (no alpha) of a slider hue, 0 to 360. */
    static int hueRgb(int hue) {
        double h = Math.floorMod(hue, 360) / 60.0;
        double c = VALUE * SATURATION;
        double x = c * (1 - Math.abs(h % 2 - 1));
        double m = VALUE - c;
        double[] rgb = switch ((int) h) {
            case 0 -> new double[] {c, x, 0};
            case 1 -> new double[] {x, c, 0};
            case 2 -> new double[] {0, c, x};
            case 3 -> new double[] {0, x, c};
            case 4 -> new double[] {x, 0, c};
            default -> new double[] {c, 0, x};
        };
        int r = (int) Math.round((rgb[0] + m) * 255), g = (int) Math.round((rgb[1] + m) * 255);
        int b = (int) Math.round((rgb[2] + m) * 255);
        return r << 16 | g << 8 | b;
    }

    /** The hex text {@code #RRGGBB} of a slider hue. */
    static String hueHex(int hue) {
        return String.format(Locale.ROOT, "#%06X", hueRgb(hue));
    }

    /** The hue (0 to 359) of a colour {@code #RRGGBB}, or -1 when the text is not a colour. */
    static int hueOf(@Nullable String hex) {
        if (!validHex(hex)) return -1;
        int rgb = Integer.parseInt(hex.substring(1), 16);
        double r = (rgb >> 16 & 0xFF) / 255.0, g = (rgb >> 8 & 0xFF) / 255.0, b = (rgb & 0xFF) / 255.0;
        double max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        if (d == 0) return 0;
        double h = max == r ? ((g - b) / d) % 6 : max == g ? (b - r) / d + 2 : (r - g) / d + 4;
        return Math.floorMod((int) Math.round(h * 60), 360);
    }

    /** The hue under {@code mx} on a slider that starts at {@code left} and is {@code width} wide. */
    static int hueAt(double mx, int left, int width) {
        double f = Math.max(0, Math.min(1, (mx - left) / Math.max(1, width - 1)));
        return (int) Math.round(f * 359);
    }
}
