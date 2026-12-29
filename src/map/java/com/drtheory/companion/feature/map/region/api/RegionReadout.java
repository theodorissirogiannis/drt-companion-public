package com.drtheory.companion.feature.map.region.api;

import com.drtheory.companion.feature.map.model.ReadoutText;
import com.drtheory.companion.feature.map.region.RegionDev;
import com.drtheory.companion.feature.map.region.RegionDevHover;
import com.drtheory.companion.feature.map.region.RegionDevStore;
import com.drtheory.companion.feature.map.region.RegionLookup;
import com.drtheory.companion.feature.map.region.RegionMerge;
import com.drtheory.companion.feature.map.region.RegionPaint;
import com.drtheory.companion.feature.map.region.RegionRangeFeed;
import java.util.List;

/** The region parts of the map's cursor readout line and the development view's hover, as text. */
public final class RegionReadout {

    private static final int REGION_RADIUS = 8;

    /**
     * The region part of the readout line at a block: the development view's region ({@code dev}), or the observed /
     * painted region; {@code ry} is the height band's lowest y, or null for all heights.
     */
    public static String text(String world, int bx, int bz, Integer ry, boolean dev) {
        if (dev) {
            RegionPaint.Entry de = RegionDevStore.get(world).paint().lookup(bx >> 4, bz >> 4, null);
            List<RegionPaint.Entry> des = RegionDevStore.get(world).paint().lookupAll(bx >> 4, bz >> 4, null);
            String lv = de == null || des.size() > 1 ? "" : RegionRangeFeed.text(world, de.area(), de.subregion());
            return ReadoutText.devRegion(de == null ? null : RegionDevHover.names(des), lv);
        }
        RegionMerge.Resolved rk = RegionLookup.at(world, bx, bz, ry, REGION_RADIUS);
        return ReadoutText.region(
                rk.source() == RegionMerge.Source.NONE ? null : rk.label(), rk.source() == RegionMerge.Source.PAINTED);
    }

    /** The development view's hover lines at a block (three per region: title, detail, minor); empty where no dev region is. */
    public static List<String> devHover(String world, int bx, int bz, Integer ry) {
        RegionDev dev = RegionDevStore.get(world);
        List<RegionPaint.Entry> es = dev.paint().lookupAll(bx >> 4, bz >> 4, ry);
        if (es.isEmpty()) return List.of();
        return RegionDevHover.lines(es, dev, RegionRangeFeed.live(world));
    }

    /** The label of the painted region or sub-region at a block, or null when nothing is painted there. */
    public static String paintedLabel(String world, int bx, int by, int bz) {
        return RegionLookup.paintedLabel(world, bx, by, bz);
    }

    /** The level ranges of a region (sub null) or sub-region as text: the development view's live ones, else the baked ones. */
    public static String levelsText(String world, String region, String sub) {
        return RegionRangeFeed.text(world, region, sub);
    }

    private RegionReadout() {}
}
