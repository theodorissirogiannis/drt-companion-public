package com.drtheory.companion.feature.map.obs.spawns;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.feature.map.obs.api.ObsSteps;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;

/**
 * The one-off clean-up of spawn areas recorded before hot zones were told apart: in a hot zone's region (recorded game data: Frozen North)
 * ordinary mobs spawn as elites, and those were recorded as elite areas. An elite area whose centre lies in the region and whose full mob name
 * (any name seen in it) is also seen on a non-elite area anywhere in the same world becomes a normal area, still {@link SpawnAreaData#flip
 * uncertain}: later elite sightings outside a hot zone turn it back ({@link SpawnSet}). Pure.
 */
public final class HotZoneCleanup {

    /** The marker file (next to {@code spawns.json}) that says it ran, so it runs once. */
    public static final String MARKER = "hotzone_cleanup.done";
    /** The region the clean-up covers (Andalucia's; recorded game data shows the elite spawns of the hot zone there). */
    public static final String REGION = "Frozen North";

    /** The elite areas the clean-up would change: in the region and sharing a name with a non-elite area. */
    public static List<SpawnAreaData> candidates(
            Collection<SpawnAreaData> areas, BiPredicate<Double, Double> inRegion) {
        Set<String> plain = new HashSet<>();
        for (SpawnAreaData a : areas) {
            if (a.elite) continue;
            plain.addAll(a.names.keySet()); // full names only (owner: "elites that show with normal mob names")
        }
        List<SpawnAreaData> out = new ArrayList<>();
        for (SpawnAreaData a : areas) {
            if (!a.elite || !inRegion.test(a.centerX(), a.centerZ())) continue;
            boolean shared = false;
            for (String n : a.names.keySet()) shared |= plain.contains(n);
            if (shared) out.add(a);
        }
        return out;
    }

    /** Makes the candidates normal; returns how many changed. */
    public static int apply(SpawnSet set, BiPredicate<Double, Double> inRegion) {
        List<SpawnAreaData> hit = candidates(set.areas, inRegion);
        for (SpawnAreaData a : hit) set.setElite(a, false);
        return hit.size();
    }

    /**
     * Writes the marker for the {@code n} areas made normal, and records the step in the world folder's {@code migrations.json}; the marker
     * stays because an older jar checks only it (a second run would flip the corrected areas back).
     */
    public static void markDone(File folder, int n) throws IOException {
        AtomicFiles.write(new File(folder, MARKER), n + " areas made normal in " + REGION + "\n");
        ObsSteps.done(folder, ObsSteps.HOT_ZONE_CLEANUP);
    }

    /** The marker of an earlier run is there: records the step too. */
    public static void recordMarked(File folder) {
        ObsSteps.done(folder, ObsSteps.HOT_ZONE_CLEANUP);
    }

    private HotZoneCleanup() {}
}
