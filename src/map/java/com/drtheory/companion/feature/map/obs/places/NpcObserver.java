package com.drtheory.companion.feature.map.obs.places;

import com.drtheory.companion.core.io.BundledJson;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.atlas.AtlasStore;
import com.drtheory.companion.feature.map.obs.api.Observations;
import com.drtheory.companion.feature.map.obs.api.PackLayer;
import com.drtheory.companion.feature.map.obs.live.api.LiveLayer;
import com.drtheory.companion.feature.map.obs.live.api.LivePlayer;
import com.drtheory.companion.feature.map.obs.places.api.Npc;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;

/**
 * The NPCs the map keeps once seen: every second the live NPCs ({@link LiveEntities}) are folded into the world's
 * {@code map/observations/<world>/npcs.json} ({@link NpcSet}; saved at most every 10 s when changed). Gated by "Pause world
 * sampling" like the other observers (the caller); the bundled NPCs (resource npcs.json) show either way.
 */
public final class NpcObserver {

    private static final long POLL_MS = 1000L, SAVE_MS = 10_000L;
    private static final Map<String, NpcSet> SETS = new HashMap<>();
    private static String bundledText;
    private static final Map<String, List<Npc>> BUNDLED = new HashMap<>();
    private static long lastPoll, lastSave;

    public static void tick(Minecraft mc) {
        if (!Session.saving() || mc.player == null || mc.level == null) return;
        VillageBuildings.tick(mc); // inside a guild village: the key NPCs place its buildings
        String world = MapModule.observedWorld();
        if (world == null) return;
        long now = System.currentTimeMillis();
        if (now - lastPoll < POLL_MS) return;
        lastPoll = now;
        NpcSet set = set(world);
        var atlas = AtlasStore.data();
        for (LivePlayer p : LiveLayer.snapshot(mc).npcs()) {
            String sub = atlas == null ? null : atlas.subRegionAt(world, p.x(), p.z());
            set.observe(p.name(), p.role(), p.x(), p.y(), p.z(), sub);
        }
        if (set.dirty && now - lastSave >= SAVE_MS) save(world, set);
    }

    /** What the fullscreen map draws for a world: the remembered NPCs and the bundled ones (without doubles). */
    public static List<Npc> known(String world) {
        if (world == null) return List.of();
        return NpcSet.known(set(world).npcs, bundled(world));
    }

    public static void saveNow(String world) {
        NpcSet s = world == null ? null : SETS.get(world);
        if (s != null && s.dirty) save(world, s);
    }

    public static List<Npc> bundled(String world) {
        return BUNDLED.computeIfAbsent(world, w -> {
            if (bundledText == null) {
                bundledText = BundledJson.text("/assets/drtcompanion/map/npcs.json", "{}");
            }
            try {
                return NpcStore.parse(bundledText, w);
            } catch (RuntimeException e) {
                return List.of();
            }
        });
    }

    private static NpcSet set(String world) {
        NpcSet s = SETS.computeIfAbsent(world, w -> NpcStore.load(file(w), w));
        if (PackLayer.stale(PACK_MERGED, world)) { // the pack's remembered NPCs go under the seen ones
            String pack = PackLayer.text(world, "npcs.json");
            if (pack != null)
                try {
                    s.mergeUnder(NpcStore.parse(pack, world));
                } catch (RuntimeException err) {
                    Failures.skipped("NpcObserver.set", err);
                }
        }
        return s;
    }

    private static final Map<String, Long> PACK_MERGED = new HashMap<>();

    private static File file(String world) {
        return Observations.file(Session.baseDir(), world, "npcs.json");
    }

    private static void save(String world, NpcSet set) {
        NpcStore.save(file(world), set);
        lastSave = System.currentTimeMillis();
    }

    private NpcObserver() {}
}
