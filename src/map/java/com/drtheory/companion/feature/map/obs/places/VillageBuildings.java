package com.drtheory.companion.feature.map.obs.places;

import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.obs.api.Observations;
import com.drtheory.companion.feature.map.obs.live.api.LiveLayer;
import com.drtheory.companion.feature.map.obs.live.api.LivePlayer;
import com.drtheory.companion.feature.map.obs.places.VillageBuildingStore.Building;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;

/**
 * The buildings of the guild villages the player has been in. Once a second, while the map world is a {@code village-*} one, the live NPCs
 * ({@link LiveEntities}) that the bundled table ({@link VillageBuildingTable}) knows place their building at their own position; the rows are
 * kept per village in {@code buildings.json} ({@link VillageBuildingStore}, saved at most every 10 s when changed). Gated by "Pause world sampling" like
 * the other observers (the caller, {@link NpcObserver#tick}). Main thread.
 */
public final class VillageBuildings {

    private static final long POLL_MS = 1000L, SAVE_MS = 10_000L;
    private static final Map<String, List<Building>> SETS = new HashMap<>();
    private static final Set<String> DIRTY = new HashSet<>();
    /** Polls in a row a building's NPC must be missing near the player before the row is dropped (the village was rebuilt). */
    static final int MISSES = 5;

    private static final Map<Building, Integer> MISSING = new HashMap<>();
    private static long lastPoll, lastSave;

    public static File file(String world) {
        return Observations.file(Session.baseDir(), world, "buildings.json");
    }

    private static List<Building> set(String world) {
        return SETS.computeIfAbsent(world, w -> VillageBuildingStore.load(file(w)));
    }

    /** A copy of the buildings of a village world (empty for any other world). */
    public static synchronized List<Building> list(String world) {
        return MapWorld.isVillage(world) ? new ArrayList<>(set(world)) : List.of();
    }

    /** Folds the NPCs in view into the village the player is in. */
    public static void tick(Minecraft mc) {
        String world = MapModule.villageWorld();
        if (world == null || mc.player == null || mc.level == null) return;
        long now = System.currentTimeMillis();
        if (now - lastPoll < POLL_MS) return;
        lastPoll = now;
        VillageBuildingTable table = VillageBuildingTable.bundled();
        synchronized (VillageBuildings.class) {
            List<Building> list = set(world);
            List<LivePlayer> npcs = LiveLayer.snapshot(mc).npcs();
            if (prune(list, npcs, mc.player.getX(), mc.player.getZ())) DIRTY.add(world);
            for (LivePlayer p : npcs)
                if (VillageBuildingStore.apply(list, table, p.name(), p.x(), p.y(), p.z())) DIRTY.add(world);
            if (DIRTY.contains(world) && now - lastSave >= SAVE_MS) save(world);
        }
    }

    /** Drops the rows whose NPC has been missing from its spot for {@link #MISSES} polls while the player was near it; whether the list changed. */
    private static boolean prune(List<Building> list, List<LivePlayer> npcs, double px, double pz) {
        if (npcs.isEmpty()) return false; // nothing tracked yet (joining): no evidence
        List<VillageBuildingStore.Seen> seen = new ArrayList<>();
        for (LivePlayer p : npcs) seen.add(new VillageBuildingStore.Seen(p.name(), p.x(), p.z()));
        List<Building> gone = VillageBuildingStore.vanished(list, seen, px, pz);
        MISSING.keySet().retainAll(gone);
        boolean changed = false;
        for (Building b : gone) {
            int n = MISSING.merge(b, 1, Integer::sum);
            if (n >= MISSES) {
                list.remove(b);
                MISSING.remove(b);
                changed = true;
            }
        }
        return changed;
    }

    /** Writes the village's file when it changed. */
    public static synchronized void saveNow(String world) {
        if (world != null && DIRTY.contains(world)) save(world);
    }

    /** Writes every village's file that changed (disconnect, game exit). */
    public static synchronized void saveAll() {
        for (String w : new ArrayList<>(DIRTY)) save(w);
    }

    private static void save(String world) {
        VillageBuildingStore.save(file(world), set(world));
        DIRTY.remove(world);
        lastSave = System.currentTimeMillis();
    }

    private VillageBuildings() {}
}
