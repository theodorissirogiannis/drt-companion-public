package com.drtheory.companion.feature.map;

import java.util.Arrays;
import java.util.List;

/**
 * Turns preset polygons into screen rectangles: the ones OUTSIDE every polygon (the map paints them over what it has drawn, so only the area shows) or
 * the ones INSIDE (the map clips one band's tiles to its own outline with them). Scanline over the viewport's pixel rows (the pixel row's centre against
 * the polygon edges, even-odd, so a concave outline works); several polygons are united; consecutive rows with the same spans merge into one rectangle,
 * so a frame costs about one rectangle per visible vertex, not one per row. Holds its buffers between frames: nothing is allocated once warm. Not
 * thread-safe (one per screen). Pure.
 */
public final class PresetMask {

    /** Receives one rectangle (x1 / y1 exclusive). */
    public interface Sink {
        void rect(int x0, int y0, int x1, int y1);
    }

    private double[] cross = new double[16];
    private long[] spans = new long[16];
    private int[] cur = new int[32], prev = new int[32];
    private int curN, prevN;

    /** The rectangles outside the polygon (single-area convenience, allocates a list: tests). */
    public void outside(
            MapPresets.Area a,
            double cx,
            double cz,
            double zoom,
            double vcx,
            double vcz,
            int vx,
            int vy,
            int vw,
            int vh,
            Sink sink) {
        outside(List.of(a), cx, cz, zoom, vcx, vcz, vx, vy, vw, vh, sink);
    }

    /**
     * The rectangles outside every polygon of {@code areas}.
     *
     * @param cx     world x at screen {@code vcx}; {@code cz} likewise for z at {@code vcz}
     * @param zoom   screen pixels per block
     * @param vx..vh the viewport in screen pixels; every rectangle lies inside it
     */
    public void outside(
            List<MapPresets.Area> areas,
            double cx,
            double cz,
            double zoom,
            double vcx,
            double vcz,
            int vx,
            int vy,
            int vw,
            int vh,
            Sink sink) {
        rows(areas, cx, cz, zoom, vcx, vcz, vx, vy, vw, vh, false, sink);
    }

    /** The rectangles inside the polygon (the union of {@code areas}). */
    public void inside(
            List<MapPresets.Area> areas,
            double cx,
            double cz,
            double zoom,
            double vcx,
            double vcz,
            int vx,
            int vy,
            int vw,
            int vh,
            Sink sink) {
        rows(areas, cx, cz, zoom, vcx, vcz, vx, vy, vw, vh, true, sink);
    }

    private void rows(
            List<MapPresets.Area> areas,
            double cx,
            double cz,
            double zoom,
            double vcx,
            double vcz,
            int vx,
            int vy,
            int vw,
            int vh,
            boolean wantInside,
            Sink sink) {
        prevN = -1;
        int runStart = vy;
        for (int row = vy; row < vy + vh; row++) {
            double wz = cz + (row + 0.5 - vcz) / zoom;
            int k = 0;
            for (int ai = 0; ai < areas.size(); ai++) {
                MapPresets.Area a = areas.get(ai);
                int n = a.size();
                if (cross.length < n) cross = new double[n];
                int c = 0;
                for (int i = 0, j = n - 1; i < n; j = i++) {
                    double zi = a.z(i), zj = a.z(j);
                    if ((zi > wz) != (zj > wz)) cross[c++] = a.x(i) + (wz - zi) * (a.x(j) - a.x(i)) / (zj - zi);
                }
                Arrays.sort(cross, 0, c);
                if (spans.length < k + c) spans = Arrays.copyOf(spans, Math.max(spans.length * 2, k + c));
                for (int i = 0;
                        i + 1 < c;
                        i += 2) { // inside spans [x0, x1) in screen pixels: a pixel is inside when its centre is
                    int s0 = clamp(Math.ceil(vcx + (cross[i] - cx) * zoom - 0.5), vx, vx + vw);
                    int s1 = clamp(Math.ceil(vcx + (cross[i + 1] - cx) * zoom - 0.5), vx, vx + vw);
                    if (s1 > s0) spans[k++] = ((long) s0 << 32) | s1;
                }
            }
            if (areas.size() > 1) Arrays.sort(spans, 0, k);
            if (cur.length < 2 * k + 2) cur = new int[2 * k + 2];
            curN = 0; // united, sorted spans
            for (int i = 0; i < k; i++) {
                int s0 = (int) (spans[i] >> 32), s1 = (int) spans[i];
                if (curN > 0 && s0 <= cur[curN - 1]) cur[curN - 1] = Math.max(cur[curN - 1], s1);
                else {
                    cur[curN++] = s0;
                    cur[curN++] = s1;
                }
            }
            boolean differs = prevN >= 0 && !same();
            if (differs) {
                flush(runStart, row, vx, vx + vw, wantInside, sink);
                runStart = row;
            }
            if (prevN < 0 || differs) {
                if (prev.length < curN) prev = new int[cur.length];
                System.arraycopy(cur, 0, prev, 0, curN);
                prevN = curN;
            }
        }
        if (prevN >= 0) flush(runStart, vy + vh, vx, vx + vw, wantInside, sink);
    }

    private static int clamp(double v, int lo, int hi) {
        return (int) Math.max(lo, Math.min(hi, v));
    }

    private boolean same() {
        if (curN != prevN) return false;
        for (int i = 0; i < curN; i++) if (cur[i] != prev[i]) return false;
        return true;
    }

    private void flush(int y0, int y1, int left, int right, boolean wantInside, Sink sink) {
        if (y1 <= y0) return;
        if (wantInside) {
            for (int i = 0; i < prevN; i += 2) sink.rect(prev[i], y0, prev[i + 1], y1);
            return;
        }
        if (prevN == 0) {
            sink.rect(left, y0, right, y1);
            return;
        }
        int x = left;
        for (int i = 0; i < prevN; i += 2) {
            if (prev[i] > x) sink.rect(x, y0, prev[i], y1);
            x = prev[i + 1];
        }
        if (x < right) sink.rect(x, y0, right, y1);
    }
}
