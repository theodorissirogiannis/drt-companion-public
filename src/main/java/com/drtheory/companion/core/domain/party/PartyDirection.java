package com.drtheory.companion.core.domain.party;

/**
 * Where a party member is, from the viewer's side: the angle the party frame's arrow turns to and the coarse world position the
 * place line is named from. Pure (no Minecraft types).
 *
 * <p>Angles are degrees clockwise seen from above, either from straight ahead of the camera ({@code relative}) or in the game's
 * yaw convention ({@code yaw}: 0 faces south (+z), 90 west (-x), 180 north). A heading {@code yaw} points along
 * {@code (-sin yaw, cos yaw)} in (x, z).
 *
 * <p>DR prints a far member's distance with one of eight arrow glyphs ({@code arrow_0} .. {@code arrow_7}). The arrow is
 * relative to where the viewer faces (it differs for the same member while the viewer turns), so its heading is the camera yaw plus
 * the glyph's angle; that is good to half a step, 22.5 degrees, so one glyph alone only gives a sector; {@link PartyTriangulation} narrows it by intersecting the sectors seen while the viewer turns. The glyph
 * order is {@link #GLYPH_STEP} degrees counter-clockwise per index from straight ahead (arrow_0 ahead, arrow_1 ahead-left,
 * arrow_4 behind); it is read off a few recorded sightings, and {@link PartyTriangulation} also tries the mirrored order and keeps the one that fits.
 */
public final class PartyDirection {

    /** Degrees between two neighbouring arrow glyphs; the glyphs turn counter-clockwise (arrow_1 is ahead and to the left). */
    public static final double GLYPH_STEP = -45;

    /** The number of arrow glyphs DR draws. */
    public static final int GLYPHS = 8;

    private PartyDirection() {}

    /** Degrees clockwise from straight ahead that DR's glyph {@code arrow_<n>} points to, or NaN for an index outside 0..7. */
    public static double glyphAngle(int n) {
        if (n < 0 || n >= GLYPHS) return Double.NaN;
        return normalize(n * GLYPH_STEP);
    }

    /** The yaw (0 faces south, clockwise) of the direction from a point to another, in [0, 360). */
    public static double yawTo(double fromX, double fromZ, double toX, double toZ) {
        return normalize(Math.toDegrees(Math.atan2(-(toX - fromX), toZ - fromZ)));
    }

    /** Degrees clockwise from where the camera faces to a world heading, in [0, 360). */
    public static double relative(double headingYaw, double cameraYaw) {
        return normalize(headingYaw - cameraYaw);
    }

    /**
     * The angle a sprite that points right (+x on screen) is rotated by, in radians clockwise on screen, so that it points
     * {@code relative} degrees clockwise from straight up (ahead).
     */
    public static float spriteRadians(double relative) {
        return (float) Math.toRadians(relative - 90);
    }

    /** {x, z} that lies {@code distance} blocks from the viewer, {@code relative} degrees clockwise from where the camera faces. */
    public static double[] along(double meX, double meZ, double cameraYaw, double relative, double distance) {
        double yaw = Math.toRadians(cameraYaw + relative);
        return new double[] {meX - Math.sin(yaw) * distance, meZ + Math.cos(yaw) * distance};
    }

    /**
     * Whether a member is in the viewer's world: its entity is loaded here, DR printed a distance (it measures none across worlds), or
     * DR drew a health bar (a member in another world has the white unknown bar and no distance).
     */
    public static boolean sameWorld(boolean entityLoaded, int distance, boolean knownHealth) {
        return entityLoaded || distance >= 0 || knownHealth;
    }

    private static double normalize(double deg) {
        double d = deg % 360;
        return d < 0 ? d + 360 : d;
    }
}
