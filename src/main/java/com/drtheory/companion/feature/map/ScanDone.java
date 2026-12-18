package com.drtheory.companion.feature.map;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * The chunks of one map world whose layers are already written into tiles from a <i>complete</i> scan, so the scanner
 * does not look at them again (the server's blocks do not change under the map). A chunk has a bit mask: surface, cave,
 * ore (the ore pass ran) and one bit per 16-block band ({@link #bandBit}). A scan marks only what it did completely
 * ({@link ScanRules}), so a chunk scanned without its neighbours, or with its ore exposure waiting on one, is not done.
 * Saved compactly (gzip, 16 bytes per chunk) as {@code scanned.bin} next to the tiles and in a capture's folder.
 * Pure (no Minecraft types).
 */
public final class ScanDone {

    public static final long SURFACE = 1L, CAVE = 2L, ORE = 4L;
    public static final int FIRST_BAND = -8, LAST_BAND = 52;
    private static final int MAGIC = 0x44525453; // "DRTS"

    private final Map<Long, Long> bits = new HashMap<>();
    private boolean dirty;

    /** The mask bit of a band (0 for a band outside {@value #FIRST_BAND}..{@value #LAST_BAND}: such a band is never done). */
    public static long bandBit(int band) {
        return band < FIRST_BAND || band > LAST_BAND ? 0L : 1L << (3 + band - FIRST_BAND);
    }

    /** The mask of bands {@code lo..hi} (inclusive). */
    public static long bands(int lo, int hi) {
        long m = 0;
        for (int b = lo; b <= hi; b++) m |= bandBit(b);
        return m;
    }

    /** Whether every bit of {@code need} is done for the chunk (an empty need is done). */
    public boolean has(long chunk, long need) {
        if (need == 0) return false; // nothing asked: never "done" by accident
        Long b = bits.get(chunk);
        return b != null && (b & need) == need;
    }

    public void add(long chunk, long mask) {
        long old = bits.getOrDefault(chunk, 0L);
        if ((old | mask) == old) return;
        bits.put(chunk, old | mask);
        dirty = true;
    }

    /** Forgets the chunk (the owner asked for a rescan). */
    public void clear(long chunk) {
        if (bits.remove(chunk) != null) dirty = true;
    }

    /** Forgets the chunks within {@code radius} chunks of (cx, cz); returns how many were done. */
    public int clearArea(int cx, int cz, int radius) {
        int n = 0;
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                if (bits.remove(TileCoords.packChunk(cx + dx, cz + dz)) != null) {
                    n++;
                    dirty = true;
                }
            }
        }
        return n;
    }

    /** Adds everything the other set has (a finished capture's chunks into the world's). */
    public void merge(ScanDone o) {
        o.bits.forEach(this::add);
    }

    public int size() {
        return bits.size();
    }

    public boolean dirty() {
        return dirty;
    }

    public void markClean() {
        dirty = false;
    }

    /** A save that failed: the set has changes the file does not have, so the next save writes it again. */
    public void markDirty() {
        dirty = true;
    }

    /** A copy for saving on another thread. */
    public ScanDone copy() {
        ScanDone c = new ScanDone();
        c.bits.putAll(bits);
        return c;
    }

    public byte[] toBytes() {
        try (ByteArrayOutputStream bo = new ByteArrayOutputStream();
                DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bo))) {
            out.writeInt(MAGIC);
            out.writeInt(bits.size());
            for (Map.Entry<Long, Long> e : bits.entrySet()) {
                out.writeLong(e.getKey());
                out.writeLong(e.getValue());
            }
            out.close();
            return bo.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Reads {@link #toBytes} output; a damaged or foreign file gives an empty set. */
    public static ScanDone fromBytes(byte[] data) {
        ScanDone d = parse(data);
        return d == null ? new ScanDone() : d;
    }

    /** The set in the bytes: empty for no bytes, null when they are not a scan file (wrong header, cut off or not gzip). */
    public static ScanDone parse(byte[] data) {
        ScanDone d = new ScanDone();
        if (data == null || data.length == 0) return d;
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(data)))) {
            if (in.readInt() != MAGIC) return null;
            int n = in.readInt();
            for (int i = 0; i < n && i < 50_000_000; i++) d.bits.put(in.readLong(), in.readLong());
        } catch (IOException | RuntimeException e) {
            return null;
        }
        return d;
    }
}
