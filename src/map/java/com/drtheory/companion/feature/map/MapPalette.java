package com.drtheory.companion.feature.map;

/**
 * The map's look, all tuning in this class. Pure maths on 0xRRGGBB ints, no Minecraft types. Base colours come from the
 * blocks' real textures ({@code BlockTextures}); this class only grades and lights them:
 * <ul>
 * <li>{@link #style}: saturation and contrast around mid grey ({@link #SATURATION}, {@link #CONTRAST}, 1.0 = unchanged);</li>
 * <li>{@link #land}: hillshade with the light from the north-west. Each column is compared with its north and west
 *     neighbour (height difference, clamped to +-{@link #SLOPE_CLAMP}); higher than them = facing the light = brighter.
 *     Factor = 1 + clamp((dNorth + dWest) * {@link #LIGHT_STRENGTH}, +-{@link #LIGHT_MAX}), so it stays soft;</li>
 * <li>{@link #waterOverBed}: water is see-through: the bed colour blended with the water colour by depth, from
 *     {@link #WATER_OPACITY_SHALLOW} at 1 block to {@link #WATER_OPACITY_DEEP} at {@link #WATER_DEPTH_FULL} blocks.</li>
 * <li>{@link #cave}: a cave / band floor: the same hillshade, darkened by how far the floor lies below the roof or the
 *     slice's ceiling ({@link #CAVE_DARKEST} at {@link #CAVE_DEPTH_FULL} blocks and beyond), so deeper reads as deeper;</li>
 * <li>{@link #wall}: a band column whose ceiling is solid: flat dark rock, a little lighter where it borders open space.</li>
 * </ul>
 * Results are opaque ARGB.
 */
public final class MapPalette {

    public static final double SATURATION = 1.05, CONTRAST = 1.05;
    public static final double LIGHT_STRENGTH = 0.07, LIGHT_MAX = 0.28;
    public static final int SLOPE_CLAMP = 4;
    public static final double WATER_OPACITY_SHALLOW = 0.40, WATER_OPACITY_DEEP = 0.95;
    public static final int WATER_DEPTH_FULL = 14;
    public static final double CAVE_DARKEST = 0.45;
    public static final int CAVE_DEPTH_FULL = 96;

    public static final int WALL_RGB = 0x20232A, WALL_EDGE_RGB = 0x3B414D;

    /** Opaque ARGB of a wall column; {@code edge} = it borders a column that isn't a wall. */
    public static int wall(boolean edge) {
        return 0xFF000000 | (edge ? WALL_EDGE_RGB : WALL_RGB);
    }

    /** Saturation, then contrast about mid grey. */
    public static int style(int rgb) {
        double r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        double luma = 0.299 * r + 0.587 * g + 0.114 * b;
        r = luma + (r - luma) * SATURATION;
        g = luma + (g - luma) * SATURATION;
        b = luma + (b - luma) * SATURATION;
        r = 128 + (r - 128) * CONTRAST;
        g = 128 + (g - 128) * CONTRAST;
        b = 128 + (b - 128) * CONTRAST;
        return (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
    }

    /** Hillshade brightness factor from the height differences (this column minus north / west neighbour). */
    public static double lightFactor(int dNorth, int dWest) {
        double slope = clampSlope(dNorth) + clampSlope(dWest);
        return 1.0 + Math.max(-LIGHT_MAX, Math.min(LIGHT_MAX, slope * LIGHT_STRENGTH));
    }

    private static int clampSlope(int d) {
        return Math.max(-SLOPE_CLAMP, Math.min(SLOPE_CLAMP, d));
    }

    /** Opaque ARGB for a land column of the given block colour. */
    public static int land(int rgb, int dNorth, int dWest) {
        return scale(style(rgb), lightFactor(dNorth, dWest));
    }

    /** Brightness factor of a floor {@code depth} blocks below the surface: 1.0 at the surface down to {@link #CAVE_DARKEST}. */
    public static double caveFactor(int depth) {
        double t = Math.min(1.0, Math.max(0, depth) / (double) CAVE_DEPTH_FULL);
        return 1.0 - (1.0 - CAVE_DARKEST) * t;
    }

    /** Opaque ARGB for a cave floor: {@link #land} shading times {@link #caveFactor}. */
    public static int cave(int rgb, int dNorth, int dWest, int depth) {
        return scale(style(rgb), lightFactor(dNorth, dWest) * caveFactor(depth));
    }

    /** Share of the water colour in the result for a water depth in blocks (1 = just the surface block). */
    public static double waterOpacity(int depth) {
        double t = Math.min(1.0, Math.max(0, depth - 1) / (double) (WATER_DEPTH_FULL - 1));
        return WATER_OPACITY_SHALLOW + (WATER_OPACITY_DEEP - WATER_OPACITY_SHALLOW) * t;
    }

    /** Opaque ARGB for water over its bed: {@code bed * (1 - a) + water * a}, a = {@link #waterOpacity}. No light shading. */
    public static int waterOverBed(int bedRgb, int waterRgb, int depth) {
        double a = waterOpacity(depth);
        int bed = style(bedRgb), w = style(waterRgb);
        int r = clamp(((bed >> 16) & 0xFF) * (1 - a) + ((w >> 16) & 0xFF) * a);
        int g = clamp(((bed >> 8) & 0xFF) * (1 - a) + ((w >> 8) & 0xFF) * a);
        int b = clamp((bed & 0xFF) * (1 - a) + (w & 0xFF) * a);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** An opaque ARGB with its colour multiplied by {@code f}. */
    public static int shade(int argb, double f) {
        return scale(argb & 0xFFFFFF, f);
    }

    private static int scale(int rgb, double f) {
        return 0xFF000000
                | (clamp(((rgb >> 16) & 0xFF) * f) << 16)
                | (clamp(((rgb >> 8) & 0xFF) * f) << 8)
                | clamp((rgb & 0xFF) * f);
    }

    private static int clamp(double v) {
        return (int) Math.max(0, Math.min(255, Math.round(v)));
    }

    private MapPalette() {}
}
