package com.drtheory.companion.feature.map.region;

import java.util.Locale;

/** A stable colour per (area, sub-region): the same names always give the same hue, in every session. Pure. */
public final class RegionColors {

    /** The grey of every "<Region> (general)" sub-region. */
    public static final int GENERAL_RGB = 0x9CA3AF;

    /** 0xRRGGBB for the names (sub-region may be null: the area's own colour). */
    public static int rgb(String area, String sub) {
        if (RegionGeneral.isGeneral(sub)) return GENERAL_RGB; // a region's generic sub-region is plain grey
        String k = (area == null ? "" : area.trim().toLowerCase(Locale.ROOT)) + "|"
                + (sub == null ? "" : sub.trim().toLowerCase(Locale.ROOT));
        int h = 0x811C9DC5;
        for (int i = 0; i < k.length(); i++) h = (h ^ k.charAt(i)) * 0x01000193; // FNV-1a
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        return hsv(((h & 0xFFFF) / 65536.0), 0.62 + ((h >>> 16) & 0xF) / 80.0, 0.92);
    }

    /** ARGB with the given alpha (0..255). */
    public static int argb(String area, String sub, int alpha) {
        return (alpha << 24) | rgb(area, sub);
    }

    static int hsv(double h, double s, double v) {
        double hh = (h - Math.floor(h)) * 6;
        int i = (int) hh;
        double f = hh - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
        double r, g, b;
        switch (i % 6) {
            case 0 -> {
                r = v;
                g = t;
                b = p;
            }
            case 1 -> {
                r = q;
                g = v;
                b = p;
            }
            case 2 -> {
                r = p;
                g = v;
                b = t;
            }
            case 3 -> {
                r = p;
                g = q;
                b = v;
            }
            case 4 -> {
                r = t;
                g = p;
                b = v;
            }
            default -> {
                r = v;
                g = p;
                b = q;
            }
        }
        return ((int) Math.round(r * 255) << 16) | ((int) Math.round(g * 255) << 8) | (int) Math.round(b * 255);
    }

    private RegionColors() {}
}
