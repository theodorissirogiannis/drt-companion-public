package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.feature.map.LabelLayout;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.atlas.AtlasData;
import com.drtheory.companion.feature.map.atlas.AtlasHit;
import com.drtheory.companion.feature.map.atlas.AtlasItem;
import com.drtheory.companion.feature.map.atlas.AtlasLabels;
import com.drtheory.companion.feature.map.atlas.AtlasLayer;
import com.drtheory.companion.feature.map.atlas.AtlasRaster;
import com.drtheory.companion.feature.map.atlas.AtlasTooltip;
import com.drtheory.companion.feature.map.region.api.RegionReadout;
import com.drtheory.companion.ui.CoreTokens;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

/**
 * The region outlines on the fullscreen map: Regions or Sub-Regions as the region button's mode
 * says ({@link MapAtlasState#mode}). Drawn under the icons and above the terrain: a faint
 * fill (the webapp's alpha 0.035), an outline (alpha 0.8 for regions, 0.43 for the rest; a sub-region in the webapp's colour, lime for
 * Lawful, else its highest tier's), the names of regions always and of sub-regions from
 * {@value AtlasLabels#NAMED_MIN_ZOOM} px per block (outlined text, a second line with the tiers and densities for a sub-region; a label
 * that touches a placed one is skipped). Sub-regions that
 * fail the tier / alignment filter are left out. Only shapes whose precomputed bounds touch the view are
 * processed; outlines are rasterised into few rectangles ({@link AtlasRaster}) with a per-frame budget.
 * <p>
 * Hover: the smallest shape under the mouse ({@link AtlasHit}) shows its tooltip; {@link #drawTooltip} runs after every icon
 * overlay, and the game keeps the first tooltip set in a frame, so an icon's tooltip beats a shape's. The region data is a
 * display layer only: nothing here feeds the region lookup.
 */
public final class MapAtlasOverlay {

    private static final int MAX_FILLS = 14000, MAX_BANDS = 80, HOVER_ALPHA = 0x26;
    private static final LabelLayout LAYOUT = new LabelLayout(2);
    private static final Pen PEN = new Pen();
    private static AtlasItem hover;

    private static final class Pen implements AtlasRaster.Sink {
        Painter g;
        ColourToken colour = CoreTokens.BLACK;
        int fills;

        public void rect(int x0, int y0, int x1, int y1) {
            MapDraw.rect(g, x0, y0, x1, y1, colour);
            fills++;
        }
    }

    /** The fullscreen map's regions: fills, outlines, labels, banners and the hover pick (its tooltip comes later). */
    public static void draw(Painter g, MapOverlayView v, boolean hoverOk) {
        hover = null;
        AtlasData d = ready(v);
        if (d == null) return;
        long t0 = Perf.start();
        try {
            draw0(g, v, d, hoverOk);
        } finally {
            Perf.end(MapPerfKeys.OV_ATLAS, t0);
        }
    }

    private static AtlasData ready(MapOverlayView v) {
        if (v.world() == null || !MapAtlasState.any()) return null;
        return MapAtlasState.data();
    }

