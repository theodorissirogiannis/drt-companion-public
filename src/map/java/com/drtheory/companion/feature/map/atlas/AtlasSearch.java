package com.drtheory.companion.feature.map.atlas;

import com.drtheory.companion.feature.map.MapSearch.Candidate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** The names of regions and sub-regions the map screen's search can find (kind {@code atlas:<layer id>}); only the layers the predicate accepts. Pure. */
public final class AtlasSearch {

    public static final String KIND = "atlas:";

    public static List<Candidate> candidates(AtlasData data, String world, Predicate<AtlasLayer> on) {
        List<Candidate> out = new ArrayList<>();
        if (data == null || world == null) return out;
        for (AtlasLayer l : AtlasLayer.values()) {
            if (!on.test(l)) continue;
            for (AtlasItem it : data.items(world, l))
                if (it.primary() && !it.regionOnly())
                    out.add(new Candidate(KIND + l.id, it.name(), detail(it), it.x(), it.z(), false));
        }
        return out;
    }

    /** "Sub-region, Tier 2, Wilderness" / "Region". */
    static String detail(AtlasItem it) {
        StringBuilder sb = new StringBuilder(
                switch (it.layer()) {
                    case MAJOR -> "Region";
                    case NAMED -> "Sub-region";
                });
        if (it.tier() > 0) sb.append(", Tier ").append(it.tier());
        Alignment a = SubRegions.alignmentOf(it);
        if (a != null) sb.append(", ").append(a.label);
        return sb.toString();
    }

    /** The layer of an atlas candidate, or null for anything else. */
    public static AtlasLayer layerOf(Candidate c) {
        return c.kind().startsWith(KIND) ? AtlasLayer.byId(c.kind().substring(KIND.length())) : null;
    }

    private AtlasSearch() {}
}
