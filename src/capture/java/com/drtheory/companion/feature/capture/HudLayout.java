package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.FreshDefaults;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which HUD sections / items are shown (everything is always tracked). Cascading: a hidden section hides all of its
 * items. Stored in config/drtcompanion.json under "hud_layout" as "SECTION" and "SECTION.item" booleans.
 */
public final class HudLayout {

    private static final String CAT = "hud_layout";

    public static boolean sectionOn(String section) {
        return CompanionConfig.getBool(CAT, section, true);
    }

    public static boolean itemOn(String section, String item) {
        return sectionOn(section) && itemSwitch(section, item);
    }

    public static boolean itemSwitch(String section, String item) {
        String k = section + "." + item;
        return CompanionConfig.getBool(CAT, k, true);
    }

    // ------------------------------------------------------------------ presets

    /** Preset → section → cells shown (null = every cell of that section). Sections not listed are hidden. */
    private static final LinkedHashMap<String, Map<String, Set<String>>> PRESETS = new LinkedHashMap<>();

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

    /** The 5th preset: your own section / cell switches (config hud_layout_custom), kept apart from the fixed four. */
    public static final String CUSTOM = "Custom";

    private static final String CUSTOM_CAT = "hud_layout_custom";

    public static String activePreset() {
        return CompanionConfig.getString("ui", "hudPreset", CUSTOM);
    }

    /** Switch every HUD section / cell to the preset (one config write). "Custom" restores your saved switches. */
    public static void applyPreset(String name, List<StatPanel.Section> all) {
        // Leaving Custom for a fixed preset: keep your current switches so "Custom" brings them back.
        if (!CUSTOM.equals(name) && CUSTOM.equals(activePreset())) saveCustom(all);
        Map<String, Boolean> values = new LinkedHashMap<>();
        if (CUSTOM.equals(name)) {
            List<HudElementLayout> layout = new ArrayList<>();
            for (StatPanel.Section s : all) {
                layout.add(HudElementLayout.read(CUSTOM_CAT, s.id, null, sectionOn(s.id)));
                for (StatPanel.Cell c : s.cells)
                    layout.add(HudElementLayout.read(CUSTOM_CAT, s.id, c.id, itemSwitch(s.id, c.id)));
            }
            values.putAll(HudElementLayout.toStored(layout));
        } else {
            Map<String, Set<String>> p = PRESETS.get(name);
            if (p == null) return;
            for (StatPanel.Section s : all) {
                boolean on = p.containsKey(s.id);
                values.put(s.id, on);
                Set<String> cells = p.get(s.id);
                for (StatPanel.Cell c : s.cells)
                    values.put(s.id + "." + c.id, on && (cells == null || cells.contains(c.id)));
            }
        }
        CompanionConfig.setBools(CAT, values);
        CompanionConfig.setString("ui", "hudPreset", name);
    }

    /** A manual switch in HUD settings: the current layout becomes your Custom preset (and the active one). */
    public static void saveCustom(List<StatPanel.Section> all) {
        List<HudElementLayout> layout = new ArrayList<>();
        for (StatPanel.Section s : all) {
            layout.add(HudElementLayout.ofSection(s.id, sectionOn(s.id)));
            for (StatPanel.Cell c : s.cells) layout.add(HudElementLayout.ofCell(s.id, c.id, itemSwitch(s.id, c.id)));
        }
        Map<String, Boolean> values = HudElementLayout.toStored(layout);
        CompanionConfig.setBools(CUSTOM_CAT, values);
        CompanionConfig.setString("ui", "hudPreset", CUSTOM);
    }

    public static void setSection(String section, boolean on) {
        CompanionConfig.setBool(CAT, section, on);
    }

    public static void setItem(String section, String item, boolean on) {
        CompanionConfig.setBool(CAT, section + "." + item, on);
    }

    private HudLayout() {}
}
