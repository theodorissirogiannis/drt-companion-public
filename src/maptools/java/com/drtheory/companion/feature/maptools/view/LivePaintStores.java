package com.drtheory.companion.feature.maptools.view;

import com.drtheory.companion.feature.map.atlas.AtlasData;
import com.drtheory.companion.feature.map.atlas.AtlasStore;
import com.drtheory.companion.feature.map.region.RegionDev;
import com.drtheory.companion.feature.map.region.RegionDevStore;
import com.drtheory.companion.feature.map.region.RegionGrid;
import com.drtheory.companion.feature.map.region.RegionGrids;
import com.drtheory.companion.feature.map.region.RegionPaint;
import com.drtheory.companion.feature.map.region.RegionPaintStore;
import com.drtheory.companion.feature.maptools.model.PaintStores;
import java.util.List;

/** The real stores behind {@link PaintStores}: the saved development view and painting, the sampled grid and the atlas. */
final class LivePaintStores implements PaintStores {

    static final LivePaintStores INSTANCE = new LivePaintStores();

    private LivePaintStores() {}

    @Override
    public RegionDev dev(String world) {
        return RegionDevStore.get(world);
    }

    @Override
    public RegionPaint painted(String world) {
        return RegionPaintStore.get(world);
    }

    @Override
    public List<RegionGrid.Key> gridKeys(String world) {
        return RegionGrids.get(world).keys();
    }

    @Override
    public AtlasData atlas() {
        return AtlasStore.data();
    }

    @Override
    public void changed(String world) {
        RegionDevStore.changed(world);
    }
}
