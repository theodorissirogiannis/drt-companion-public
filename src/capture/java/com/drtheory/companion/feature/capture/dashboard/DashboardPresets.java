package com.drtheory.companion.feature.capture.dashboard;

import com.drtheory.companion.core.config.FreshDefaults;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The fixed layouts of the run dashboard, as Java data: the preset name to the sections and cells it shows. The switches
 * themselves and the active preset are {@link DashboardSettings}.
 */
public final class DashboardPresets {

    // ------------------------------------------------------------------ presets

    /** Preset → section → cells shown (null = every cell of that section). Sections not listed are hidden. */
    private static final LinkedHashMap<String, Map<String, Set<String>>> PRESETS = new LinkedHashMap<>();

    /** The 5th preset: your own section / cell switches (config hud_layout_custom), kept apart from the fixed four. */
    public static final String CUSTOM = "Custom";

    /** The preset names, in listing order (a copy). */
    public static List<String> presetNames() {
        return new ArrayList<>(PRESETS.keySet());
    }

    /** One preset: section → cells shown (null = every cell), or null when there is no such preset. */
    public static Map<String, Set<String>> preset(String name) {
        return PRESETS.get(name);
    }

    /** The preset a fresh config starts with: a recorded layout of the run stats panel (see {@link com.drtheory.companion.core.config.FreshDefaults}). */
    public static final String DEFAULT = FreshDefaults.PRESET;

    /** The sections and cells {@link com.drtheory.companion.core.config.FreshDefaults#layout()} switches on, as a preset (a cell key is "SECTION.cell", a cell id may hold dots). */
    static Map<String, Set<String>> defaultPreset() {
        Map<String, Set<String>> p = new LinkedHashMap<>();
        Map<String, Boolean> layout = FreshDefaults.layout();
        for (Map.Entry<String, Boolean> e : layout.entrySet())
            if (e.getKey().indexOf('.') < 0 && e.getValue()) p.put(e.getKey(), new LinkedHashSet<>());
        for (Map.Entry<String, Boolean> e : layout.entrySet()) {
            int dot = e.getKey().indexOf('.');
            if (dot > 0 && e.getValue() && p.containsKey(e.getKey().substring(0, dot)))
                p.get(e.getKey().substring(0, dot)).add(e.getKey().substring(dot + 1));
        }
        return p;
    }

    static {
        PRESETS.put(DEFAULT, defaultPreset());
        Map<String, Set<String>> pve = new LinkedHashMap<>();
        pve.put("LOOT", null);
        pve.put(
                "COMBAT",
                Set.of("kills", "xp", "namedElites", "elites", "hotElites", "hotShards", "lootSlimes", "portalShards"));
        pve.put("EVENTS", null);
        pve.put("PROCS", null);
        pve.put("RATES", null);
        PRESETS.put("PvE", pve);
        Map<String, Set<String>> pvp = new LinkedHashMap<>();
        pvp.put("LOOT", Set.of("gems", "gear"));
        pvp.put("COMBAT", Set.of("kills", "xp", "pvpKills", "pvpDeaths"));
        pvp.put("RATES", Set.of("killsPerHour"));
        PRESETS.put("PvP", pvp);
        Map<String, Set<String>> mining = new LinkedHashMap<>();
        mining.put("LOOT", Set.of("gems", "gemsTaxed"));
        mining.put(
                "PROFESSIONS",
                Set.of(
                        "ore",
                        "miningXp",
                        "successChance",
                        "doubleFind",
                        "tripleFind",
                        "miningGemFind",
                        "treasureFind",
                        "durability",
                        "fracturing"));
        PRESETS.put("Mining", mining);
        Map<String, Set<String>> fishing = new LinkedHashMap<>();
        fishing.put("LOOT", Set.of("gems", "gemsTaxed"));
        fishing.put(
                "PROFESSIONS",
                Set.of(
                        "fish",
                        "fishingXp",
                        "fishSaves",
                        "fishDouble",
                        "fishTriple",
                        "fishFortune",
                        "fishTreasure",
                        "junkFind",
                        "fishParchments"));
        PRESETS.put("Fishing", fishing);
    }

    private DashboardPresets() {}
}
