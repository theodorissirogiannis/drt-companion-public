package com.drtheory.companion.feature.map.region;

import com.drtheory.companion.core.domain.DrWorlds;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.io.JsonlWriter;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.session.SessionLocation;
import java.io.File;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.Minecraft;

/**
 * regions.jsonl (always on while capturing; map data, so not a run file: {@code map/observations/<world>/regions.jsonl},
 * <world> = {@link MapModule#world()}, nothing while there is none): DR's region tab (boss bar "Cyrene ›
 * Cyrene Plains" + zone icon, parsed by the HUD's boss-bar tick, held in {@link SessionLocation}) carries no coordinates, so each row pairs what the tab shows
 * with where the player stands. The map module learns region / sub-region extents (with height) from these samples.
 * A row is written when the player moved >= 4 blocks (3-D) since the last sample, or when area / region / zone changed
 * (that row has {@code change:true} and the previous values); at most one row per 0.5 s; nothing while no region tab is shown.
 */
public final class RegionLog {

    private static final double MIN_MOVE = 4.0;
    private static final long MIN_GAP_MS = 500L;

    private static String area, region, zone; // values of the last sample
    private static int lx, ly, lz;
    private static boolean have;
    private static long lastMs;
    private static final Set<String> PURGED = new HashSet<>();
    private static String writerWorld;
    private static JsonlWriter writer;

    public static void tick(Minecraft mc) {
        if (!Session.saving() || mc.player == null || mc.level == null) return;
        long now = System.currentTimeMillis();
        SessionLocation.Tab p = liveTab(SessionLocation.tab(), SessionLocation.tabAt(), now);
        if (p == null) return;
        String world = MapModule.observedWorld();
        if (!mayWrite(
                world,
                MapModule.worldDimension(),
                mc.level.dimension().identifier().toString())) return;
        if (now - lastMs < MIN_GAP_MS) return;
        int x = mc.player.getBlockX(), y = mc.player.getBlockY(), z = mc.player.getBlockZ();
        boolean changed = have
                && !(Objects.equals(area, p.area())
                        && Objects.equals(region, p.region())
                        && Objects.equals(zone, p.zone()));
        if (have && !changed) {
            double dx = x - lx, dy = y - ly, dz = z - lz;
            if (dx * dx + dy * dy + dz * dz < MIN_MOVE * MIN_MOVE) return;
        }
        Json row = Session.baseRow("region_sample")
                .put("area", p.area())
                .put("region", p.region())
                .put("zone", p.zone())
                .put("x", x)
                .put("y", y)
                .put("z", z);
        if (changed)
            row.put("change", true)
                    .put("fromArea", area)
                    .put("fromRegion", region)
                    .put("fromZone", zone);
        writer(world).write(row.toString());
        RegionGrids.add(world, p.area(), p.region(), p.zone(), x, y, z);
        area = p.area();
        region = p.region();
        zone = p.zone();
        lx = x;
        ly = y;
        lz = z;
        have = true;
        lastMs = now;
    }

    /**
     * The region tab to sample, or null: none shown, no area or region on it, an instance area ("Dungeon" lingers on the tab just after
     * leaving one), or a tab read more than a second ago (stale values must not label new ground). It is the tab {@link SessionLocation} holds, read
     * from the boss bars on the tick, so no HUD setting decides it.
     */
    public static SessionLocation.Tab liveTab(SessionLocation.Tab tab, long tabAt, long now) {
        if (tab == null || now - tabAt > 1000L) return null;
        if (tab.area() == null && tab.region() == null) return null;
        return MapWorld.isInstanceArea(tab.area()) ? null : tab;
    }

    /**
     * Region samples describe the overworld's worlds only: the world must be one that was resolved in the dimension the player is in now
     * (the first tick after a dimension change still holds the old world, which labelled a dungeon's ground "Cyrene Plains"), and that
     * dimension must be the overworld (never a dungeon, rift or village instance).
     */
    public static boolean mayWrite(String world, String worldDimension, String currentDimension) {
        return world != null
                && currentDimension != null
                && currentDimension.equals(worldDimension)
                && DrWorlds.OVERWORLD.equals(currentDimension);
    }

    private static JsonlWriter writer(String world) {
        if (writer == null || !world.equals(writerWorld)) {
            if (writer != null) writer.close();
            File f = new File(Session.baseDir(), "map/observations/" + world + "/regions.jsonl");
            f.getParentFile().mkdirs();
            if (PURGED.add(f.getPath()))
                RegionRows.purgeOnce(f); // drops the instance rows older versions leaked into this file
            writer = new JsonlWriter(f);
            writerWorld = world;
        }
        return writer;
    }

    public static void flush() {
        if (writer != null) writer.flush();
    }

    private RegionLog() {}
}
