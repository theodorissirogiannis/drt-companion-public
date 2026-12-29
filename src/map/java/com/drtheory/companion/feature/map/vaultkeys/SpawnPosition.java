package com.drtheory.companion.feature.map.vaultkeys;

import com.drtheory.companion.feature.map.obs.spawns.api.SpawnLevels;

/**
 * Where a mob belongs for the vault statistics: its <b>original spawn location</b>, never where it died (mobs chase the player). Priority:
 * <ol>
 * <li>{@link VaultKeyRows#SPAWNER}: its first-seen point snapped to the nearest bundled spawner of its kind within {@value #SNAP_XZ} blocks
 *     ({@link SpawnLevels#nearestSpawner}; 95 % of first-seen points lie within 8 blocks of one);</li>
 * <li>{@link VaultKeyRows#AREA}: the centre of its observed spawn area (known by UUID);</li>
 * <li>{@link VaultKeyRows#FIRST_SEEN}: the first-seen point itself;</li>
 * <li>{@link VaultKeyRows#DEATH}: only when nothing about its spawn is known; the row is flagged by this source.</li>
 * </ol>
 * Pure.
 */
public final class SpawnPosition {

    public static final double SNAP_XZ = 12, SNAP_Y = 16;

    public record Pos(double x, double y, double z, String src) {}

    /** {@code firstSeen} and {@code areaCenter} are {@code {x, y, z}} or null when unknown; {@code death} is always known. */
    public static Pos resolve(
            String world,
            String name,
            boolean elite,
            double[] firstSeen,
            double[] areaCenter,
            double[] death,
            SpawnLevels levels) {
        if (firstSeen != null && levels != null) {
            double[] s = levels.nearestSpawner(
                    world, name, elite, firstSeen[0], firstSeen[1], firstSeen[2], SNAP_XZ, SNAP_Y);
            if (s != null) return new Pos(s[0], s[1], s[2], VaultKeyRows.SPAWNER);
        }
        if (areaCenter != null) return new Pos(areaCenter[0], areaCenter[1], areaCenter[2], VaultKeyRows.AREA);
        if (firstSeen != null) return new Pos(firstSeen[0], firstSeen[1], firstSeen[2], VaultKeyRows.FIRST_SEEN);
        return new Pos(death[0], death[1], death[2], VaultKeyRows.DEATH);
    }

    private SpawnPosition() {}
}
