package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.feature.map.obs.spawns.api.SpawnArea;
import java.util.List;
import java.util.Locale;

/**
 * Which elite kills count as <b>hot-zone elites</b> (the run counter "Hot zone elites"). A Hot Zone makes ordinary mobs of its region
 * spawn as elites (bold name); real fixed elites stay where they are. A killed elite counts when it is a plain elite (not a named elite,
 * loot slime, which have their own counters) and
 * <ul>
 * <li>it was <b>promoted</b>: a purple {@code witch} burst marked it ({@link HotPromotions}), wherever it stood, or</li>
 * <li>it died while a hot zone ran in the region the player is in (the map's own rule, {@code LiveEntities.hotRegionHere}) and it did
 * not stand at a <b>known fixed elite spawn area</b> of the same name. The region rule alone cannot tell a promoted mob from a real
 * elite that happens to live in the region (Bandit Chief, Goblin King Under the Waterfall are fixed elites; 5 of the 7 bold kills in
 * a running hot zone in the logs were such), and a promoted mob that spawned out of particle range has no burst (32 bold mobs in the
 * region had none), so the region rule is kept but fixed elite areas are carved out.</li>
 * </ul>
 * A promoted mob always counts, even inside a fixed area's box (the burst is the proof). Pure.
 */
public final class HotZoneElites {

    /** A kill this close (blocks, horizontally) to a fixed elite area's box of the same name stood at that area. */
    public static final double AREA_MARGIN = 8.0, AREA_MARGIN_V = 16.0;

    /** Whether the kill counts. {@code plainElite}: bold, not a named elite / loot slime. */
    public static boolean counts(boolean plainElite, boolean promoted, boolean inHotRegion, boolean atFixedArea) {
        return plainElite && (promoted || (inHotRegion && !atFixedArea));
    }

    /** Why it counts ("promoted" / "region"), or null when it does not. */
    public static String reason(boolean plainElite, boolean promoted, boolean inHotRegion, boolean atFixedArea) {
        if (!counts(plainElite, promoted, inHotRegion, atFixedArea)) return null;
        return promoted ? "promoted" : "region";
    }

    /** Whether the point lies at a known elite spawn area that has seen a mob of this full name (case-insensitive). */
    public static boolean atFixedArea(List<SpawnArea> areas, String name, double x, double y, double z) {
        if (areas == null || name == null || name.isBlank()) return false;
        String n = name.trim().toLowerCase(Locale.ROOT);
        for (SpawnArea a : areas) {
            if (!a.elite() || !hasName(a, n)) continue;
            double dx = Math.max(Math.max(a.minX() - x, 0), x - a.maxX()),
                    dz = Math.max(Math.max(a.minZ() - z, 0), z - a.maxZ());
            double dy = Math.max(Math.max(a.minY() - y, 0), y - a.maxY());
            if (Math.hypot(dx, dz) <= AREA_MARGIN && dy <= AREA_MARGIN_V) return true;
        }
        return false;
    }

    private static boolean hasName(SpawnArea a, String lower) {
        for (String k : a.names().keySet())
            if (k.trim().toLowerCase(Locale.ROOT).equals(lower)) return true;
        return false;
    }

    private HotZoneElites() {}
}
