package com.drtheory.companion.feature.map.model;

import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.feature.map.MapPresets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Layer-mode rules of the map screen that need no screen: the band picker's steps and what a preset locks. */
public final class BandStep {

    private BandStep() {}

    /** Bands that exist among the layers, ascending. */
    public static List<Integer> bands(List<String> layers) {
        List<Integer> out = new ArrayList<>();
        for (String l : layers) {
            Integer b = MapLayers.bandNumber(l);
            if (b != null) out.add(b);
        }
        Collections.sort(out);
        return out;
    }

    /**
     * The next existing band above ({@code dir > 0}) or below the current layer's band (or the player's, off a band);
     * off a band with none beyond, the nearest one. Null when there is nothing to pick.
     */
    public static Integer pick(List<String> layers, String layer, int playerBand, int dir) {
        Integer cur = MapLayers.bandNumber(layer);
        int from = cur != null ? cur : playerBand;
        List<Integer> bands = bands(layers);
        Integer pick = null;
        for (int b : bands) {
            if (dir > 0 && b > from) {
                pick = b;
                break;
            }
            if (dir < 0 && b < from) pick = b;
        }
        if (pick == null && cur == null && !bands.isEmpty()) { // not on a band: the nearest one
            int best = Integer.MAX_VALUE;
            for (int b : bands)
                if (Math.abs(b - from) < best) {
                    best = Math.abs(b - from);
                    pick = b;
                }
        }
        return pick;
    }

    /** Whether a chip is greyed while a preset is shown (the preset fixes the layer). */
    public static boolean chipLocked(MapPresets.Preset preset, String type, String value) {
        if (preset == null) return false;
        return switch (type) {
            case "mode" ->
                MapPresets.locked(
                        preset,
                        switch (value) {
                            case MapLayers.SURFACE -> MapPresets.Control.SURFACE;
                            case MapLayers.CAVE -> MapPresets.Control.CAVES;
                            default -> MapPresets.Control.AUTO;
                        });
            case "up", "down" -> MapPresets.locked(preset, MapPresets.Control.BAND_STEP);
            default -> false;
        };
    }

    /** The drop-down's rows: a "None" row first while a preset is shown, then the presets. */
    public static List<String> presetRows(MapPresets.Preset active, String world) {
        List<String> rows = new ArrayList<>();
        if (active != null) rows.add("None (clear)");
        for (MapPresets.Preset p : MapPresets.of(world)) rows.add(p.name());
        return rows;
    }
}
