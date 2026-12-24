package com.drtheory.companion.feature.map.atlas;

import java.util.List;

/** Which atlas shape the mouse is over. Pure. */
public final class AtlasHit {

    /**
     * The shape under the world point: among the polygons that contain it the
     * smallest area wins, so a sub-region beats the region around it; a tie goes to the later layer (sub-region before region).
     */
    public static AtlasItem pick(List<AtlasItem> items, double wx, double wz, double tol) {
        AtlasItem best = null;
        for (AtlasItem it : items) {
            if (!it.hasShape()
                    || wx < it.minX() - tol
                    || wx > it.maxX() + tol
                    || wz < it.minZ() - tol
                    || wz > it.maxZ() + tol) continue;
            if (!AtlasGeom.contains(it.px(), it.pz(), wx, wz)) continue;
            if (best == null
                    || it.area() < best.area()
                    || (it.area() == best.area()
                            && it.layer().ordinal() > best.layer().ordinal())) best = it;
        }
        return best;
    }

    private AtlasHit() {}
}
