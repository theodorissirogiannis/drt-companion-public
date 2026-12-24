package com.drtheory.companion.feature.map.atlas;

/** One major region of the manifest's {@code regions[]}: its name and bounds (for the Region drop-down), and the map world it was baked for (null: decided by position). */
public record AtlasRegion(
        String name, double minX, double minZ, double maxX, double maxZ, double cx, double cz, String world) {
    public AtlasRegion(String name, double minX, double minZ, double maxX, double maxZ, double cx, double cz) {
        this(name, minX, minZ, maxX, maxZ, cx, cz, null);
    }
}
