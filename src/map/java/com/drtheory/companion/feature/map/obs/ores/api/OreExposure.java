package com.drtheory.companion.feature.map.obs.ores.api;

import java.util.ArrayList;
import java.util.List;

/**
 * The rule that decides which ore blocks count: only ore that can be mined, meaning at least one of its 6 face
 * neighbours is open (air, a block without a collision shape, or a fluid). Buried ore cannot be mined on DR and is
 * neither stored nor counted. A neighbour that cannot be read (its chunk is not loaded, or it is outside the world)
 * counts as closed, so a border block is only exposed once the chunk beside it is known. Pure (no Minecraft types).
 */
public final class OreExposure {

    /** One exposed ore block found while scanning: world position, type, and whether it lies within 3 blocks of the surface. */
    public record OreBlock(int x, int y, int z, String type, boolean nearSurface) {}

    /** What lies at a block position. */
    public enum Cell {
        OPEN,
        CLOSED,
        UNKNOWN
    }

    /** Reads any world position (also across chunk borders). */
    public interface Neighbours {
        Cell at(int x, int y, int z);
    }

    private static final int[][] FACES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    public static boolean exposed(int x, int y, int z, Neighbours n) {
        for (int[] f : FACES) if (n.at(x + f[0], y + f[1], z + f[2]) == Cell.OPEN) return true;
        return false;
    }

    /** The blocks that are exposed, in order (buried ones drop out). */
    public static List<OreBlock> exposedOnly(List<OreBlock> all, Neighbours n) {
        List<OreBlock> out = new ArrayList<>();
        for (OreBlock b : all) if (exposed(b.x(), b.y(), b.z(), n)) out.add(b);
        return out;
    }

    /** Packs a block position into one long (x and z in 26 bits each, y + 2048 in 12; the world is far inside those ranges). */
    public static long pack(int x, int y, int z) {
        return ((x & 0x3FFFFFFL) << 38) | ((z & 0x3FFFFFFL) << 12) | ((y + 2048) & 0xFFFL);
    }

    public static int unpackX(long p) {
        return (int) (p >> 38);
    }

    public static int unpackZ(long p) {
        return (int) ((p << 26) >> 38);
    }

    public static int unpackY(long p) {
        return (int) (p & 0xFFFL) - 2048;
    }

    private OreExposure() {}
}
