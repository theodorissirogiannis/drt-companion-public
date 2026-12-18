package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.core.config.CompanionConfig;
import java.util.EnumMap;
import java.util.Map;

/**
 * The minimap's settings (Settings → Map), stored in the config's {@code map} section as {@code minimap.<id>}: the
 * on / off switch, size S / M / L, zoom step, layer (Auto / Surface / Caves), opacity, whether the coordinates show and
 * one switch per overlay family (the overlay switches are the map screen's MINIMAP popover, not the settings page: Players, Mobs, NPCs, Ore veins, Loot chests, Ponds). Each value is read from the config once and kept, so the per-frame reads are field
 * reads; a setter writes through. The defaults are what a new install gets: the minimap on, live mobs and players (NPCs off),
 * ponds and loot chests on, ore veins off. Markers and spawn areas are always drawn, as the MARKERS menu lets them through.
 */
public final class MiniMapConfig {

    /**
     * The on / off switches, in the order the settings tab lists them, each with its default. Spawn areas and markers are not options
     * (the minimap draws what the big map's MARKERS menu lets through); region outlines and the pending-chest arrow are gone.
     */
    public enum Flag {
        ON("on", true, "Minimap"),
        COORDS("coords", true, "Coordinates and region"),
        MOBS("mobs", true, "Mobs"),
        ELITES("elites", true, "Elites"),
        PLAYERS("players", true, "Players"),
        NPCS("npcs", false, "NPCs"),
        ORES("ores", false, "Ore veins"),
        CHESTS("chests", true, "Loot chests"),
        PONDS("ponds", true, "Ponds");

        public final String id;
        public final boolean def;
        public final String label;

        Flag(String id, boolean def, String label) {
            this.id = id;
            this.def = def;
            this.label = label;
        }
    }

    /** Opacity of the map in percent: 30, 40 ... 100. */
    public static final int OPACITY_MIN = 30, OPACITY_MAX = 100, OPACITY_STEP = 10, DEFAULT_OPACITY = 100;

    private static final String CAT = "map";
    private static final Map<Flag, Boolean> FLAGS = new EnumMap<>(Flag.class);
    private static Integer size, zoom, opacity;
    private static String layer;

    /** Forgets every cached value: the config was (re)loaded and the next read comes from it. */
    public static synchronized void reload() {
        FLAGS.clear();
        size = zoom = opacity = null;
        layer = null;
    }

    public static synchronized boolean on(Flag f) {
        Boolean b = FLAGS.get(f);
        if (b == null) {
            b = CompanionConfig.getBool(CAT, "minimap." + f.id, f.def);
            FLAGS.put(f, b);
        }
        return b;
    }

    public static synchronized void set(Flag f, boolean v) {
        FLAGS.put(f, v);
        CompanionConfig.setBool(CAT, "minimap." + f.id, v);
    }

    /** Index into {@link MiniMapLayout#SIZES}. */
    public static synchronized int size() {
        if (size == null)
            size = MiniMapLayout.clampSize(CompanionConfig.getInt(CAT, "minimap.size", MiniMapLayout.DEFAULT_SIZE));
        return size;
    }

    public static synchronized void setSize(int index) {
        size = MiniMapLayout.clampSize(index);
        CompanionConfig.setInt(CAT, "minimap.size", size);
    }

    /** Index into {@link MiniMapLayout#ZOOMS}. */
    public static synchronized int zoom() {
        if (zoom == null)
            zoom = MiniMapLayout.clampZoom(CompanionConfig.getInt(CAT, "minimap.zoom", MiniMapLayout.DEFAULT_ZOOM));
        return zoom;
    }

    public static synchronized void setZoom(int index) {
        zoom = MiniMapLayout.clampZoom(index);
        CompanionConfig.setInt(CAT, "minimap.zoom", zoom);
    }

    /** One zoom key press: in ({@code dir} +1) or out (-1); remembered. */
    public static synchronized void stepZoom(int dir) {
        int next = MiniMapLayout.stepZoom(zoom(), dir);
        if (next != zoom()) setZoom(next);
    }

    /** {@link MiniMapLayout#AUTO}, {@link MiniMapLayout#SURFACE} or {@link MiniMapLayout#CAVES}. */
    public static synchronized String layer() {
        if (layer == null) {
            String s = CompanionConfig.getString(CAT, "minimap.layer", MiniMapLayout.AUTO);
            layer = MiniMapLayout.LAYER_CHOICES.contains(s) ? s : MiniMapLayout.AUTO;
        }
        return layer;
    }

    public static synchronized void setLayer(String v) {
        layer = v;
        CompanionConfig.setString(CAT, "minimap.layer", v);
    }

    /** Map opacity in percent. */
    public static synchronized int opacity() {
        if (opacity == null) opacity = clampOpacity(CompanionConfig.getInt(CAT, "minimap.opacity", DEFAULT_OPACITY));
        return opacity;
    }

    public static synchronized void setOpacity(int pct) {
        opacity = clampOpacity(pct);
        CompanionConfig.setInt(CAT, "minimap.opacity", opacity);
    }

    /** A stored opacity kept inside {@value #OPACITY_MIN}..{@value #OPACITY_MAX}. */
    public static int clampOpacity(int pct) {
        return Math.max(OPACITY_MIN, Math.min(OPACITY_MAX, pct));
    }

    /** Next (or, {@code dir} -1, previous) opacity: steps of 10 that wrap from 100 to 30 and back. */
    public static int cycleOpacity(int pct, int dir) {
        int p = pct + dir * OPACITY_STEP;
        return p > OPACITY_MAX ? OPACITY_MIN : p < OPACITY_MIN ? OPACITY_MAX : p;
    }

    /** Next (or previous) entry of a table of {@code n}, wrapping. */
    public static int cycle(int index, int dir, int n) {
        return Math.floorMod(index + dir, n);
    }

    /**
     * The settings page's choice rows ({@code mmSize}, {@code mmZoom}, {@code mmLayer}, {@code mmOpacity}): the value as
     * text, and a step of one (forward {@code dir} +1, back -1).
     */
    public static String choiceLabel(String key) {
        return switch (key) {
            case "mmSize" -> MiniMapLayout.SIZE_NAMES.get(size()) + " (" + MiniMapLayout.sizes()[size()] + " px)";
            case "mmZoom" -> MiniMapLayout.pxLabel(MiniMapLayout.zooms()[zoom()]) + " per block";
            case "mmLayer" -> layer();
            case "mmOpacity" -> opacity() + "%";
            default -> "";
        };
    }

    public static void stepChoice(String key, int dir) {
        switch (key) {
            case "mmSize" -> setSize(cycle(size(), dir, MiniMapLayout.sizes().length));
            case "mmZoom" -> setZoom(cycle(zoom(), dir, MiniMapLayout.zooms().length));
            case "mmLayer" ->
                setLayer(MiniMapLayout.LAYER_CHOICES.get(
                        cycle(MiniMapLayout.LAYER_CHOICES.indexOf(layer()), dir, MiniMapLayout.LAYER_CHOICES.size())));
            case "mmOpacity" -> setOpacity(cycleOpacity(opacity(), dir));
            default -> {}
        }
    }

    private MiniMapConfig() {}
}
