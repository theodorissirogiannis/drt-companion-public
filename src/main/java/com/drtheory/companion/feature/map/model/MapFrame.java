package com.drtheory.companion.feature.map.model;

import com.drtheory.companion.feature.map.MapView;

/** Where the map screen's window and the map area inside it sit for a given game window. Pure layout maths. */
public record MapFrame(int px, int py, int pw, int ph, int vx, int vy, int vw, int vh, boolean twoRows) {

    public static MapFrame of(int width, int height, boolean twoRows) {
        int pw = Math.min(width - 20, 800), ph = Math.min(height - 20, 480);
        int px = (width - pw) / 2, py = (height - ph) / 2;
        return new MapFrame(
                px, py, pw, ph, px + 6, py + 24, pw - 12, ph - 24 - 52 - (twoRows ? ChipBar.ROW_H : 0), twoRows);
    }

    /** Percent of the full map's width and height the faded, moving map keeps. */
    public static final int COMPACT_PERCENT = 60;
    /** The gap between the compact map and the window's edges. */
    public static final int COMPACT_MARGIN = 8;

    /**
     * The map as it shows while the player moves with it open: {@value #COMPACT_PERCENT} % of {@code full}'s map area, in the bottom
     * right corner of a window of {@code width} x {@code height}, with no menu around it.
     */
    public static MapFrame compact(int width, int height, MapFrame full) {
        int vw = full.vw() * COMPACT_PERCENT / 100, vh = full.vh() * COMPACT_PERCENT / 100;
        int vx = width - COMPACT_MARGIN - vw, vy = height - COMPACT_MARGIN - vh;
        return new MapFrame(vx, vy, vw, vh, vx, vy, vw, vh, false);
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
