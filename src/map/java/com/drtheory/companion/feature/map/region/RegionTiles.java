package com.drtheory.companion.feature.map.region;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The region overlay's geometry cut into 512-block tiles (the map tiles' size), pure: fill runs and border segments are split
 * at tile borders and filed per tile, so a frame draws only the tiles the view touches ({@link #tileRange}) and a rebuilt
 * cache replaces whole tiles. A segment is never filed twice (pieces abut, so translucent colours do not double up); a piece
 * on a tile border belongs to the tile on its far side (east / south), the way its thickness is drawn.
 */
public final class RegionTiles {

    public static final int SHIFT = 9, CHUNKS_SHIFT = SHIFT - 4;

    /** A horizontal run of chunks {@code cx0..cx1} in row {@code cz}, one colour. */
    public record Run(int cz, int cx0, int cx1, int argb) {}

    /** One tile's pieces. */
    public static final class Geom {
        public final List<Run> runs = new ArrayList<>(2);
        public final Map<Integer, List<RegionGrid.Seg>> segs = new HashMap<>(2);
        public final List<Long> conflicts = new ArrayList<>(0);
    }

    public static long key(int tx, int tz) {
        return ((long) tx << 32) | (tz & 0xFFFFFFFFL);
    }

    /** The tile of a block coordinate. */
    public static int tileOf(int block) {
        return block >> SHIFT;
    }

    /** Splits the runs and segments (by colour) into tiles. */
    public static Map<Long, Geom> bucket(List<Run> runs, Map<Integer, List<RegionGrid.Seg>> segs) {
        Map<Long, Geom> out = new HashMap<>();
        for (Run r : runs) {
            int tz = r.cz() >> CHUNKS_SHIFT;
            for (int tx = r.cx0() >> CHUNKS_SHIFT; tx <= r.cx1() >> CHUNKS_SHIFT; tx++) {
                int a = Math.max(r.cx0(), tx << CHUNKS_SHIFT), b = Math.min(r.cx1(), ((tx + 1) << CHUNKS_SHIFT) - 1);
                out.computeIfAbsent(key(tx, tz), k -> new Geom()).runs.add(new Run(r.cz(), a, b, r.argb()));
            }
        }
        segs.forEach((col, list) -> {
            for (RegionGrid.Seg s : list)
                splitSeg(
                        s,
                        (tx, tz, piece) -> out.computeIfAbsent(key(tx, tz), k -> new Geom())
                                .segs
                                .computeIfAbsent(col, c -> new ArrayList<>())
                                .add(piece));
        });
        return out;
    }

    /** Files a conflicting painted chunk in its tile. */
    public static void addConflict(Map<Long, Geom> tiles, int cx, int cz, long pos) {
        tiles.computeIfAbsent(key(cx >> CHUNKS_SHIFT, cz >> CHUNKS_SHIFT), k -> new Geom())
                .conflicts
                .add(pos);
    }

    @FunctionalInterface
    public interface PieceSink {
        void accept(int tx, int tz, RegionGrid.Seg piece);
    }

    /** Cuts an axis-aligned segment (x0 &lt; x1 or z0 &lt; z1, as the outlines produce) at the tile borders. */
    public static void splitSeg(RegionGrid.Seg s, PieceSink out) {
        if (s.z0() == s.z1()) { // horizontal
            int tz = tileOf(s.z0());
            for (int tx = tileOf(s.x0()); tx <= tileOf(s.x1() - 1); tx++) {
                int a = Math.max(s.x0(), tx << SHIFT), b = Math.min(s.x1(), (tx + 1) << SHIFT);
                if (b > a) out.accept(tx, tz, new RegionGrid.Seg(a, s.z0(), b, s.z0()));
            }
        } else { // vertical
            int tx = tileOf(s.x0());
            for (int tz = tileOf(s.z0()); tz <= tileOf(s.z1() - 1); tz++) {
                int a = Math.max(s.z0(), tz << SHIFT), b = Math.min(s.z1(), (tz + 1) << SHIFT);
                if (b > a) out.accept(tx, tz, new RegionGrid.Seg(s.x0(), a, s.x0(), b));
            }
        }
    }

    /** {@code {tx0, tz0, tx1, tz1}}: the tiles a world rectangle touches. */
    public static int[] tileRange(double minX, double minZ, double maxX, double maxZ) {
        return new int[] {
            tileOf((int) Math.floor(minX)),
            tileOf((int) Math.floor(minZ)),
            tileOf((int) Math.floor(maxX)),
            tileOf((int) Math.floor(maxZ))
        };
    }

    private RegionTiles() {}
}
