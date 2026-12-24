package com.drtheory.companion.feature.map.markers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Groups markers that would pile up on screen at far zoom: the map is cut into square cells of {@value #CELL_PX} px
 * and the markers in one cell become one cluster (drawn at their mean position with a count badge). From
 * {@value #MAX_ZOOM} px per block on (and when a cell holds one marker) nothing is merged. Pure maths, deterministic
 * (input order kept).
 */
public final class MarkerCluster {

    public static final int CELL_PX = 22;
    public static final double MAX_ZOOM = 0.5;

    /** One or more markers drawn as one icon at ({@code x}, {@code z}), the mean position of its members. */
    public record Cluster(double x, double z, List<Marker> members) {
        public boolean single() {
            return members.size() == 1;
        }
    }

    public static List<Cluster> cluster(List<Marker> markers, double zoom) {
        List<Cluster> out = new ArrayList<>();
        if (zoom >= MAX_ZOOM) {
            for (Marker m : markers) out.add(new Cluster(m.x(), m.z(), List.of(m)));
            return out;
        }
        double cell = CELL_PX / zoom;
        Map<Long, List<Marker>> cells = new LinkedHashMap<>();
        for (Marker m : markers) {
            long cx = (long) Math.floor(m.x() / cell), cz = (long) Math.floor(m.z() / cell);
            cells.computeIfAbsent(cx * 4_000_003L + cz, k -> new ArrayList<>()).add(m);
        }
        for (List<Marker> l : cells.values()) {
            double sx = 0, sz = 0;
            for (Marker m : l) {
                sx += m.x();
                sz += m.z();
            }
            out.add(new Cluster(sx / l.size(), sz / l.size(), l));
        }
        return out;
    }

    private MarkerCluster() {}
}
