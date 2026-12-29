package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.feature.map.atlas.Alignment;
import com.drtheory.companion.feature.map.atlas.AtlasData;
import com.drtheory.companion.feature.map.atlas.AtlasItem;
import com.drtheory.companion.feature.map.atlas.AtlasLayer;
import com.drtheory.companion.feature.map.atlas.AtlasStore;
import com.drtheory.companion.feature.map.atlas.RegionMode;
import com.drtheory.companion.feature.map.atlas.SubRegions;
import com.drtheory.companion.feature.map.region.api.RegionLayer;
import com.drtheory.companion.ui.Theme;
import java.util.Locale;

/**
 * The region button's state on the client: its mode (Regions: Off / Regions / Sub-Regions, remembered as {@code map.regions.mode}),
 * the Sub-Regions filters (tiers {@code map.regions.t<n>}, alignments {@code map.regions.align.<id>}), the region data (bundled in the
 * jar, see {@link AtlasStore}) and the pulse of a shape picked in the search. Main thread only (the data itself is immutable).
 */
final class MapAtlasState {

    private static final long PULSE_MS = 2000L;
    private static RegionMode mode;
    private static SubRegions.Filter filter;
    private static AtlasItem pulse;
    private static long pulseUntil;

    static synchronized RegionMode mode() {
        if (mode == null) mode = RegionMode.of(CompanionConfig.getString("map", "regions.mode", RegionMode.REGIONS.id));
        return mode == RegionMode.DEV && !MapToolsHook.paintEnabled()
                ? RegionMode.REGIONS
                : mode; // Dev needs the paint tool
    }

    static synchronized void setMode(RegionMode m) {
        mode = m;
        CompanionConfig.setString("map", "regions.mode", m.id);
    }

    static void cycleMode() {
        setMode(mode().next(MapToolsHook.paintEnabled()));
    }

    static synchronized SubRegions.Filter filter() {
        if (filter == null) {
            filter = new SubRegions.Filter();
            for (int t = 1; t <= 5; t++) filter.setTier(t, CompanionConfig.raw("map", "regions.t" + t, true));
            for (Alignment a : Alignment.values())
                filter.setAlign(
                        a,
                        CompanionConfig.raw("map", "regions.align." + a.name().toLowerCase(Locale.ROOT), true));
        }
        return filter;
    }

    static void setTier(int t, boolean on) {
        filter().setTier(t, on);
        CompanionConfig.setMapKey("regions.t" + t, on);
    }

    static void setAlign(Alignment a, boolean on) {
        filter().setAlign(a, on);
        CompanionConfig.setMapKey("regions.align." + a.name().toLowerCase(Locale.ROOT), on);
    }

    /** Whether the layer's outlines are drawn now: the mode's own layer. */
    static boolean draws(AtlasLayer l) {
        return mode().draws(l);
    }

    static boolean any() {
        return mode() != RegionMode.OFF;
    }

    /** Whether an item of a drawn layer passes the filters (only sub-regions are filtered, and only in Sub-Regions mode). */
    static boolean passes(AtlasItem it) {
        if (it.layer() != AtlasLayer.NAMED) return true;
        return filter().passes(info(it), SubRegions.alignmentOf(it));
    }

    /** The tiers of a sub-region item (they ship with the region data). */
    static SubRegions.Info info(AtlasItem it) {
        return it.layer() == AtlasLayer.NAMED ? SubRegions.infoOf(it) : SubRegions.Info.NONE;
    }

    /** The outline colour of an item: a sub-region's is the webapp's (lime for Lawful, else its highest tier), a region's its own. */
    static int colour(AtlasItem it) {
        if (it.layer() == AtlasLayer.NAMED && it.regionOnly())
            return RegionLayer.GENERAL_RGB; // a region's generic part: grey
        if (it.layer() != AtlasLayer.NAMED) return it.colour();
        Alignment align = SubRegions.alignmentOf(it);
        return align == Alignment.LAWFUL
                ? Alignment.LAWFUL.rgb
                : Theme.tierSwatch(Tier.of(SubRegions.anchorTier(info(it))));
    }

    /** The region data (bundled), or null when the jar lacks it. */
    static AtlasData data() {
        return AtlasStore.data();
    }

    // ---- pulse

    static void highlight(AtlasItem it) {
        pulse = it;
        pulseUntil = System.currentTimeMillis() + PULSE_MS;
    }

    /** The item that pulses now, or null. */
    static AtlasItem pulsing(long now) {
        return pulse != null && now < pulseUntil ? pulse : null;
    }

    private MapAtlasState() {}
}
