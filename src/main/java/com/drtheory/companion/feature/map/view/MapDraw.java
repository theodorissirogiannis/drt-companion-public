package com.drtheory.companion.feature.map.view;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Small drawing helpers shared by the map overlays and the minimap: hollow rectangles, thick lines on the axes, direction arrows. */
public final class MapDraw {

    /** A 1-px hollow rectangle. */
    public static void frame(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y0 + 1, argb);
        g.fill(x0, y1 - 1, x1, y1, argb);
        g.fill(x0, y0, x0 + 1, y1, argb);
        g.fill(x1 - 1, y0, x1, y1, argb);
    }

    /** A filled dot of {@code r} px around (cx, cy) with a dark outline. */
    public static void dot(GuiGraphicsExtractor g, int cx, int cy, int r, int argb) {
        g.fill(cx - r - 1, cy - r - 1, cx + r + 2, cy + r + 2, 0xFF000000);
        g.fill(cx - r, cy - r, cx + r + 1, cy + r + 1, argb);
    }

    /** A triangle pointing along (dx, dy) with its tip {@code r} px from (cx, cy). */
    public static void arrow(GuiGraphicsExtractor g, double cx, double cy, double dx, double dy, double r, int argb) {
        double px = -dy, py = dx; // perpendicular
        fillTriangle(
                g,
                cx + dx * r,
                cy + dy * r,
                cx - dx * r * 0.7 + px * r * 0.75,
                cy - dy * r * 0.7 + py * r * 0.75,
                cx - dx * r * 0.7 - px * r * 0.75,
                cy - dy * r * 0.7 - py * r * 0.75,
                argb);
    }

    /** Scanline-filled triangle: one horizontal span per pixel row. */
    public static void fillTriangle(
            GuiGraphicsExtractor g, double x0, double y0, double x1, double y1, double x2, double y2, int argb) {
        int top = (int) Math.floor(Math.min(y0, Math.min(y1, y2))),
                bottom = (int) Math.ceil(Math.max(y0, Math.max(y1, y2)));
        double[] xs = {x0, x1, x2}, ys = {y0, y1, y2};
        for (int y = top; y < bottom; y++) {
            double cy = y + 0.5, lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
            for (int e = 0; e < 3; e++) {
                int a = e, b = (e + 1) % 3;
                if ((ys[a] <= cy) == (ys[b] <= cy)) continue;
                double x = xs[a] + (cy - ys[a]) / (ys[b] - ys[a]) * (xs[b] - xs[a]);
                lo = Math.min(lo, x);
                hi = Math.max(hi, x);
            }
            if (lo <= hi)
                g.fill((int) Math.round(lo), y, Math.max((int) Math.round(hi), (int) Math.round(lo) + 1), y + 1, argb);
        }
    }

    /** "2 min 10 s", "45 s", "1 h 5 min" for a duration in ms. */
    public static String duration(long ms) {
        long s = Math.max(0, ms / 1000);
        if (s < 60) return s + " s";
        if (s < 3600) return s / 60 + " min" + (s % 60 == 0 ? "" : " " + s % 60 + " s");
        return s / 3600 + " h" + (s % 3600 / 60 == 0 ? "" : " " + s % 3600 / 60 + " min");
    }

    private MapDraw() {}
}
