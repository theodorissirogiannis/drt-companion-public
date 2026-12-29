package com.drtheory.companion.feature.map.obs.places;

import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.obs.api.Observations;
import com.drtheory.companion.feature.map.obs.api.PackLayer;
import com.drtheory.companion.feature.map.obs.places.BeaconStore.Beacon;
import com.drtheory.companion.feature.map.waypoints.api.Waypoints;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeaconBeamBlock;
import net.minecraft.world.level.block.entity.BeaconBeamOwner;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * The beacons of a conquest (a capture-the-flag fight): found among the loaded chunks' block entities once a second while the map world is a
 * {@code conquest-*} one, read from the client block entity (a beam showing = active; its colour = the last beam section's, i.e. the stained glass
 * above) and kept per conquest in {@code beacons.json} ({@link BeaconStore}). The active ones seen now also get a waypoint in the beam's colour
 * ({@link Waypoints#setAuto}): set while the beacon shows a beam, gone when it turns off, when the conquest ends or when you leave. Main thread.
 */
public final class Beacons {

    private static final int SCAN_TICKS = 20, MAX_RADIUS = 16;
    private static final long SAVE_EVERY_MS = 5000L;
    private static final Map<String, List<Beacon>> SETS = new HashMap<>();
    private static final Map<String, Integer> VERSIONS = new HashMap<>();
    private static String autoWorld;
    private static final Set<String> DIRTY = new HashSet<>();
    private static long savedAt;

    public static boolean allowed(String world) {
        return MapWorld.isConquest(world);
    }

    public static File file(String world) {
        return Observations.file(Session.baseDir(), world, "beacons.json");
    }

    private static final Map<String, Long> PACK_MERGED = new HashMap<>();

    private static List<Beacon> set(String world) {
        List<Beacon> list = SETS.computeIfAbsent(world, w -> BeaconStore.load(file(w)));
        if (PackLayer.stale(
                PACK_MERGED, world)) { // the map pack's beacons go under the observed ones (what was seen in game wins)
            String pack = PackLayer.text(world, "beacons.json");
            if (pack != null)
                try {
                    if (BeaconStore.mergeUnder(list, BeaconStore.parse(pack)) > 0) {
                        DIRTY.add(world);
                        VERSIONS.merge(world, 1, Integer::sum);
                    }
                } catch (RuntimeException err) {
                    Failures.skipped("Beacons.set", err);
                }
        }
        return list;
    }

    /** A copy of the world's beacons (empty for a world that cannot have any). */
    public static List<Beacon> list(String world) {
        return allowed(world) ? new ArrayList<>(set(world)) : List.of();
    }

    /** Loads the world's beacons so an export finds the file. */
    public static void sync(String world) {
        if (allowed(world)) set(world);
        flush(System.currentTimeMillis(), true);
    }

    /** Called every client tick with the map world ({@link MapModule#world()}). */
    public static void tick(Minecraft mc, String world, String worldDim) {
        long now = System.currentTimeMillis();
        boolean here = allowed(world)
                && mc.level != null
                && mc.player != null
                && mc.level.dimension().identifier().toString().equals(worldDim);
        if (!here) {
            clearWaypoints();
            flush(now, true);
            return;
        }
        if (mc.level.getGameTime() % SCAN_TICKS != 0) {
            flush(now, false);
            return;
        }
        List<Beacon> list = set(world);
        List<WorldCatalog.Place> auto = new ArrayList<>();
        int cx = mc.player.getBlockX() >> 4,
                cz = mc.player.getBlockZ() >> 4,
                r = Math.min(MAX_RADIUS, Math.max(2, mc.options.getEffectiveRenderDistance()));
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                LevelChunk chunk = mc.level.getChunkSource().getChunk(cx + dx, cz + dz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof BeaconBlockEntity bb) || be.isRemoved()) continue;
                    BlockPos p = be.getBlockPos();
                    List<BeaconBeamOwner.Section> sections = bb.getBeamSections();
                    boolean active = !sections.isEmpty();
                    int rgb = 0xFFFFFF;
                    if (active)
                        rgb = sections.get(sections.size() - 1).getColor()
                                & 0xFFFFFF; // primary source: the beam's own sections (the glass above, as the game
                    // mixed it)
                    else {
                        int glass = glassColour(
                                mc.level,
                                p); // no beam shown: the stained glass above gives the colour the beam will have
                        if (glass >= 0) rgb = glass;
                        else
                            for (Beacon old : list)
                                if (old.x() == p.getX() && old.y() == p.getY() && old.z() == p.getZ())
                                    rgb = old.rgb(); // no glass either: keep the last colour
                    }
                    if (BeaconStore.apply(list, p.getX(), p.getY(), p.getZ(), rgb, active, now)) {
                        DIRTY.add(world);
                        VERSIONS.merge(world, 1, Integer::sum);
                    }
                    if (active)
                        auto.add(new WorldCatalog.Place(
                                "Beacon (" + BeaconColors.name(rgb) + ")",
                                0,
                                p.getX(),
                                p.getY(),
                                p.getZ(),
                                world,
                                rgb));
                }
            }
        Waypoints.setAuto(auto);
        autoWorld = world;
        flush(now, false);
    }

    /** The colour the stained glass (or pane) above the beacon gives its beam ({@link BeaconColors#colourAbove}), or -1 when there is none in the open column. */
    static int glassColour(Level level, BlockPos beacon) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        return BeaconColors.colourAbove(
                y -> {
                    BlockState st = level.getBlockState(at.set(beacon.getX(), y, beacon.getZ()));
                    if (st.getBlock() instanceof BeaconBeamBlock bb)
                        return bb.getColor().getTextureDiffuseColor() & 0xFFFFFF;
                    return st.getLightDampening() >= 15
                            ? BeaconColors.STOP
                            : BeaconColors.PASS; // like the game: only an opaque block (bedrock too) ends the beam
                },
                beacon.getY() + 1,
                level.getMaxY());
    }

    private static void clearWaypoints() {
        if (autoWorld == null) return;
        Waypoints.setAuto(List.of());
        autoWorld = null;
    }

    private static void flush(long now, boolean force) {
        if (DIRTY.isEmpty() || (!force && now - savedAt < SAVE_EVERY_MS)) return;
        savedAt = now;
        for (String w : DIRTY) BeaconStore.save(file(w), SETS.get(w));
        DIRTY.clear();
    }

    private Beacons() {}
}
