package com.drtheory.companion.core.domain.world;

import java.util.Collection;

/**
 * Layer names of the map and the choices made on them. Pure (no Minecraft types).
 * <ul>
 * <li>{@value #SURFACE}: what you see from above; {@value #CAVE}: the floor of the first cave under the roof of
 *     each column; {@code band_<n>}: the view straight down from the ceiling of the 16-block slice n = floor(y / 16)
 *     (a wall where the ceiling is solid), written with a sign so the folder names are file-safe and sort sensibly
 *     ({@code band_+13}, {@code band_-2}, {@code band_+0}); see {@link ColumnAnalysis}.</li>
 * <li>{@link #autoLayer}: the layer the map screen's Auto mode shows: the surface while the player is on it, else the
 *     player's band, else the caves layer, else the surface.</li>
 * </ul>
 */
public final class MapLayers {

    public static final String SURFACE = "surface", CAVE = "cave";
    public static final String BAND_PREFIX = "band_";
    /** Height of one band in blocks. */
    public static final int BAND_HEIGHT = 16;

    /** The band a height belongs to: floor(y / 16). */
    public static int bandOf(int y) {
        return Math.floorDiv(y, BAND_HEIGHT);
    }

    public static int bandMinY(int band) {
        return band * BAND_HEIGHT;
    }

    public static int bandMaxY(int band) {
        return band * BAND_HEIGHT + BAND_HEIGHT - 1;
    }

    /** Folder / layer name of a band: {@code band_+13}, {@code band_-2}, {@code band_+0}. */
    public static String bandLayer(int band) {
        return BAND_PREFIX + (band < 0 ? "-" : "+") + Math.abs((long) band);
    }

    public static boolean isBand(String layer) {
        return bandNumber(layer) != null;
    }

    /** The band number of a layer name, or null when it is not a band layer. */
    public static Integer bandNumber(String layer) {
        if (layer == null || !layer.startsWith(BAND_PREFIX) || layer.length() < BAND_PREFIX.length() + 2) return null;
        char sign = layer.charAt(BAND_PREFIX.length());
        if (sign != '+' && sign != '-') return null;
        String digits = layer.substring(BAND_PREFIX.length() + 1);
        if (digits.length() > 6) return null;
        for (int i = 0; i < digits.length(); i++) if (digits.charAt(i) < '0' || digits.charAt(i) > '9') return null;
        int v = Integer.parseInt(digits);
        return sign == '-' ? -v : v;
    }

    /** "Y 208–223" for band 13. */
    public static String bandRange(int band) {
        return "Y " + bandMinY(band) + "–" + bandMaxY(band);
    }

    /** Chip / readout text of a layer. */
    public static String label(String layer) {
        if (SURFACE.equals(layer)) return "Surface";
        if (CAVE.equals(layer)) return "Caves";
        Integer b = bandNumber(layer);
        return b == null ? layer : bandRange(b);
    }

    /**
     * The layer Auto mode shows.
     *
     * @param underground whether the player counts as underground (see {@link UndergroundTracker})
     * @param playerBand  band of the player's feet
     * @param available   layers that have tiles for this world
     */
    public static String autoLayer(boolean underground, int playerBand, Collection<String> available) {
        if (!underground) return SURFACE;
        String band = bandLayer(playerBand);
        if (available.contains(band)) return band;
        if (available.contains(CAVE)) return CAVE;
        return SURFACE;
    }

    /**
     * Whether the player counts as underground for the map in {@code world}: a guild village has only a surface (the buildings' roofs make the
     * light-based reading say "underground" indoors, which would switch the map to height bands that were never scanned there).
     */
    public static boolean undergroundIn(boolean reading, String world) {
        return reading && !MapWorld.isVillage(world);
    }

    /**
     * Whether a world's items show on every layer: Avalon City is one cavern (roof above y 202, floor y 82; the map draws it on
     * the height bands or the caves layer, never on a surface), so the band and caves rules, made for ground with a surface, would
     * hide everything there. Chests, ponds, spawn areas, ores, markers and live mobs of Avalon show whatever layer is viewed.
     */
    public static boolean showsEverywhere(String world) {
        return MapWorld.isInterior(world);
    }

    private MapLayers() {}
}
