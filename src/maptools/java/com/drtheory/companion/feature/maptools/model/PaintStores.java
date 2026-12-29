package com.drtheory.companion.feature.maptools.model;

import com.drtheory.companion.feature.map.atlas.AtlasData;
import com.drtheory.companion.feature.map.region.RegionDev;
import com.drtheory.companion.feature.map.region.RegionGrid;
import com.drtheory.companion.feature.map.region.RegionPaint;
import java.util.List;

/**
 * The stores the Paint regions panel and its bulk edits read and change: the development view, the owner's painting, the
 * sampled region grid and the atlas, and the signal that the development view changed (to be saved). The map screen supplies
 * the real ones, so the panel's logic runs on plain objects in tests.
 */
public interface PaintStores {

    /** The development view of a world. */
    RegionDev dev(String world);

    /** The owner's own painting of a world (the normal view). */
    RegionPaint painted(String world);

    /** The region tab's sampled names in a world. */
    List<RegionGrid.Key> gridKeys(String world);

    /** The wiki outlines. */
    AtlasData atlas();

    /** The development view of a world changed: save it. */
    void changed(String world);
}
