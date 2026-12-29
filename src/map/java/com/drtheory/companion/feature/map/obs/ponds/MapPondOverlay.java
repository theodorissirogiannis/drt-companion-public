package com.drtheory.companion.feature.map.obs.ponds;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.config.MiniMapConfig;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.markers.MarkerFilter;
import com.drtheory.companion.feature.map.markers.MarkerGroup;
import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.obs.ponds.api.Pond;
import com.drtheory.companion.feature.map.view.MapDraw;
import com.drtheory.companion.feature.map.view.MapIcons;
import com.drtheory.companion.feature.map.view.MapIndexes;
import com.drtheory.companion.feature.map.view.MapLayerToggles;
import com.drtheory.companion.feature.map.view.MapOverlayView;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.chat.Component;

/**
 * Fish ponds on a map (the fullscreen map's marker pass and the minimap, through {@link MapOverlayView}, inside their scissor): a tropical fish of its tier ({@link MapIcons#fish}: the webapp's pictures, the pond's tier comes from its fish variant ({@link FishVariants}; a catch overrides), unknown = black tang) at the mean of where its fish were seen ({@link Pond#markerX}) with the peak fish count
 * and, on hover, the area they were seen in ({@link Pond#seenBox}, a box, never the whole lake or sea the pond's water body covers) and a tooltip (peak, species caught, totals, last seen). Shown (the "Fish ponds" group and tier chips of the Markers panel, {@link MarkerFilter}) on the surface and on bands that contain
 * the pond's heights (every layer in Avalon City).
 */
public final class MapPondOverlay implements MapLayer {

    public static final MapLayer INSTANCE = new MapPondOverlay();

    @Override
    public Slot slot() {
        return Slot.AREAS;
    }

    @Override
    public int order() {
        return 10;
    }

    @Override
    public void drawBig(Painter g, MapOverlayView v, boolean live) {
        draw(g, v);
    }

    @Override
    public void drawMini(Painter g, MapOverlayView v) {
        if (MapLayer.mini(v.world(), MiniMapConfig.Flag.PONDS)) draw(g, v);
    }

    private static final ColourToken FILL = MapTokens.POND_FILL, EDGE = MapTokens.POND_EDGE;
    private static final int ICON = 16;

    public static void draw(Painter g, MapOverlayView v) {
        long perfT = Perf.start();
        try {
            draw0(g, v);
        } finally {
            Perf.end(MapPerfKeys.OV_PONDS, perfT);
        }
    }

    private static void draw0(Painter g, MapOverlayView v) {
        // Only the ponds whose icon can touch the view (the index files each pond at its marker, the margin covers the
        // icon's width).
        double[] r = MapIndexes.rect(v, 64);
        if (!MarkerFilter.groupOn(v.world(), MarkerGroup.PONDS) || MapLayerToggles.pendingOnly())
            return; // "Pending chests only": nothing but the "?" chests
        VISIBLE.clear();
        MapIndexes.ponds(v.world()).query(r[0], r[1], r[2], r[3], VISIBLE::add);
        if (VISIBLE.isEmpty()) return;
        VISIBLE.sort((a, b) -> Integer.compare(a.id(), b.id()));
        List<Pond> ponds = VISIBLE;
        int vx = v.left(), vy = v.top(), vw = v.width(), vh = v.height(), mx = v.mouseX(), my = v.mouseY();
        String layer = v.layer();
        Pond hover = null;
        for (Pond p : ponds) {
            if (!p.visibleOn(v.world(), layer) || !MarkerFilter.pondOn(p.tier())) continue;
            int cx = (int) Math.round(v.screenX(p.markerX())), cy = (int) Math.round(v.screenY(p.markerZ()));
            String n = Integer.toString(p.peakFish());
            int w = ICON + 2 + MapDraw.width(g, n);
            if (!(cx + w / 2 > vx && cx - w / 2 < vx + vw && cy + ICON / 2 > vy && cy - ICON / 2 < vy + vh)) continue;
            int ix = cx - w / 2, iy = cy - ICON / 2;
            MapDraw.rect(g, ix + ICON + 1, iy, ix + w + 1, iy + ICON, MapTokens.LABEL_PLATE); // the count's chip
            MapIcons.fish(g, p.tier(), ix + ICON / 2, iy + ICON / 2, ICON);
            MapDraw.text(g, n, ix + ICON + 1, iy + 4, CoreTokens.TEXT, true);
            boolean inVisible = mx >= vx && mx < vx + vw && my >= vy && my < vy + vh;
            if (inVisible && mx >= ix && mx < ix + w && my >= iy && my < iy + ICON) {
                hover = p;
            }
        }
        if (hover != null) {
            outline(g, v, hover); // only the hovered pond shows the area its fish were seen in
            long tipT = Perf.start();
            g.hoverTooltip(tooltip(hover), mx, my);
            Perf.end(MapPerfKeys.TOOLTIP, tipT);
        }
    }

    /** The box the hovered pond's fish were seen in ({@link Pond#seenBox}: never the whole lake or sea), a faint fill and an edge. */
    private static void outline(Painter g, MapOverlayView v, Pond p) {
        double[] b = p.seenBox();
        int x0 = (int) Math.round(v.screenX(b[0])), x1 = Math.max((int) Math.round(v.screenX(b[2])), x0 + 3);
        int y0 = (int) Math.round(v.screenY(b[1])), y1 = Math.max((int) Math.round(v.screenY(b[3])), y0 + 3);
        x0 = Math.max(x0, v.left());
        y0 = Math.max(y0, v.top());
        x1 = Math.min(x1, v.left() + v.width());
        y1 = Math.min(y1, v.top() + v.height());
        if (x1 <= x0 || y1 <= y0) return;
        MapDraw.rect(g, x0, y0, x1, y1, FILL);
        MapDraw.rect(g, x0, y0, x1, y0 + 1, EDGE);
        MapDraw.rect(g, x0, y1 - 1, x1, y1, EDGE);
        MapDraw.rect(g, x0, y0, x0 + 1, y1, EDGE);
        MapDraw.rect(g, x1 - 1, y0, x1, y1, EDGE);
    }

    private static final List<Pond> VISIBLE = new ArrayList<>();

    private static List<Component> tooltip(Pond p) {
        List<Component> l = new ArrayList<>();
        int tier = p.tier();
        String species = p.species();
        l.add(Component.literal(species != null ? species + " pond" : "Fish pond")
                .withStyle(s -> s.withColor(tier > 0 ? Theme.tierGlow(Tier.of(tier)) : 0x60A5FA)
                        .withBold(true)));
        if (tier > 0)
            l.add(Component.literal("Tier " + tier
                    + (p.catches() > 0
                                    && p.variant() != null
                                    && !Objects.equals(
                                            FishVariants.of(p.variant()) == null
                                                    ? null
                                                    : FishVariants.of(p.variant())
                                                            .species(),
                                            species)
                            ? "  (set by the catches)"
                            : "")));
        if (p.variant() != null)
            l.add(Component.literal("Variant: " + p.variant()).withStyle(st -> st.withColor(0x9CA3AF)));
        l.add(Component.literal("Peak fish: " + p.peakFish()));
        String c = p.catchSummary();
        l.add(Component.literal(c.isEmpty() ? "No catches yet" : "Caught: " + c));
        l.add(Component.literal(
                "Total catches: " + p.catches() + (p.unmatched() > 0 ? " (+" + p.unmatched() + " unmatched)" : "")));
        return l;
    }

    private MapPondOverlay() {}
}