    private static void draw0(Painter g, MapOverlayView v, AtlasData d, boolean hoverOk) {
        PEN.g = g;
        PEN.fills = 0;
        double[] r = MapIndexes.rect(v, 4);
        List<AtlasItem> visible = new ArrayList<>();
        for (AtlasLayer l : AtlasLayer.values()) {
            if (!MapAtlasState.draws(l)) continue;
            for (AtlasItem it : d.items(v.world(), l))
                if (it.intersects(r[0], r[1], r[2], r[3]) && MapAtlasState.passes(it)) visible.add(it);
        }
        if (hoverOk)
            hover = AtlasHit.pick(visible, v.worldX(v.mouseX()), v.worldZ(v.mouseY()), 3 / Math.max(v.zoom(), 0.01));
        // fills first (named / major order does not matter at this alpha), then outlines with the major ones on top
        for (AtlasItem it : visible) {
            if (!it.hasShape() || it.landmark()) continue; // a landmark is an outline only
            if (it.regionOnly() && !it.sameShape(hover))
                continue; // a region's generic part is see-through (lit only while hovered)
            fill(v, it, it.sameShape(hover) ? HOVER_ALPHA : AtlasLayer.FILL_ALPHA);
        }
        for (int i = AtlasLayer.values().length - 1; i >= 0; i--) {
            AtlasLayer l = AtlasLayer.values()[i];
            for (AtlasItem it : visible) {
                if (it.layer() != l || !it.hasShape() || it.regionOnly())
                    continue; // no outline for a region's generic part: the sub-regions stand out
                int alpha = it.sameShape(hover) ? Math.min(0xFF, l.strokeAlpha + 0x50) : l.strokeAlpha;
                if (it.landmark())
                    outline(
                            v,
                            it,
                            l.stroke,
                            (it.sameShape(hover) ? CoreTokens.BLACK.argb() : 0xD0000000) | LANDMARK_RGB,
                            true);
                else outline(v, it, l.stroke, (alpha << 24) | MapAtlasState.colour(it));
            }
        }
        AtlasItem pulse = MapAtlasState.pulsing(System.currentTimeMillis());
        if (pulse != null && pulse.hasShape()) {
            double ph = (System.currentTimeMillis() % 500) / 500.0;
            int alpha = 0x60 + (int) Math.round(0x9F * (0.5 + 0.5 * Math.sin(ph * 2 * Math.PI)));
            outline(v, pulse, 3, (alpha << 24) | 0xFBBF24);
        }
        labels(g, v, visible);
    }

    // ------------------------------------------------------------------ shapes

    private static void fill(MapOverlayView v, AtlasItem it, int alpha) {
        if (PEN.fills > MAX_FILLS) return;
        int n = it.px().length;
        double[] sx = new double[n], sy = new double[n];
        for (int i = 0; i < n; i++) {
            sx[i] = v.screenX(it.px()[i]);
            sy[i] = v.screenY(it.pz()[i]);
        }
        PEN.colour = MapTokens.data((alpha << 24) | MapAtlasState.colour(it));
        AtlasRaster.fillPolygon(sx, sy, MAX_BANDS, v.left(), v.top(), v.left() + v.width(), v.top() + v.height(), PEN);
    }

    /** The dashed gold of a landmark, as in the paint tool's development view. */
    private static final int LANDMARK_RGB = 0xF5C451, DASH = 6, GAP = 4;

    private static void outline(MapOverlayView v, AtlasItem it, int thick, int argb) {
        outline(v, it, thick, argb, false);
    }

    private static void outline(MapOverlayView v, AtlasItem it, int thick, int argb, boolean dashed) {
        if (PEN.fills > MAX_FILLS) return;
        int n = it.px().length, l = v.left(), t = v.top(), r = l + v.width(), b = t + v.height();
        double x0 = v.screenX(it.minX()),
                x1 = v.screenX(it.maxX()),
                y0 = v.screenY(it.minZ()),
                y1 = v.screenY(it.maxZ());
        PEN.colour = MapTokens.data(argb);
        if (Math.abs(x1 - x0) < 3 && Math.abs(y1 - y0) < 3) { // too small for an outline: a dot
            int cx = (int) Math.round((x0 + x1) / 2), cy = (int) Math.round((y0 + y1) / 2);
            if (cx >= l && cx < r && cy >= t && cy < b) PEN.rect(cx, cy, cx + 2, cy + 2);
            return;
        }
        double px = v.screenX(it.px()[0]), py = v.screenY(it.pz()[0]), fx = px, fy = py;
        for (int i = 1; i <= n; i++) {
            boolean close = i == n;
            if (close && n < 3) break;
            double qx = close ? fx : v.screenX(it.px()[i]), qy = close ? fy : v.screenY(it.pz()[i]);
            if (Math.abs(qx - px) >= 1 || Math.abs(qy - py) >= 1) {
                if (!dashed) AtlasRaster.line(px, py, qx, qy, thick, l, t, r, b, PEN);
                else { // dashes of DASH px with GAP px between them, in screen space
                    double len = Math.hypot(qx - px, qy - py);
                    for (double s = 0; s < len; s += DASH + GAP) {
                        double e = Math.min(len, s + DASH);
                        AtlasRaster.line(
                                px + (qx - px) * s / len,
                                py + (qy - py) * s / len,
                                px + (qx - px) * e / len,
                                py + (qy - py) * e / len,
                                thick,
                                l,
                                t,
                                r,
                                b,
                                PEN);
                    }
                }
            }
            px = qx;
            py = qy;
        }
    }

