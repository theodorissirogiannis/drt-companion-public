package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.world.MapView;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.MapSettings;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.MapTooltipLines;
import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.markers.Marker;
import com.drtheory.companion.feature.map.markers.MarkerCluster;
import com.drtheory.companion.feature.map.markers.MarkerFilter;
import com.drtheory.companion.feature.map.markers.MarkerGroup;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnLevels;
import com.drtheory.companion.feature.map.waypoints.api.Waypoints;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.text.LegacyText;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.Theme;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;

/**
 * Points of interest on a map (the fullscreen map's marker pass, inside its scissor, through {@link MapOverlayView}, and its
 * click handler): dungeons, rifts, altars, hearthstones, named elites and outposts as the webapp's pictures ({@link MapIcons})
 * with a glow in the marker's tier colour, grouped into one icon with a count badge at far zoom ({@link MarkerCluster}).
 * Hover shows a tooltip; a left click sets a waypoint to the marker (a cluster zooms in instead). Which markers show is the
 * MARKERS menu's ({@link MapMenus}, {@code MarkerFilter}); which exist is decided by the pure classes in {@code map.markers}.
 */
public final class MapMarkerOverlay {

    private static final int ICON = 16;

    /** An icon drawn this frame, for hover and click. */
    private record Hit(int x0, int y0, int x1, int y1, MarkerCluster.Cluster cluster) {
        boolean at(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    private static final List<Hit> HITS = new ArrayList<>();

    public static void draw(Painter g, MapOverlayView v) {
        long perfT = Perf.start();
        try {
            draw0(g, v);
        } finally {
            Perf.end(MapPerfKeys.OV_MARKERS, perfT);
        }
    }

    private static void draw0(Painter g, MapOverlayView v) {
        String world = v.world(), layer = v.layer();
        int vx = v.left(), vy = v.top(), vw = v.width(), vh = v.height(), mx = v.mouseX(), my = v.mouseY();
        HITS.clear();
        List<Marker> shown = new ArrayList<>();
        // Only markers that can reach the view, plus one cluster cell of margin so a cluster that touches the view has
        // all its members.
        double[] r = MapIndexes.rect(v, MarkerCluster.CELL_PX + ICON);
        if (world != null && !MapLayerToggles.pendingOnly())
            MapIndexes.markers(world).query(r[0], r[1], r[2], r[3], m -> {
                if (WorldOptions.allows(world, m.group()) && MarkerFilter.accepts(m) && m.visibleOn(world, layer))
                    shown.add(m);
            });
        shown.sort((a, b) -> a.x() != b.x() ? Integer.compare(a.x(), b.x()) : Integer.compare(a.z(), b.z()));
        boolean inMap = mx >= vx && mx < vx + vw && my >= vy && my < vy + vh && !MapMenus.over(mx, my);
        MarkerCluster.Cluster hover = null;
        for (MarkerCluster.Cluster c : MarkerCluster.cluster(shown, v.zoom())) {
            int sx = (int) Math.round(v.screenX(c.x() + 0.5)), sy = (int) Math.round(v.screenY(c.z() + 0.5));
            if (sx + ICON / 2 + 2 < vx
                    || sx - ICON / 2 - 2 > vx + vw
                    || sy + ICON / 2 + 2 < vy
                    || sy - ICON / 2 - 2 > vy + vh) continue;
            Marker first = c.members().get(0);
            int ix = sx - ICON / 2, iy = sy - ICON / 2;
            MapIcons.group(g, first.group(), c.single() ? first.tier() : 0, sx, sy, ICON);
            if (!c.single()) {
                String n = Integer.toString(c.members().size());
                int nw = MapDraw.width(g, n);
                MapDraw.rect(g, ix + ICON - nw - 1, iy + ICON - 8, ix + ICON + 3, iy + ICON + 2, MapTokens.BADGE_BG);
                MapDraw.text(g, n, ix + ICON - nw + 1, iy + ICON - 7, CoreTokens.TEXT, false);
            }
            Hit h = new Hit(ix - 2, iy - 2, ix + ICON + 2, iy + ICON + 2, c);
            HITS.add(h);
            if (inMap && h.at(mx, my)) hover = c;
        }
        if (hover != null) {
            long tipT = Perf.start();
            g.hoverTooltip(tooltip(hover, world), mx, my);
            Perf.end(MapPerfKeys.TOOLTIP, tipT);
        }
    }

    /**
     * The minimap's form: one small icon per marker (the webapp's picture with its tier glow; no clustering, no button or panel, no hover
     * or click state), after the same filter as the fullscreen map (the Markers panel's groups and tier chips). A
     * marker is bounds-tested before it is filtered, so a frame costs one pass over the world's markers and allocates
     * nothing.
     */
    public static void drawMini(Painter g, MapOverlayView v) {
        String world = v.world(), layer = v.layer();
        if (world == null || MapLayerToggles.pendingOnly()) return;
        long perfT = Perf.start();
        double[] r = MapIndexes.rect(v, 6);
        MapIndexes.markers(world).query(r[0] - 1, r[1] - 1, r[2] + 1, r[3] + 1, m -> {
            int sx = (int) Math.round(v.screenX(m.x() + 0.5)), sy = (int) Math.round(v.screenY(m.z() + 0.5));
            if (!v.overlaps(sx - 4, sy - 4, sx + 4, sy + 4)) return;
            if (!WorldOptions.allows(world, m.group()) || !MarkerFilter.accepts(m) || !m.visibleOn(world, layer))
                return;
            MapIcons.group(g, m.group(), m.tier(), sx, sy, 8);
        });
        Perf.end(MapPerfKeys.OV_MARKERS, perfT);
    }

    /**
     * A click on the map screen. Returns whether it was used: a marker icon (waypoint / zoom in). Only left clicks are
     * used; everything else falls through to the map. (The MARKERS menu is {@link MapMenus}'.)
     */
    public static boolean click(double mx, double my, boolean left, MapView view, double vcx, double vcz) {
        if (!left) return false;
        for (int i = HITS.size() - 1; i >= 0; i--) {
            Hit h = HITS.get(i);
            if (!h.at(mx, my)) continue;
            if (h.cluster().single()) setWaypoint(h.cluster().members().get(0));
            else view.zoomAt(1, mx, my, vcx, vcz);
            return true;
        }
        return false;
    }

    private static void setWaypoint(Marker m) {
        WorldCatalog.Place p = new WorldCatalog.Place(m.name(), m.tier(), m.x(), m.y(), m.z());
        if (!Waypoints.isActive(p)) Waypoints.toggle(p);
        Session.chat("Waypoint set: §f" + m.name() + " §7(" + Waypoints.coords(p) + ")"
                + (Settings.MODULE_WIKI.get() ? "" : " (turn the Wiki module on to see it)"));
    }

    // ------------------------------------------------------------------ tooltip

    private static List<Component> tooltip(MarkerCluster.Cluster c, String world) {
        List<Component> l = new ArrayList<>();
        if (!c.single()) {
            l.add(Component.literal(c.members().size() + " markers")
                    .withStyle(s -> s.withColor(0x9CA3AF).withBold(true)));
            int n = 0;
            for (Marker m : c.members()) {
                if (n++ == 8) {
                    l.add(Component.literal("…").withStyle(s -> s.withColor(0x6B7280)));
                    break;
                }
                l.add(Component.literal(m.name() + "  " + m.group().label + (m.tier() > 0 ? " T" + m.tier() : "")));
            }
            l.add(Component.literal("Click to zoom in").withStyle(s -> s.withColor(0x6B7280)));
            return l;
        }
        Marker m = c.members().get(0);
        int rgb = m.tier() > 0 ? Theme.tierText(Tier.of(m.tier())) : 0xE5E7EB;
        l.add(Component.literal(m.name()).withStyle(s -> s.withColor(rgb).withBold(true)));
        SpawnLevels.Range lv = m.group() == MarkerGroup.NAMED_ELITES
                ? SpawnLevels.bundled().ofElitePoint(world, m.x(), m.y() == null ? Double.NaN : m.y(), m.z())
                : null;
        l.add(Component.literal(m.group().label
                + (m.tier() > 0 ? "  ·  Tier " + m.tier() : "")
                + (lv != null ? "  ·  " + lv.label() : "")));
        l.add(Component.literal(m.x() + ", " + (m.y() == null ? "" : m.y() + ", ") + m.z()));
        if (m.region() != null)
            l.add(Component.literal(m.region()
                    + (m.subRegion() != null && !m.subRegion().equals(m.name()) ? " › " + m.subRegion() : "")));
        for (Map.Entry<String, String> e : m.extra().entrySet()) {
            if (!Marker.BOSSES.equals(e.getKey())) l.add(Component.literal(e.getKey() + ": " + e.getValue()));
        }
        if (m.group() == MarkerGroup.NAMED_ELITES && MapSettings.MAP_ELITE_DROPS.get())
            for (String line : MapTooltipLines.eliteDrops(WorldCatalog.dropsOf(m.name()), shiftHeld()))
                l.add(LegacyText.of(line));
        List<String> bosses = m.bosses();
        if (!bosses.isEmpty()) {
            l.add(Component.literal(bosses.size() == 1 ? "Boss" : "Bosses")
                    .withStyle(s -> s.withColor(0x9CA3AF).withBold(true)));
            for (String b : bosses) l.add(Component.literal("  " + b).withStyle(s -> s.withColor(0xFFAA00)));
        }
        l.add(Component.literal("Source: " + m.source()).withStyle(s -> s.withColor(0x6B7280)));
        l.add(Component.literal("Click to set a waypoint").withStyle(s -> s.withColor(0x6B7280)));
        return l;
    }

    private static boolean shiftHeld() {
        return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
    }

    private MapMarkerOverlay() {}
}
