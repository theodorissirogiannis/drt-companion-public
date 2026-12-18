package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.io.Lang;

/**
 * The "Advanced map settings" section of Settings → Map: switches for map tools that most players never touch. Each entry is one row
 * ({@link #label}, {@link #desc}) stored as {@code map.advanced.<id>}; the settings page lists {@link #values()} and reads / writes
 * them through {@link #on} / {@link #set}, so a new advanced item is one enum entry here and nothing else.
 */
public enum AdvancedMapSettings {

    /** The fullscreen map's "Paint regions" tool (button and P key); on by default. */
    PAINT_TOOL("paint_tool", true),
    /** The Export (map pack) and Rescan 5x5 chunks buttons in the big map's menu row; off by default. */
    MAP_TOOLS("map_tools", false),
    /**
     * Stops all new world sampling: chunk scans (surface, caves, ores), and the chest, pond, spawn and region observers. The map keeps
     * drawing what it has; live mobs and players on the maps still come from the client's entity list. Off by default; read through {@link #sampling()}.
     */
    PAUSE_SAMPLING("pause_sampling", false);
    public final String id;
    public final boolean def;

    AdvancedMapSettings(String id, boolean def) {
        this.id = id;
        this.def = def;
    }

    /** The row's name (lang key {@code drtcompanion.map.advanced.<id>.name}). */
    public String label() {
        return Lang.get("drtcompanion.map.advanced." + id + ".name");
    }

    /** The row's description (lang key {@code ....desc}). */
    public String desc() {
        return Lang.get("drtcompanion.map.advanced." + id + ".desc");
    }

    /** The key the settings page uses for this row ({@code adv.<id>}). */
    public String rowKey() {
        return ROW_PREFIX + id;
    }

    public static final String ROW_PREFIX = "adv.";

    /** The setting for a settings-page row key, or null when the key is not one of ours. */
    public static AdvancedMapSettings ofRow(String rowKey) {
        if (rowKey == null || !rowKey.startsWith(ROW_PREFIX)) return null;
        for (AdvancedMapSettings s : values()) if (s.rowKey().equals(rowKey)) return s;
        return null;
    }

    public boolean on() {
        if (this == PAUSE_SAMPLING && paused != null) return paused;
        boolean v = CompanionConfig.getBool("map", "advanced." + id, def);
        if (this == PAUSE_SAMPLING) paused = v;
        return v;
    }

    public void set(boolean v) {
        if (this == PAUSE_SAMPLING) paused = v;
        CompanionConfig.setBool("map", "advanced." + id, v);
    }

    /** The "Pause world sampling" switch, read every tick: cached, and written through {@link #set}. */
    private static volatile Boolean paused;

    /** Whether the world is being sampled (chunk scans and the observers run): false while "Pause world sampling" is on. */
    public static boolean sampling() {
        return !PAUSE_SAMPLING.on();
    }

    /** Forgets the cached switch (the config was reloaded; tests). */
    public static void reload() {
        paused = null;
    }
}
