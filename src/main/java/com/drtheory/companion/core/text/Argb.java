package com.drtheory.companion.core.text;

/** ARGB colour arithmetic (pure). */
public final class Argb {

    /**
     * {@code argb} with its alpha channel scaled to {@code alpha} / 255 (0-255). {@code zeroIsOpaque} reads an alpha of 0 as 255, as the
     * game does for text colours.
     */
    public static int scale(int argb, int alpha, boolean zeroIsOpaque) {
        int a = argb >>> 24;
        if (a == 0 && zeroIsOpaque) a = 255;
        return ((a * alpha / 255) << 24) | (argb & 0xFFFFFF);
    }

    private Argb() {}
}
