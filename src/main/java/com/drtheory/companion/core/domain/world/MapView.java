package com.drtheory.companion.core.domain.world;

/**
 * Pan and zoom of the fullscreen map, pure maths: the block shown at the centre of the viewport ({@link #cx},
 * {@link #cz}) and a zoom step in pixels per block ({@link #ZOOMS}: 1/8 ... 16, powers of two so close-zoom sprites
 * land on whole pixels). Screen coordinates are GUI pixels; {@code vcx / vcz} is the viewport centre on screen.
 */
public final class MapView {

    private static final double[] ZOOMS = {0.125, 0.25, 0.5, 1, 2, 4, 8, 16};

    /** A copy of {@link #ZOOMS}. */
    public static double[] zooms() {
        return ZOOMS.clone();
    }
    /** From this zoom (pixels per block) on, the map draws block sprites instead of tile pixels. */
    public static final double SPRITE_ZOOM = 4;

    double cx, cz;
    private int zoomIndex = 3;

    public MapView(double cx, double cz) {
        this.cx = cx;
        this.cz = cz;
    }

    public double zoom() {
        return ZOOMS[zoomIndex];
    }

    public double worldX(double sx, double vcx) {
        return cx + (sx - vcx) / zoom();
    }

    public double worldZ(double sz, double vcz) {
        return cz + (sz - vcz) / zoom();
    }

    public double screenX(double wx, double vcx) {
        return vcx + (wx - cx) * zoom();
    }

    public double screenZ(double wz, double vcz) {
        return vcz + (wz - cz) * zoom();
    }

    /** Drags the map by a mouse movement in pixels. */
    public void pan(double dxPx, double dzPx) {
        cx -= dxPx / zoom();
        cz -= dzPx / zoom();
    }

    /**
     * One wheel notch ({@code steps} > 0 zooms in) around the screen point (sx, sz): the block under it stays under it.
     *
     * @return false when already at the limit
     */
    public boolean zoomAt(int steps, double sx, double sz, double vcx, double vcz) {
        int ni = Math.max(0, Math.min(ZOOMS.length - 1, zoomIndex + steps));
        if (ni == zoomIndex) return false;
        double wx = worldX(sx, vcx), wz = worldZ(sz, vcz);
        zoomIndex = ni;
        cx = wx - (sx - vcx) / zoom();
        cz = wz - (sz - vcz) / zoom();
        return true;
    }

    /**
     * The largest zoom step at which a box of {@code bw x bh} blocks fits a viewport of {@code vw x vh} pixels with
     * {@code marginPx} left free on each side (the smallest step when even that is too big).
     */
    public static double fitZoom(double bw, double bh, double vw, double vh, double marginPx) {
        double best = ZOOMS[0];
        for (double z : ZOOMS) if (bw * z + 2 * marginPx <= vw && bh * z + 2 * marginPx <= vh) best = z;
        return best;
    }

    public boolean sprites() {
        return zoom() >= SPRITE_ZOOM;
    }

    /** A round scale-bar length in blocks (1, 2, 5, 10, 20, 50 ...) that is at least {@code minPx} pixels long. */
    public static int scaleBlocks(double zoom, int minPx) {
        double need = minPx / zoom;
        double mag = Math.pow(10, Math.floor(Math.log10(need)));
        for (double m : new double[] {1, 2, 5, 10}) if (m * mag >= need) return (int) Math.max(1, Math.round(m * mag));
        return (int) (10 * mag);
    }

    public double cx() {
        return cx;
    }

    public void setCx(double v) {
        cx = v;
    }

    public double cz() {
        return cz;
    }

    public void setCz(double v) {
        cz = v;
    }
}
