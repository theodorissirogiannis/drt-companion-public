package com.drtheory.companion.feature.map.view;

import net.minecraft.client.Minecraft;

/** Small texts several map overlays share: the distance from the player and how long ago something happened. */
public final class MapText {

    /** "42 blocks away" from the local player (empty when there is none). */
    public static String distance(double x, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return ""; // no game running (a test)
        return Math.round(Math.hypot(x - mc.player.getX(), z - mc.player.getZ())) + " blocks away";
    }

    public static String ago(long t) {
        if (t <= 0) return "never";
        long s = Math.max(0, (System.currentTimeMillis() - t) / 1000);
        if (s < 90) return s + " s ago";
        if (s < 5400) return s / 60 + " min ago";
        if (s < 172800) return s / 3600 + " h ago";
        return s / 86400 + " days ago";
    }

    private MapText() {}
}
