package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.feature.map.markers.ChestKeyFilter;
import com.drtheory.companion.feature.map.markers.LevelFilter;
import com.drtheory.companion.feature.map.markers.MarkerFilter;
import com.drtheory.companion.feature.map.markers.MarkerGroup;
import com.drtheory.companion.feature.map.obs.ChestKeys;
import com.drtheory.companion.feature.map.obs.SpawnLevels;
import com.drtheory.companion.feature.map.view.MiniMapConfig;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Map;

/** The map's part of the config ({@code map.*}): the marker filters and ranges, the minimap's and the advanced settings' caches. */
public final class MapConfigSection implements CompanionConfig.Extension {

    public static final MapConfigSection INSTANCE = new MapConfigSection();

    @Override
    public void loaded(JsonObject root) {
        AdvancedMapSettings.reload();
        MiniMapConfig.reload();
        if (root.has("map") && root.get("map").isJsonObject())
            root.getAsJsonObject("map").keySet().removeIf(MapConfigKeys::retired);
    }

    @Override
    public void synced() {
        loadMarkerFilter();
    }

    /**
     * Reads the Markers menu's switches ({@code map.markers.<key>}): a group id is a group switch, a key with a dot ({@code elites.t3},
     * {@code chests.food.t2}, {@code ore.coal_ore}, {@code dungeons.<name>}) a leaf; every other key ({@code ov_*}, the old global tier
     * chips {@code t1..t5}) is not the filter's. The old "Pending chests" layer switch ({@code ov_pending}) became the leaf
     * {@code chests.pending} in config version 1 ({@code CompanionConfig}).
     */
    private static void loadMarkerFilter() {
        MarkerFilter.reset();
        for (MarkerGroup g : MarkerGroup.values())
            MarkerFilter.setGroup(g, CompanionConfig.getBool("map", "markers." + g.id, true));
        JsonObject map = CompanionConfig.cat("map");
        for (Map.Entry<String, JsonElement> e : new ArrayList<>(map.entrySet())) {
            String k = e.getKey();
            if (!k.startsWith("markers.") || k.indexOf('.', 8) < 0) continue;
            try {
                if (!e.getValue().getAsBoolean()) MarkerFilter.setLeaf(k.substring(8), false);
            } catch (RuntimeException err) {
                Failures.skipped("CompanionConfig.loadMarkerFilter", err);
            }
        }
        // the chest key ranges: counts as they are, chances in hundredths of a percent (snapped to a step)
        ChestKeyFilter.setCount(
                CompanionConfig.getInt("map", "chestkeys.countLo", 1),
                CompanionConfig.getInt("map", "chestkeys.countHi", 25));
        ChestKeyFilter.setChance(
                ChestKeys.stepOf(CompanionConfig.getInt("map", "chestkeys.chanceLoBp", 125) / 100.0),
                ChestKeys.stepOf(CompanionConfig.getInt("map", "chestkeys.chanceHiBp", 10000) / 100.0));
        // the spawn level ranges of the Mobs and Elites flyouts
        for (MarkerGroup g : LEVEL_GROUPS)
            LevelFilter.set(
                    g,
                    CompanionConfig.getInt("map", "levels." + g.id + "Lo", SpawnLevels.MIN_LEVEL),
                    CompanionConfig.getInt("map", "levels." + g.id + "Hi", SpawnLevels.MAX_LEVEL));
    }

    private static final MarkerGroup[] LEVEL_GROUPS = {MarkerGroup.MOBS, MarkerGroup.ELITES};

    /** Saves the spawn level ranges ({@code map.levels.*}) as they are now; the Markers menu calls it when a slider is let go or reset. */
    public static void saveLevels() {
        for (MarkerGroup g : LEVEL_GROUPS) {
            CompanionConfig.cat("map").addProperty("levels." + g.id + "Lo", LevelFilter.lo(g));
            CompanionConfig.cat("map").addProperty("levels." + g.id + "Hi", LevelFilter.hi(g));
        }
        CompanionConfig.save();
    }

    /** Saves the chest key ranges ({@code map.chestkeys.*}) as they are now; the Chests menu calls it when a slider is let go or reset. */
    public static void saveChestKeys() {
        CompanionConfig.cat("map").addProperty("chestkeys.countLo", ChestKeyFilter.countLo());
        CompanionConfig.cat("map").addProperty("chestkeys.countHi", ChestKeyFilter.countHi());
        CompanionConfig.cat("map").addProperty("chestkeys.chanceLoBp", (int)
                Math.round(ChestKeys.chanceSteps()[ChestKeyFilter.chanceLo()] * 100));
        CompanionConfig.cat("map").addProperty("chestkeys.chanceHiBp", (int)
                Math.round(ChestKeys.chanceSteps()[ChestKeyFilter.chanceHi()] * 100));
        CompanionConfig.save();
    }

    private MapConfigSection() {}
}
