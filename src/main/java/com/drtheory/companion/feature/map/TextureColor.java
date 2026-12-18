package com.drtheory.companion.feature.map;

/** Pure colour helpers for turning a block texture into one map colour (0xRRGGBB ints, ARGB pixel arrays). */
public final class TextureColor {

    /**
     * Alpha-weighted average of a texture's pixels: each pixel counts with weight alpha / 255, so transparent holes
     * (leaves, glass, flowers) don't drag the colour toward black. Returns -1 when nothing is visible.
     */
    public static int average(int[] argb) {
        double r = 0, g = 0, b = 0, w = 0;
        for (int p : argb) {
            double a = (p >>> 24) / 255.0;
            if (a <= 0) continue;
            r += ((p >> 16) & 0xFF) * a;
            g += ((p >> 8) & 0xFF) * a;
            b += (p & 0xFF) * a;
            w += a;
        }
        if (w <= 0) return -1;
        return (Math.round((float) (r / w)) << 16) | (Math.round((float) (g / w)) << 8) | Math.round((float) (b / w));
    }

    /** Per-channel multiply of a colour by a tint (what the game does for grass, leaves, water): 0xFFFFFF = unchanged. */
    public static int multiply(int rgb, int tint) {
        int r = ((rgb >> 16) & 0xFF) * ((tint >> 16) & 0xFF) / 255;
        int g = ((rgb >> 8) & 0xFF) * ((tint >> 8) & 0xFF) / 255;
        int b = (rgb & 0xFF) * (tint & 0xFF) / 255;
        return (r << 16) | (g << 8) | b;
    }

    private TextureColor() {}
}