    // ------------------------------------------------------------------ labels

    private static void labels(Painter g, MapOverlayView v, List<AtlasItem> visible) {
        LAYOUT.clear();
        List<AtlasItem> order = AtlasLabels.order(visible, v.zoom());
        if (order.isEmpty()) return;
        List<AtlasItem> placed = AtlasLabels.place(
                order,
                it -> {
                    int sx = (int) Math.round(v.screenX(it.x())), sy = (int) Math.round(v.screenY(it.z()));
                    List<String> lines = AtlasLabels.lines(it, MapAtlasState.info(it));
                    int w = 0;
                    for (String ln : lines) w = Math.max(w, MapDraw.width(g, ln));
                    w += 2;
                    int h = 11 * lines.size();
                    return v.overlaps(sx - w / 2, sy - 5, sx + w / 2, sy - 5 + h)
                            ? new int[] {sx - w / 2, sy - 5, sx + (w + 1) / 2, sy - 5 + h}
                            : null;
                },
                LAYOUT);
        for (AtlasItem it : placed) {
            int sx = (int) Math.round(v.screenX(it.x())), sy = (int) Math.round(v.screenY(it.z()));
            boolean major = it.layer() == AtlasLayer.MAJOR;
            List<String> lines = AtlasLabels.lines(it, MapAtlasState.info(it));
            for (int i = 0; i < lines.size(); i++) {
                String text = major ? "§l" + lines.get(i) : lines.get(i);
                int x = sx - MapDraw.width(g, text) / 2, y = sy - 4 + i * 10;
                ColourToken colour = i == 0 ? MapTokens.data(0xFF000000 | it.layer().labelRgb) : CoreTokens.TEXT;
                MapDraw.text(g, text, x - 1, y, CoreTokens.BLACK, false); // dark outline
                MapDraw.text(g, text, x + 1, y, CoreTokens.BLACK, false);
                MapDraw.text(g, text, x, y - 1, CoreTokens.BLACK, false);
                MapDraw.text(g, text, x, y + 1, CoreTokens.BLACK, false);
                MapDraw.text(g, text, x, y, colour, false);
            }
        }
    }

    // ------------------------------------------------------------------ tooltip

    /** The hovered shape's tooltip; call after the icon overlays so an icon's own tooltip (set first) wins. */
    public static void drawTooltip(Painter g, MapOverlayView v) {
        AtlasItem it = hover;
        if (it == null) return;
        boolean sub = it.layer() == AtlasLayer.NAMED && !it.regionOnly();
        String levels = RegionReadout.levelsText(v.world(), sub ? it.region() : it.name(), sub ? it.name() : null);
        List<String> lines =
                AtlasTooltip.lines(it, it.layer() == AtlasLayer.NAMED ? MapAtlasState.info(it) : null, levels);
        List<Component> tip = new ArrayList<>();
        int rgb = MapAtlasState.colour(it);
        tip.add(Component.literal(lines.get(0)).withStyle(s -> s.withColor(rgb).withBold(true)));
        for (int i = 1; i < lines.size(); i++) {
            int col = i == 1 ? 0xE5E7EB : 0x9CA3AF;
            tip.add(Component.literal(lines.get(i)).withStyle(s -> s.withColor(col)));
        }
        g.hoverTooltip(tip, v.mouseX(), v.mouseY());
    }

    private MapAtlasOverlay() {}
}
