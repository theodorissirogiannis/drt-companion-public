package com.drtheory.companion.feature.map.obs;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The vault blocks the client knows (found in loaded chunks, in the box around the player and by block updates), bucketed
 * by chunk so a particle packet finds the vault it is over without scanning all of them. Pure (no Minecraft types).
 */
public final class VaultIndex {

    private final Map<Long, List<int[]>> byChunk = new HashMap<>();
    private int count;

    private static long chunk(int x, int z) {
        return ((long) (x >> 4) << 32) ^ ((z >> 4) & 0xFFFFFFFFL);
    }

    public int size() {
        return count;
    }

    public void clear() {
        byChunk.clear();
        count = 0;
    }

    /** Adds a vault; false when it was known. */
    public boolean add(int x, int y, int z) {
        List<int[]> l = byChunk.computeIfAbsent(chunk(x, z), k -> new ArrayList<>(2));
        for (int[] p : l) if (p[0] == x && p[1] == y && p[2] == z) return false;
        l.add(new int[] {x, y, z});
        count++;
        return true;
    }

    public boolean contains(int x, int y, int z) {
        List<int[]> l = byChunk.get(chunk(x, z));
        if (l != null) for (int[] p : l) if (p[0] == x && p[1] == y && p[2] == z) return true;
        return false;
    }

    public boolean remove(int x, int y, int z) {
        List<int[]> l = byChunk.get(chunk(x, z));
        if (l == null) return false;
        for (int i = 0; i < l.size(); i++) {
            int[] p = l.get(i);
            if (p[0] == x && p[1] == y && p[2] == z) {
                l.remove(i);
                count--;
                return true;
            }
        }
        return false;
    }

    /** The vault a particle at the point is over ({@link VaultRules#isAboveVault}; the nearest when several), or null. */
    public int[] vaultAbove(double px, double py, double pz) {
        int bx = (int) Math.floor(px), bz = (int) Math.floor(pz);
        int[] best = null;
        double bd = Double.MAX_VALUE;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                List<int[]> l = byChunk.get(chunk(bx + dx * 16, bz + dz * 16));
                if (l == null) continue;
                for (int[] v : l) {
                    if (!VaultRules.isAboveVault(v[0], v[1], v[2], px, py, pz)) continue;
                    double d = Math.hypot(px - v[0] - 0.5, pz - v[2] - 0.5) + Math.abs(py - v[1] - 1);
                    if (d < bd) {
                        bd = d;
                        best = v;
                    }
                }
            }
        }
        return best;
    }

    /** The vault within {@code radius} blocks (3D) of the point, nearest first, or null. */
    public int[] nearest(double x, double y, double z, double radius) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int reach = (int) Math.ceil(radius / 16.0);
        int[] best = null;
        double bd = radius * radius;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                List<int[]> l = byChunk.get(chunk(bx + dx * 16, bz + dz * 16));
                if (l == null) continue;
                for (int[] v : l) {
                    double ex = v[0] + 0.5 - x,
                            ey = v[1] + 0.5 - y,
                            ez = v[2] + 0.5 - z,
                            d = ex * ex + ey * ey + ez * ez;
                    if (d <= bd) {
                        bd = d;
                        best = v;
                    }
                }
            }
        }
        return best;
    }
}
