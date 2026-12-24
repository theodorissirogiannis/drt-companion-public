package com.drtheory.companion.feature.map.model;

import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.core.domain.world.MapView;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.feature.map.AutoLayers;
import com.drtheory.companion.feature.map.MapPresets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the map screen shows: the viewed world, its layer mode and the layer drawn, the layers that exist, the active
 * preset and its view. Pan and zoom per world, and the mode per world, are remembered while the game runs. Everything
 * the screen or the game knows comes in through {@link Env}.
 */
public final class MapNav {

    /** The game side: where the player is, which layers exist and what to do when the shown tiles change. */
    public interface Env {
        /** The world the player is in, or null. */
        String playerWorld();

        boolean underground();

        int playerBand();

        /** The player's x, y, z, or null without a player. */
        double[] playerPos();

        List<String> layersOf(String world);

        MapView newView(String world);

        /** Centres on the box and zooms to show all of it. */
        void fit(double minX, double minZ, double maxX, double maxZ);

        /** The world, layer or preset view changed: reload the tile lists. */
        void changed();
    }

    private static final Map<String, MapView> VIEWS = new HashMap<>();
    private static final Map<String, String> MODES = new HashMap<>();
    private static String lastWorld = MapWorld.ANDALUCIA;

    private final Env env;
    private final AutoLayers.Picker autoLayers;
    private String world, layer, mode, modeBeforePreset;
    private int lastAutoKey = Integer.MIN_VALUE;
    private MapView view;
    private List<String> layers = List.of(MapLayers.SURFACE);
    private MapPresets.Preset preset;
    private MapPresets.View presetView;

    public MapNav(Env env, AutoLayers.Picker autoLayers) {
        this.env = env;
        this.autoLayers = autoLayers;
    }

    public static String lastWorld() {
        return lastWorld;
    }

    public String world() {
        return world;
    }

    public String layer() {
        return layer;
    }

    public String mode() {
        return mode;
    }

    public MapView view() {
        return view;
    }

    public List<String> layers() {
        return layers;
    }

    public MapPresets.Preset preset() {
        return preset;
    }

    public MapPresets.View presetView() {
        return presetView;
    }

    public void setLayers(List<String> now) {
        layers = now;
    }

    public void setWorld(String w) {
        world = w;
        lastWorld = w;
        preset = null; // a preset belongs to the Andalucia map: switching world is a clear
        presetView = null;
        layers = env.layersOf(w);
        mode = MODES.getOrDefault(
                w,
                MapWorld.isInterior(w) || autoLayers.has(w)
                        ? ChipBar.AUTO
                        : MapLayers.SURFACE); // a world with an Auto default opens on Auto
        layer = effectiveLayer();
        view = VIEWS.computeIfAbsent(w, env::newView);
        env.changed();
    }

    /** The layer drawn: the chosen one, or in Auto the world's Auto default (by where the player is), else what {@link MapLayers#autoLayer} picks. */
    String effectiveLayer() {
        if (!ChipBar.AUTO.equals(mode)) return mode;
        boolean here = world != null && world.equals(env.playerWorld());
        double[] pos = env.playerPos();
        String def = autoLayers.pick(
                world,
                here && pos != null,
                pos == null ? 0 : pos[0],
                pos == null ? 0 : pos[1],
                pos == null ? 0 : pos[2],
                layers);
        if (def != null) return def;
        return MapLayers.autoLayer(here && (env.underground() || MapWorld.isInterior(world)), env.playerBand(), layers);
    }

    private int autoKey() {
        return (env.underground() || MapWorld.isInterior(world) ? 1 : 0) + 2 * env.playerBand();
    }

    /** Re-evaluates the layer (Auto follows the player); reloads the tile list when it changed. */
    public void updateLayer() {
        int key = ChipBar.AUTO.equals(mode) ? autoKey() : Integer.MIN_VALUE;
        if (key != lastAutoKey) {
            lastAutoKey = key;
            if (key != Integer.MIN_VALUE) env.changed();
        }
        String eff = effectiveLayer();
        if (!eff.equals(layer)) {
            layer = eff;
            env.changed();
        }
    }

    public void setMode(String m) {
        mode = m;
        MODES.put(world, m);
        lastAutoKey = Integer.MIN_VALUE;
        layer = effectiveLayer();
        env.changed();
    }

    /** Shows a view of the preset: one area, or two bands merged (the layer of the top one drives the overlays). */
    public void showView(MapPresets.View v) {
        presetView = v;
        mode = v.top().layer(); // the remembered per-world mode is not touched
        lastAutoKey = Integer.MIN_VALUE;
        layer = effectiveLayer();
        env.changed();
    }

    /** Switches to the preset's layer, fits its bounding box and shows only the area inside its outline. */
    public void selectPreset(MapPresets.Preset p) {
        if (preset == null) modeBeforePreset = mode;
        preset = p;
        int[] b = p.bbox();
        env.fit(b[0], b[1], b[2], b[3]);
        showView(p.defaultView());
    }

    public void clearPreset() {
        if (preset == null) return;
        preset = null;
        presetView = null;
        String back = modeBeforePreset == null ? MapLayers.SURFACE : modeBeforePreset;
        modeBeforePreset = null;
        setMode(back);
    }

    /** The drop-down's choice: row 0 clears while a preset is shown, the others pick a preset. */
    public void choosePreset(int row) {
        if (preset != null) {
            if (row == 0) {
                clearPreset();
                return;
            }
            row--;
        }
        selectPreset(MapPresets.of(world).get(row));
    }

    /** Selects the next existing band above (dir &gt; 0) or below the current one (or the player's, off a band). */
    public void stepBand(int dir) {
        if (preset != null) { // locked to the preset's layer: only a two-band preset toggles between its own bands
            MapPresets.View next = preset.step(presetView, dir); // lower band alone, both merged, upper band alone
            if (next != null) showView(next);
            return;
        }
        Integer pick = BandStep.pick(layers, layer, env.playerBand(), dir);
        if (pick != null) setMode(MapLayers.bandLayer(pick));
    }

    /** Whether a screen point of the map is outside the active preset's outline (always false without a preset). */
    public boolean outsidePreset(double sx, double sy, double vcx, double vcz) {
        return presetView != null && !presetView.contains(view.worldX(sx, vcx), view.worldZ(sy, vcz));
    }
}
