package com.drtheory.companion.feature.map.obs.places.api;

/** One NPC the map knows (bundled or remembered): its name, role ("Vendor", "Guild NPC"), position and sub-region (null = unknown). Pure. */
public record Npc(String name, String role, double x, double y, double z, String subRegion) {

    /** Two sightings of the same NPC lie within this many blocks (x / z). */
    public static final double NEAR = 4.0;

    public boolean near(double ox, double oz) {
        return Math.hypot(x - ox, z - oz) <= NEAR;
    }
}
