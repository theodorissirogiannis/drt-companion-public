package com.drtheory.companion.feature.map.obs.ponds;

import com.drtheory.companion.core.config.AdvancedMapSettings;
import com.drtheory.companion.core.diag.ChannelRow;
import com.drtheory.companion.core.diag.Channels;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.io.JsonlWriter;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.obs.CatchMatcher;
import com.drtheory.companion.feature.map.obs.CatchParser;
import com.drtheory.companion.feature.map.obs.api.Observations;
import com.drtheory.companion.feature.map.obs.api.PackLayer;
import com.drtheory.companion.feature.map.obs.ponds.api.Pond;
import com.drtheory.companion.platform.input.EntitySnapshot;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Fish ponds learned during play (always on while the telemetry module captures, like {@link
 * com.drtheory.companion.feature.map.obs.RegionLog}; per map world from {@link MapModule#world()}). Files under
 * {@code drt-companion/map/observations/<world>/}: {@code ponds.json} (loaded on start so counts accumulate over
 * sessions; rewritten at most every 10 s when changed, and on disconnect) and the append-only {@code fish.jsonl}
 * (one row per catch).
 * <p>
 * Tracking is by polling, not entity hooks: every 4th tick (5 times a second) the client's entity list is scanned for
 * {@code minecraft:tropical_fish} (a type check per entity, a few hundred at most); a pond is a connected body of water ({@link WaterBodies}: flood fill from the fish, fish of one body are one pond; capped or unloaded falls back to distance); fish are keyed by UUID (stable across
 * leaving range and relogs, the entity id isn't). A UUID that vanished between two samples is a removal at its last
 * position; {@link CatchMatcher} joins removals to the chat line {@code You caught ...!} (see {@link #onChat}), so
 * fish killed without a message don't count as catches. A level change or disconnect forgets the live fish without
 * emitting removals.
 */
public final class PondObserver {

    private static final long POLL_MS = 200L, SAVE_MS = 10_000L;

    private static final Map<String, PondSet> SETS = new HashMap<>();
    private static final CatchMatcher MATCHER = new CatchMatcher();
    /** Live fish of the current level by UUID (last position). */
    private static Map<String, PondSet.Fish> live = new HashMap<>();

    private static Object lastLevel;
    private static String activeWorld;
    private static long lastPoll, lastSave;
    private static JsonlWriter fishWriter;
    private static String fishWriterWorld;
    /** Fish variants not in {@link FishVariants} already written to the debug log. */
    private static final Set<String> UNKNOWN_SEEN = new HashSet<>();
    /** Water bodies of the current level (flood fills, cached); rebuilt on a level change. */
    private static WaterBodies bodies;

    public static void tick(Minecraft mc) {
        if (!Session.saving() || mc.player == null || mc.level == null) {
            forget();
            return;
        }
        String world = MapModule.observedWorld();
        if (world == null || !MapWorld.observesNature(world)) { // Weferi Island keeps no ponds
            forget();
            return;
        }
        long now = System.currentTimeMillis();
        if (mc.level != lastLevel || !world.equals(activeWorld)) {
            saveActive();
            live = new HashMap<>();
            MATCHER.clear();
            bodies = new WaterBodies(grid(mc.level));
            lastLevel = mc.level;
            activeWorld = world;
        }
        if (now - lastPoll < POLL_MS) return;
        lastPoll = now;
        PondSet set = set(world);
        Map<String, PondSet.Fish> cur = new HashMap<>();
        for (Entity e : EntitySnapshot.of(mc)) {
            if (e instanceof TropicalFish tf && !e.isRemoved()) {
                String variant = FishVariants.key(
                        tf.getPattern().getSerializedName(),
                        tf.getBaseColor().getSerializedName(),
                        tf.getPatternColor().getSerializedName());
                if (FishVariants.isDefault(variant))
                    continue; // entity data not synced yet: the fish is read again on a later poll
                if (FishVariants.of(variant) == null && UNKNOWN_SEEN.add(variant))
                    Channels.PROBES.write(new ChannelRow.FishVariant(variant, e.getX(), e.getY(), e.getZ()));
                cur.put(
                        e.getUUID().toString(),
                        new PondSet.Fish(e.getUUID().toString(), e.getX(), e.getY(), e.getZ(), variant));
            }
        }
        for (PondSet.Fish gone : live.values()) {
            if (!cur.containsKey(gone.uuid()))
                MATCHER.addRemoval(new CatchMatcher.Removal(gone.uuid(), gone.x(), gone.y(), gone.z(), now));
        }
        live = cur;
        WaterBodies wb = bodies;
        set.observe(
                cur.values(),
                now,
                wb == null
                        ? null
                        : (x, y, z) -> {
                            long t = Perf.start();
                            WaterBodies.Body b = wb.bodyOf(x, y, z, now);
                            Perf.end(MapPerfKeys.WATER_FILL, t);
                            return b;
                        });
        for (CatchMatcher.Result r : MATCHER.step(now)) record(world, set, r);
        if (set.dirty && now - lastSave >= SAVE_MS) save(world, set);
    }

    /** A clean chat line: a "You caught ...!" line becomes a pending catch at the player's position. */
    public static void onChat(String clean) {
        Minecraft mc = Minecraft.getInstance();
        if (!AdvancedMapSettings.sampling()) return; // "Pause world sampling"
        if (!Session.saving()
                || mc.player == null
                || activeWorld == null
                || !activeWorld.equals(MapModule.observedWorld())) return;
        CatchParser.Catch c = CatchParser.parse(clean);
        if (c == null) return;
        MATCHER.addCatch(c, System.currentTimeMillis(), mc.player.getX(), mc.player.getY(), mc.player.getZ());
    }

    /** The ponds of a map world: the live set for the active one, else what the file holds (read once per launch). */
    public static List<Pond> ponds(String world) {
        if (world == null) return List.of();
        return Collections.<Pond>unmodifiableList(
                set(world).ponds); // a view: the map reads it every frame (main thread, no changes during a draw)
    }

    /** The change counter of a world's ponds (the map's spatial index rebuilds when it moves). */
    public static long version(String world) {
        return world == null ? 0 : set(world).version();
    }

    /** Writes whatever is unsaved for the world (ponds.json) and flushes fish.jsonl: a capture copies the folder right after. */
    public static void saveNow(String world) {
        PondSet s = world == null ? null : SETS.get(world);
        if (s != null && s.dirty) save(world, s);
        flush();
    }

    public static void flush() {
        if (fishWriter != null) fishWriter.flush();
    }

    private static void record(String world, PondSet set, CatchMatcher.Result r) {
        Pond p = set.credit(r);
        Json row = Session.baseRow("fish_catch")
                .put("pondId", p == null ? -1 : p.id())
                .put("matched", r.fish() != null)
                .put("species", r.catchLine().species())
                .put("item", r.catchLine().item())
                .put("count", r.catchLine().count())
                .put("x", Math.round(r.fish() != null ? r.fish().x() : r.px()))
                .put("y", Math.round(r.fish() != null ? r.fish().y() : r.py()))
                .put("z", Math.round(r.fish() != null ? r.fish().z() : r.pz()))
                .put("caught", r.t());
        if (fishWriter == null || !world.equals(fishWriterWorld)) {
            if (fishWriter != null) fishWriter.close();
            File f = file(world, "fish.jsonl");
            f.getParentFile().mkdirs();
            fishWriter = new JsonlWriter(f);
            fishWriterWorld = world;
        }
        fishWriter.write(row.toString());
    }

    /** The loaded level as a grid for the flood fill: water of any kind (source, flowing, waterlogged), loaded = a full chunk is there. */
    private static WaterBodies.Grid grid(ClientLevel level) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        return new WaterBodies.Grid() {
            public boolean water(int x, int y, int z) {
                return level.getFluidState(pos.set(x, y, z)).is(FluidTags.WATER);
            }

            public boolean loaded(int x, int z) {
                return level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false) != null;
            }
        };
    }

    private static PondSet set(String world) {
        PondSet s = SETS.computeIfAbsent(world, w -> PondStore.load(file(w, "ponds.json"), w));
        if (PackLayer.stale(PACK_MERGED, world)) { // the pack was attached or replaced since this world was last merged
            String pack = PackLayer.text(world, "ponds.json");
            if (pack != null)
                try {
                    s.mergeUnder(PondStore.fromJson(pack, world));
                } catch (RuntimeException err) {
                    Failures.skipped("PondObserver.set", err);
                }
        }
        return s;
    }

    private static final Map<String, Long> PACK_MERGED = new HashMap<>();

    private static File file(String world, String name) {
        return Observations.file(Session.baseDir(), world, name);
    }

    private static void save(String world, PondSet set) {
        PondStore.save(file(world, "ponds.json"), set);
        lastSave = System.currentTimeMillis();
    }

    private static void saveActive() {
        PondSet s = activeWorld == null ? null : SETS.get(activeWorld);
        if (s != null && s.dirty) save(activeWorld, s);
    }

    /** Not capturing / no map world: nothing is tracked; the live fish are forgotten without removals. */
    private static void forget() {
        if (activeWorld == null) return;
        saveActive();
        live = new HashMap<>();
        MATCHER.clear();
        bodies = null;
        activeWorld = null;
        lastLevel = null;
    }

    public static void onDisconnect() {
        forget();
        if (fishWriter != null) fishWriter.flush();
    }

    private PondObserver() {}
}
