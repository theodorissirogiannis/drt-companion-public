package com.drtheory.companion.feature.map;

import java.util.List;

/**
 * The three places the map draws a tile from, in display order: {@link #CAPTURE} (a clean capture of the viewed world,
 * the active one or else the newest on disk) over {@link #PACK} (the read-only {@code drt-map-pack.zip}) over
 * {@link #LIVE} (what this install has seen). Per tile the first source that has the tile is on top; inside a tile a
 * transparent pixel (alpha 0 = nothing seen there) falls through to the next source, so live exploration fills the
 * holes of a pack. The screen gets this by drawing the sources bottom-first ({@link #drawOrder()}); {@link #pixel} is the
 * same rule for a single pixel (cursor readout, tests). Pure.
 */
public enum MapSource {
    CAPTURE("capture", 0xF59E0B),
    PACK("pack", 0xA78BFA),
    LIVE("live", 0x34D399);

    public final String label;
    /** Colour of the "Show sources" mark and legend (RGB). */
    public final int rgb;

    MapSource(String label, int rgb) {
        this.label = label;
        this.rgb = rgb;
    }

    /** Sources bottom first: the order to draw them in so the display order wins. */
    public static List<MapSource> drawOrder() {
        return List.of(LIVE, PACK, CAPTURE);
    }

    /** The source a tile (or pixel) comes from: the first of capture, pack, live that has it; null = none. */
    public static MapSource top(boolean inCapture, boolean inPack, boolean inLive) {
        return inCapture ? CAPTURE : inPack ? PACK : inLive ? LIVE : null;
    }

    /** One pixel from three sources: the first that is not transparent, else 0. */
    public static int pixel(int capture, int pack, int live) {
        if ((capture >>> 24) != 0) return capture;
        if ((pack >>> 24) != 0) return pack;
        return (live >>> 24) != 0 ? live : 0;
    }

    /** Which source {@link #pixel} takes the pixel from; null = all transparent. */
    public static MapSource pixelSource(int capture, int pack, int live) {
        return top((capture >>> 24) != 0, (pack >>> 24) != 0, (live >>> 24) != 0);
    }
}
