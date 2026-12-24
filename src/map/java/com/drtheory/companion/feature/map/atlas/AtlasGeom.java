package com.drtheory.companion.feature.map.atlas;

/** Plane geometry on world x / z for the atlas shapes: point in polygon, polygon area, distance to a polyline. Pure. */
public final class AtlasGeom {

    /** Even-odd ray cast: whether (x, z) lies inside the closed polygon. */
    public static boolean contains(double[] px, double[] pz, double x, double z) {
        int n = px.length;
        if (n < 3) return false;
        boolean in = false;
        for (int i = 0, j = n - 1; i < n; j = i++) {
            if ((pz[i] > z) != (pz[j] > z) && x < (px[j] - px[i]) * (z - pz[i]) / (pz[j] - pz[i]) + px[i]) in = !in;
        }
        return in;
    }

    /** The shoelace area (absolute). */
    public static double area(double[] px, double[] pz) {
        int n = px.length;
        if (n < 3) return 0;
        double s = 0;
        for (int i = 0, j = n - 1; i < n; j = i++) s += (px[j] + px[i]) * (pz[j] - pz[i]);
        return Math.abs(s) / 2;
    }

    private AtlasGeom() {}
}
