package com.drtheory.companion.feature.map.atlas;

import java.util.Arrays;

/**
 * Turns atlas outlines into few axis-aligned rectangles for {@code GuiGraphicsExtractor.fill}: a line becomes runs of
 * pixels (one rectangle per run of equal rows or columns, so a shallow line costs far fewer fills than pixels), a polygon
 * fill becomes horizontal bands. Everything is clipped to a rectangle first, so what is off screen costs nothing. Pure.
 */
public final class AtlasRaster {

    /** Receives one half-open rectangle [x0, x1) x [y0, y1) in pixels. */
    public interface Sink {
        void rect(int x0, int y0, int x1, int y1);
    }

    /** A line of thickness {@code t} from (x0, y0) to (x1, y1) (pixels), clipped to [cl, cr) x [ct, cb). */
    public static void line(
            double x0, double y0, double x1, double y1, int t, int cl, int ct, int cr, int cb, Sink out) {
        double[] c = clip(x0, y0, x1, y1, cl - t, ct - t, cr + t, cb + t);
        if (c == null) return;
        int ax = (int) Math.round(c[0]),
                ay = (int) Math.round(c[1]),
                bx = (int) Math.round(c[2]),
                by = (int) Math.round(c[3]);
        int dx = bx - ax, dy = by - ay;
        if (Math.abs(dx) >= Math.abs(dy)) {
            if (dx < 0) {
                int s = ax;
                ax = bx;
                bx = s;
                s = ay;
                ay = by;
                by = s;
                dx = -dx;
                dy = -dy;
            }
            int runStart = ax, runY = ay;
            for (int x = ax; x <= bx; x++) {
                int y = dx == 0 ? ay : ay + (int) Math.round((double) dy * (x - ax) / dx);
                if (y != runY) {
                    emit(out, runStart, runY, x, runY + t, cl, ct, cr, cb);
                    runStart = x;
                    runY = y;
                }
            }
            emit(out, runStart, runY, bx + 1, runY + t, cl, ct, cr, cb);
        } else {
            if (dy < 0) {
                int s = ax;
                ax = bx;
                bx = s;
                s = ay;
                ay = by;
                by = s;
                dx = -dx;
                dy = -dy;
            }
            int runStart = ay, runX = ax;
            for (int y = ay; y <= by; y++) {
                int x = ax + (int) Math.round((double) dx * (y - ay) / dy);
                if (x != runX) {
                    emit(out, runX, runStart, runX + t, y, cl, ct, cr, cb);
                    runStart = y;
                    runX = x;
                }
            }
            emit(out, runX, runStart, runX + t, by + 1, cl, ct, cr, cb);
        }
    }

    private static void emit(Sink out, int x0, int y0, int x1, int y1, int cl, int ct, int cr, int cb) {
        x0 = Math.max(x0, cl);
        y0 = Math.max(y0, ct);
        x1 = Math.min(x1, cr);
        y1 = Math.min(y1, cb);
        if (x1 > x0 && y1 > y0) out.rect(x0, y0, x1, y1);
    }

    /** Liang-Barsky: the part of the segment inside the rectangle (x0, y0)-(x1, y1), or null. */
    static double[] clip(double ax, double ay, double bx, double by, double x0, double y0, double x1, double y1) {
        double t0 = 0, t1 = 1, dx = bx - ax, dy = by - ay;
        double[] p = {-dx, dx, -dy, dy}, q = {ax - x0, x1 - ax, ay - y0, y1 - ay};
        for (int i = 0; i < 4; i++) {
            if (p[i] == 0) {
                if (q[i] < 0) return null;
            } else {
                double r = q[i] / p[i];
                if (p[i] < 0) {
                    if (r > t1) return null;
                    t0 = Math.max(t0, r);
                } else {
                    if (r < t0) return null;
                    t1 = Math.min(t1, r);
                }
            }
        }
        return new double[] {ax + t0 * dx, ay + t0 * dy, ax + t1 * dx, ay + t1 * dy};
    }

    /**
     * Fills the polygon (even-odd) with horizontal bands of {@code band} rows, clipped to the rectangle; at most about
     * {@code maxBands} bands are emitted, whatever the polygon's size.
     */
    public static void fillPolygon(double[] sx, double[] sy, int maxBands, int cl, int ct, int cr, int cb, Sink out) {
        int n = sx.length;
        if (n < 3) return;
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        for (double y : sy) {
            lo = Math.min(lo, y);
            hi = Math.max(hi, y);
        }
        int y0 = Math.max(ct, (int) Math.floor(lo)), y1 = Math.min(cb, (int) Math.ceil(hi));
        if (y1 <= y0) return;
        int band = Math.max(2, (y1 - y0 + maxBands - 1) / Math.max(1, maxBands));
        double[] xs = new double[n];
        for (int y = y0; y < y1; y += band) {
            double yc = y + band / 2.0;
            int k = 0;
            for (int i = 0, j = n - 1; i < n; j = i++) {
                if ((sy[i] > yc) != (sy[j] > yc)) xs[k++] = sx[i] + (yc - sy[i]) / (sy[j] - sy[i]) * (sx[j] - sx[i]);
            }
            Arrays.sort(xs, 0, k);
            for (int i = 0; i + 1 < k; i += 2)
                emit(
                        out,
                        (int) Math.round(xs[i]),
                        y,
                        (int) Math.round(xs[i + 1]),
                        Math.min(y + band, y1),
                        cl,
                        ct,
                        cr,
                        cb);
        }
    }

    private AtlasRaster() {}
}
