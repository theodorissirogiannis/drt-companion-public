package com.drtheory.companion.feature.map.obs.places;

import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.feature.map.obs.api.Observations;
import com.drtheory.companion.feature.map.obs.api.PackLayer;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The points of interest of each dungeon map, kept in memory and in {@code map/observations/<dungeon>/pois.json}. Only dungeon maps have
 * them. Every change is saved at once (a handful of rows). The map pack's copy is merged underneath ({@link PackLayer}) by id: what the
 * player has wins (a renamed point stays one point), the pack adds the points not here yet, except those the player deleted (tombstones in
 * the file). A merge that added points is saved, so the next export carries them. Main thread.
 */
public final class Pois {

    private static final Map<String, PoiStore.Data> SETS = new HashMap<>();
    private static final Map<String, Long> PACK_MERGED = new HashMap<>();
    private static final Map<String, Integer> VERSIONS = new HashMap<>();

    public static boolean allowed(String world) {
        return MapWorld.isDungeon(world);
    }

    public static File file(String world) {
        return Observations.file(Session.baseDir(), world, "pois.json");
    }

    private static PoiStore.Data set(String world) {
        PoiStore.Data d = SETS.get(world);
        if (d == null) {
            d = PoiStore.loadData(file(world));
            SETS.put(world, d);
        }
        if (PackLayer.stale(PACK_MERGED, world)) {
            String pack = PackLayer.text(world, "pois.json");
            if (pack != null)
                try {
                    if (mergeUnder(d, PoiStore.fromJson(pack)) > 0) changed(world);
                } catch (RuntimeException err) {
                    Failures.skipped("Pois.set", err);
                }
        }
        return d;
    }

    /** Adds the points of {@code under} whose id is neither in {@code into} nor deleted there. Returns how many were added. */
    public static int mergeUnder(PoiStore.Data into, List<Poi> under) {
        Set<String> have = new HashSet<>(into.deleted());
        for (Poi q : into.pois()) have.add(q.id());
        int n = 0;
        for (Poi p : under)
            if (have.add(p.id())) {
                into.pois().add(p);
                n++;
            }
        return n;
    }

    /** A copy of the world's points (never null; empty for a world that cannot have any). */
    public static List<Poi> list(String world) {
        return allowed(world) ? new ArrayList<>(set(world).pois()) : List.of();
    }

    /** Loads the world's points and merges the pack's in (saving when that added any): the export reads the file. */
    public static void sync(String world) {
        if (allowed(world)) set(world);
    }

    public static void add(String world, Poi p) {
        if (!allowed(world)) return;
        set(world).pois().add(p);
        changed(world);
    }

    /** Replaces the point with the same id as {@code now}. */
    public static void replace(String world, Poi now) {
        List<Poi> l = allowed(world) ? set(world).pois() : null;
        if (l == null) return;
        for (int i = 0; i < l.size(); i++)
            if (l.get(i).id().equals(now.id())) {
                l.set(i, now);
                changed(world);
                return;
            }
    }

    /** Deletes the point and remembers its id, so a pack's copy does not come back. */
    public static void remove(String world, Poi p) {
        PoiStore.Data d = allowed(world) ? set(world) : null;
        if (d == null) return;
        d.pois().removeIf(q -> q.id().equals(p.id()));
        d.deleted().add(p.id());
        changed(world);
    }

    private static void changed(String world) {
        VERSIONS.merge(world, 1, Integer::sum);
        PoiStore.save(file(world), SETS.get(world));
    }

    private Pois() {}
}
