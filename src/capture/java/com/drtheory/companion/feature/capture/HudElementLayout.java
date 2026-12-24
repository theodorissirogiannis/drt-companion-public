package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.config.CompanionConfig;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * One switch of the HUD layout: a section ({@code cell} null) or one cell of a section, on or off. The player's own layout
 * (the "Custom" preset) is stored in {@code config/drtcompanion.json} under {@code hud_layout_custom} as one boolean per switch,
 * keyed {@code SECTION} or {@code SECTION.cell}; {@link #key} and {@link #fromKey} are the two directions of that key, so the
 * stored shape is the same as before this record existed (Q17: no format change, hence no migration). The object has no version
 * of its own: it lives inside the config, whose {@code version} ({@code CompanionConfig.SCHEMA}) covers it. The fixed presets
 * ({@link HudLayout#PRESETS}) stay Java code.
 */
public record HudElementLayout(String section, @Nullable String cell, boolean on) {

    public static HudElementLayout ofSection(String section, boolean on) {
        return new HudElementLayout(section, null, on);
    }

    public static HudElementLayout ofCell(String section, String cell, boolean on) {
        return new HudElementLayout(section, cell, on);
    }

    /** The stored key: {@code SECTION} or {@code SECTION.cell}. */
    public String key() {
        return cell == null ? section : section + "." + cell;
    }

    /** The switch a stored key and value stand for (a section id has no dot; a cell id may hold dots). */
    public static HudElementLayout fromKey(String key, boolean on) {
        int dot = key.indexOf('.');
        return dot < 0 ? ofSection(key, on) : ofCell(key.substring(0, dot), key.substring(dot + 1), on);
    }

    /** The stored switch of a section or cell in {@code category}; {@code fallback} (also written back, as every config read does) when it has none. */
    public static HudElementLayout read(String category, String section, @Nullable String cell, boolean fallback) {
        HudElementLayout probe = new HudElementLayout(section, cell, fallback);
        return new HudElementLayout(section, cell, CompanionConfig.getBool(category, probe.key(), fallback));
    }

    /** The stored form of a layout: key to switch, in the order given. */
    public static Map<String, Boolean> toStored(List<HudElementLayout> layout) {
        Map<String, Boolean> values = new LinkedHashMap<>();
        for (HudElementLayout e : layout) values.put(e.key(), e.on());
        return values;
    }
}
