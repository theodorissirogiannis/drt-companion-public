package com.drtheory.companion.feature.map;

/**
 * Whether a live mob shows on the minimap. The minimap's height band follows your eyes, so a mob near the band's top edge
 * would drop out and come back as you walk over a slope; a mob within {@value #NEAR_Y} blocks of your own height is therefore
 * always shown, whatever the band says. Pure.
 */
public final class MobVisibility {

    public static final double NEAR_Y = 24.0;

    /** @param bandShows what the band rule says; {@code mobY} / {@code playerY} block heights */
    public static boolean onMinimap(boolean bandShows, double mobY, double playerY) {
        return bandShows || Math.abs(mobY - playerY) <= NEAR_Y;
    }

    /** A player this many blocks above or below you gets a ▲ / ▼ on the minimap. */
    public static final double SIDE_Y = 10.0;

    /** 1 when {@code otherY} is more than {@link #SIDE_Y} above {@code playerY}, -1 when more than that below, else 0. */
    public static int heightSide(double otherY, double playerY) {
        double d = otherY - playerY;
        return d > SIDE_Y ? 1 : d < -SIDE_Y ? -1 : 0;
    }

    private MobVisibility() {}
}
