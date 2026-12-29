package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.feature.map.markers.MarkerFilter;
import java.util.EnumMap;
import java.util.Map;

/**
 * The map's switches that are not in the MARKERS menu: "Only pending chests" and the grouping of icons when zoomed out. They are
 * rows of Settings → Map (with "Pending chests", which is the Chests leaf {@code chests.pending} of {@code MarkerFilter}) and are remembered in the
 * config ({@code map.markers.ov_<id>}, read once, written on every change). Live mobs and NPCs have no switch of their own: mobs follow
 * the Mobs tier switches and NPCs the NPCs row of the MARKERS menu.
 */
public final class MapLayerToggles {

    /** The switches, in settings order. */
    public enum Layer {
        /** The "Pending chests" row of Settings → Map: the "?" chests (type not seen yet) show; on by default. */
        PENDING("pending", true),
        /** Hides everything that is not a pending chest (typed chests, ponds, spawn areas, ores, markers) so only the "?" chests show; off by default. */
        PENDING_ONLY("pending_only", false),
        /** The fullscreen map draws one icon with a count for items that lie close together at the current zoom ({@code IconGroups}). */
        GROUP("group", true),
        /** The Surface layer also shows the ore veins that lie deeper than 3 blocks under the surface (mines, caves); on by default. */
        DEEP_ORES("deep_ores", true);
        public final String id;
        final boolean def;

        Layer(String id, boolean def) {
            this.id = id;
            this.def = def;
        }

        /** The switch's name (lang key {@code drtcompanion.map.overlay.<id>.name}). */
        public String label() {
            return Lang.get("drtcompanion.map.overlay." + id + ".name");
        }

        /** The switch's description (lang key {@code ....desc}). */
        public String desc() {
            return Lang.get("drtcompanion.map.overlay." + id + ".desc");
        }

        /** The row key of Settings → Map ({@code mapov.<id>}). */
        public String rowKey() {
            return ROW_PREFIX + id;
        }
    }

    public static final String ROW_PREFIX = "mapov.";

    /** The switch of a settings row key, or null when the key is not one of ours. */
    public static Layer ofRow(String rowKey) {
        if (rowKey == null || !rowKey.startsWith(ROW_PREFIX)) return null;
        for (Layer l : Layer.values()) if (l.rowKey().equals(rowKey)) return l;
        return null;
    }

    private static final Map<Layer, Boolean> STATE = new EnumMap<>(Layer.class);

    public static synchronized boolean on(Layer l) {
        if (l == Layer.PENDING) return MarkerFilter.leafOn(MarkerFilter.CHESTS_PENDING);
        Boolean b = STATE.get(l);
        if (b == null) {
            b = CompanionConfig.raw("map", "markers.ov_" + l.id, l.def);
            STATE.put(l, b);
        }
        return b;
    }

    /** The "Only pending chests" switch: only "?" items are drawn. */
    public static boolean pendingOnly() {
        return !MarkerFilter.bypassed() && on(Layer.PENDING_ONLY); // the minimap ignores the fullscreen map's filters
    }

    public static synchronized void set(Layer l, boolean on) {
        if (l == Layer.PENDING) {
            MarkerFilter.setLeaf(MarkerFilter.CHESTS_PENDING, on);
            CompanionConfig.setMapMarker(MarkerFilter.CHESTS_PENDING, on);
            return;
        }
        STATE.put(l, on);
        CompanionConfig.setMapMarker("ov_" + l.id, on);
    }

    /** Whether the point is on a menu button, popover, flyout or panel (the map must not treat it as a map click or hover). */
    public static boolean over(double mx, double my) {
        return MapMenus.over(mx, my);
    }

    private MapLayerToggles() {}
}
