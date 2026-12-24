package com.drtheory.companion.feature.map.obs;

import java.util.ArrayList;
import java.util.List;

/**
 * The rule that decides which ore blocks count: only ore that can be mined, meaning at least one of its 6 face
 * neighbours is open (air, a block without a collision shape, or a fluid). Buried ore cannot be mined on DR and is
 * neither stored nor counted. A neighbour that cannot be read (its chunk is not loaded, or it is outside the world)
 * counts as closed, so a border block is only exposed once the chunk beside it is known. Pure (no Minecraft types).
 */
public final class OreExposure {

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
    public static List<OreCluster.OreBlock> exposedOnly(List<OreCluster.OreBlock> all, Neighbours n) {
        List<OreCluster.OreBlock> out = new ArrayList<>();
        for (OreCluster.OreBlock b : all) if (exposed(b.x(), b.y(), b.z(), n)) out.add(b);
        return out;
    }

    private OreExposure() {}
}
