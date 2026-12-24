package com.drtheory.companion.feature.map.model;

import com.drtheory.companion.core.domain.world.MapView;

/** Where the map screen's area and the map inside it sit for a given canvas (or game window). Pure layout maths. */
public record MapFrame(int px, int py, int pw, int ph, int vx, int vy, int vw, int vh, boolean twoRows) {

    public static MapFrame of(int width, int height, boolean twoRows) {
        int pw = Math.min(width - 20, 800), ph = Math.min(height - 20, 480);
        int px = (width - pw) / 2, py = (height - ph) / 2;
        return new MapFrame(
                px, py, pw, ph, px + 6, py + 24, pw - 12, ph - 24 - 52 - (twoRows ? ChipBar.ROW_H : 0), twoRows);
    }

    /** The room above the map inside the canvas (the host draws the tabs above it). */
    public static final int CANVAS_TOP = 4;

    /**
     * The layout inside the map screen's canvas of {@code width} x {@code height} (local coordinates, origin top left): the area is the
     * canvas, the map a 6 px margin inside it, with the chip rows, the readout and the menu row below. The host draws the tabs above
     * the canvas and the Close button below it.
     */
    public static MapFrame ofCanvas(int width, int height, boolean twoRows) {
        int w = Math.max(width, 0), h = Math.max(height, 0);
        int vh = Math.max(0, h - CANVAS_TOP - 52 - (twoRows ? ChipBar.ROW_H : 0));
        return new MapFrame(0, 0, w, h, 6, CANVAS_TOP, Math.max(0, w - 12), vh, twoRows);
    }

    /** Percent of the full map's width and height the faded, moving map keeps. */
    public static final int COMPACT_PERCENT = 60;
    /** The gap between the compact map and the window's edges. */
    public static final int COMPACT_MARGIN = 8;

    /**
     * The size of the map as it shows while the player moves with it open: {@value #COMPACT_PERCENT} % of {@code full}'s map area.
     * The canvas of that size sits in the bottom right corner, {@value #COMPACT_MARGIN} px from the edges.
     */
    public static MapFrame compactOf(MapFrame full) {
        int vw = full.vw() * COMPACT_PERCENT / 100, vh = full.vh() * COMPACT_PERCENT / 100;
        return sized(vw, vh);
    }

    /** A map with no menu around it, filling a canvas of {@code vw} x {@code vh} (local coordinates). */
    public static MapFrame sized(int vw, int vh) {
        return new MapFrame(0, 0, vw, vh, 0, 0, vw, vh, false);
    }

    public double vcx() {
        return vx + vw / 2.0;
    }

    public double vcz() {
        return vy + vh / 2.0;
    }

    public boolean inMap(double x, double y) {
        return x >= vx && x < vx + vw && y >= vy && y < vy + vh;
    }

    /** The y of the cursor readout line above the bottom bar. */
    public int readoutY() {
        return py + ph - 24 - 14 - (twoRows ? ChipBar.ROW_H : 0);
    }

    /** Zooms in around the map centre until the zoom reaches {@code zoom} (or the closest step). */
    public void zoomInTo(MapView view, double zoom) {
        while (view.zoom() < zoom && view.zoomAt(1, vcx(), vcz(), vcx(), vcz())) {
            /* zoom steps around the centre */
        }
    }

    /** Centres on the box and zooms to the largest step that shows all of it (a margin of 24 px). */
    public void fitBounds(MapView view, double minX, double minZ, double maxX, double maxZ) {
        view.setCx((minX + maxX) / 2);
        view.setCz((minZ + maxZ) / 2);
        double target = MapView.fitZoom(maxX - minX, maxZ - minZ, vw, vh, 24);
        for (int i = 0; i < 12 && view.zoom() < target && view.zoomAt(1, vcx(), vcz(), vcx(), vcz()); i++) {
            /* zoom steps around the centre */
        }
        for (int i = 0; i < 12 && view.zoom() > target && view.zoomAt(-1, vcx(), vcz(), vcx(), vcz()); i++) {
            /* zoom steps around the centre */
        }
    }
}
