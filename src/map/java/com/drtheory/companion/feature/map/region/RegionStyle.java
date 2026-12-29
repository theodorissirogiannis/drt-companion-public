package com.drtheory.companion.feature.map.region;

import java.util.ArrayList;
import java.util.List;

/** Outline styles of the development view (plan region-dev-view D10): a Landmark's outline is dashed so it reads apart from a sub-region's. Pure. */
public final class RegionStyle {

    /** Splits axis-aligned outline segments into dashes {@code on} blocks long with {@code off} blocks between, each segment starting with a dash. */
    public static List<RegionGrid.Seg> dashed(List<RegionGrid.Seg> segs, int on, int off) {
        List<RegionGrid.Seg> out = new ArrayList<>();
        for (RegionGrid.Seg s : segs) {
            boolean horizontal = s.z0() == s.z1();
            int a = horizontal ? s.x0() : s.z0(), b = horizontal ? s.x1() : s.z1();
            for (int p = a; p < b; p += on + off) {
                int e = Math.min(p + on, b);
                out.add(
                        horizontal
                                ? new RegionGrid.Seg(p, s.z0(), e, s.z1())
                                : new RegionGrid.Seg(s.x0(), p, s.x1(), e));
            }
        }
        return out;
    }

    private RegionStyle() {}
}
