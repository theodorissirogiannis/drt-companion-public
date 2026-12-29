package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.feature.map.atlas.AtlasData;
import com.drtheory.companion.feature.map.atlas.AtlasStore;
import com.drtheory.companion.feature.map.atlas.SubRegions;
import com.drtheory.companion.feature.map.obs.SubRegionDensities;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnLayer;
import com.drtheory.companion.feature.map.region.api.RegionReadout;
import com.drtheory.companion.feature.map.waypoints.api.Waypoints;
import com.drtheory.companion.platform.wiki.WikiEnv;
import com.drtheory.companion.ui.ScaledText;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;

/** The wiki window's link to the game: the font, the waypoints' text, the map's level ranges and the live densities. */
public final class WikiHost implements WikiEnv {

    private final Font font;
    private Map<String, SubRegionDensities.Result> live;
    private long liveVersion;

    public WikiHost(Font font) {
        this.font = font;
    }

    @Override
    public int width(String s) {
        return font.width(s);
    }

    @Override
    public List<String> wrap(String s, int maxWidth) {
        return ScaledText.wrap(font, s, maxWidth);
    }

    @Override
    public float textScale() {
        return ScaledText.TEXT;
    }

    @Override
    public String coords(WorldCatalog.Place p) {
        return Waypoints.coords(p);
    }

    @Override
    public boolean isMarked(WorldCatalog.Place p) {
        return Waypoints.isActive(p);
    }

    @Override
    public void toggleMark(WorldCatalog.Place p) {
        Waypoints.toggle(p);
    }

    /** The level ranges of a region (sub null) or sub-region: the development view's live, else the baked ones ({@link RegionRangeFeed}). */
    @Override
    public String levelText(String region, String sub) {
        String world = "avalon".equalsIgnoreCase(region) ? MapWorld.AVALON : MapWorld.ANDALUCIA;
        return RegionReadout.levelsText(world, region, sub);
    }

    @Override
    public List<TierDensity> parseTiers(String tiers) {
        List<TierDensity> out = new ArrayList<>();
        for (SubRegions.TierDensity td : SubRegions.parseTiers(tiers))
            out.add(new TierDensity(td.tier(), td.density()));
        return out;
    }

    @Override
    public int highestTier(String tiers) {
        return SubRegions.highestTier(tiers);
    }

    @Override
    public Live liveDensity(String subName, int bundledSamples) {
        SubRegionDensities.Result r = SubRegionDensities.better(liveDensities(), subName, bundledSamples);
        return r == null ? null : new Live(r.tiers(), r.samples());
    }

    /** The player's own sampled densities per sub-region (from the spawn areas of both worlds), rebuilt when the saved areas change. */
    private Map<String, SubRegionDensities.Result> liveDensities() {
        long v = SpawnLayer.version(MapWorld.ANDALUCIA) * 31 + SpawnLayer.version(MapWorld.AVALON);
        if (live == null || v != liveVersion) {
            Map<String, Map<Integer, Integer>> levels = new HashMap<>();
            AtlasData d = AtlasStore.data();
            for (String w : new String[] {MapWorld.ANDALUCIA, MapWorld.AVALON})
                SubRegionDensities.accumulate(d, w, SpawnLayer.areas(w), levels);
            live = SubRegionDensities.results(levels);
            liveVersion = v;
        }
        return live;
    }
}
