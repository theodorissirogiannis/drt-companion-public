package com.drtheory.companion.feature.map.obs.routes;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.view.MapDraw;
import com.drtheory.companion.feature.map.view.MapOverlayView;
import com.drtheory.companion.ui.CoreTokens;
import java.util.List;
import net.minecraft.network.chat.Component;

/** Draws the saved routes on a map, through {@link MapOverlayView}: the full map and the minimap. */
final class RouteDraw {

    /** The colour of route {@code i}: the palette repeats. */
    private static final int[] PALETTE = {0xFFFACC15, 0xFF38BDF8, 0xFFF472B6, 0xFF4ADE80, 0xFFFB923C, 0xFFA78BFA};
    /** Segments shorter than this (px) get no arrow. */
    private static final double ARROW_MIN_PX = 28;
    /** A segment is stepped at most this many times (a very long one is clipped by the viewport anyway). */
    private static final int MAX_STEPS = 6000;

    static int colour(int i) {
        return PALETTE[Math.floorMod(i, PALETTE.length)];
    }

    /**
     * Draws every shown route: lines with an arrow in the middle of each long segment, a square at each point. The route at
     * {@code editing} (-1 for none) gets bigger squares with their numbers, as the full map's editor needs them.
     *
     * @param mini the minimap: thin lines, small squares, no numbers
     */
    static void draw(Painter g, MapOverlayView v, Routes routes, int editing, boolean mini) {
        List<Routes.View> all = routes.all();
        for (int i = 0; i < all.size(); i++) {
            Routes.View r = all.get(i);
            if (r.hidden() && i != editing) continue;
            drawRoute(g, v, r, MapTokens.data(colour(i)), i == editing, mini);
        }
    }

    private static void drawRoute(
            Painter g, MapOverlayView v, Routes.View r, ColourToken rgb, boolean edit, boolean mini) {
        List<Routes.Point> pts = r.points();
        int w = mini ? 1 : 2;
        for (int k = 1; k < pts.size(); k++) {
            double x0 = v.screenX(pts.get(k - 1).x() + 0.5),
                    y0 = v.screenY(pts.get(k - 1).z() + 0.5);
            double x1 = v.screenX(pts.get(k).x() + 0.5),
                    y1 = v.screenY(pts.get(k).z() + 0.5);
            if (!v.overlaps(Math.min(x0, x1) - 4, Math.min(y0, y1) - 4, Math.max(x0, x1) + 4, Math.max(y0, y1) + 4))
                continue;
            line(g, x0, y0, x1, y1, w, rgb);
            double len = Math.hypot(x1 - x0, y1 - y0);
            if (len >= ARROW_MIN_PX && !mini) {
                double mx = (x0 + x1) / 2, my = (y0 + y1) / 2;
                if (v.contains(mx, my)) MapDraw.arrow(g, mx, my, (x1 - x0) / len, (y1 - y0) / len, 4.5, MapTokens.INK);
                if (v.contains(mx, my)) MapDraw.arrow(g, mx, my, (x1 - x0) / len, (y1 - y0) / len, 3.5, rgb);
            } else if (len >= ARROW_MIN_PX && v.contains((x0 + x1) / 2, (y0 + y1) / 2)) {
                MapDraw.arrow(g, (x0 + x1) / 2, (y0 + y1) / 2, (x1 - x0) / len, (y1 - y0) / len, 2.5, rgb);
            }
        }
        int half = mini ? 1 : edit ? 3 : 2;
        for (int k = 0; k < pts.size(); k++) {
            int sx = (int) Math.round(v.screenX(pts.get(k).x() + 0.5)),
                    sy = (int) Math.round(v.screenY(pts.get(k).z() + 0.5));
            if (!v.overlaps(sx - half - 1, sy - half - 1, sx + half + 2, sy + half + 2)) continue;
            g.fill(sx - half - 1, sy - half - 1, 2 * half + 3, 2 * half + 3, MapTokens.INK);
            g.fill(sx - half, sy - half, 2 * half + 1, 2 * half + 1, k == 0 ? CoreTokens.WHITE : rgb);
            if (edit) g.text(Component.literal(Integer.toString(k + 1)), sx + half + 3, sy - 4, CoreTokens.WHITE, true);
        }
    }

    /** A line of {@code w} px, stepped along its longer axis; only the part inside the viewport is drawn. */
    static void line(Painter g, double x0, double y0, double x1, double y1, int w, ColourToken argb) {
        double dx = x1 - x0, dy = y1 - y0;
        int steps = (int) Math.min(MAX_STEPS, Math.ceil(Math.max(Math.abs(dx), Math.abs(dy))));
        if (steps == 0) {
            g.fill((int) x0, (int) y0, w, w, argb);
            return;
        }
        double sx = dx / steps, sy = dy / steps;
        int lastX = Integer.MIN_VALUE, lastY = Integer.MIN_VALUE;
        for (int i = 0; i <= steps; i++) {
            int x = (int) Math.round(x0 + sx * i), y = (int) Math.round(y0 + sy * i);
            if (x == lastX && y == lastY) continue;
            lastX = x;
            lastY = y;
            g.fill(x, y, w, w, argb);
        }
    }

    private RouteDraw() {}
}
