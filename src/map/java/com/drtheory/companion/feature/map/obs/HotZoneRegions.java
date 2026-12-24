package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.feature.map.atlas.AtlasData;
import com.drtheory.companion.feature.map.atlas.AtlasLoader;
import com.drtheory.companion.feature.map.atlas.AtlasRegion;
import java.util.ArrayList;
import java.util.List;

/** The names of the overworld's regions in the bundled region data: what the hot-zone header's region is checked against. */
public final class HotZoneRegions {

    /** Every region name of Andalucia and Avalon; empty without the data (the hot zone then accepts any name). */
    public static List<String> names() {
        List<String> out = new ArrayList<>();
        AtlasData d = AtlasLoader.load();
        if (d != null) {
            for (String w : new String[] {MapWorld.ANDALUCIA, MapWorld.AVALON})
                for (AtlasRegion r : d.regions(w)) out.add(r.name());
        }
        return out;
    }

    private HotZoneRegions() {}
}
