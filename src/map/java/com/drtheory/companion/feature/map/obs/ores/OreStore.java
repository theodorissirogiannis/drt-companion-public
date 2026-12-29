package com.drtheory.companion.feature.map.obs.ores;

import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.obs.ObsFiles;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.concurrent.Future;

/**
 * {@code ores.json}: the saved form of an {@link OreSet}. Written compact (the border-block lists
 * of a large world would make pretty printing slow and big), one vein per object. Totals and centre are written for
 * readers and recomputed on load. Pure Gson, no Minecraft types.
 */
public final class OreStore {

    /**
     * 2: only exposed ore counts; 3: {@code backAt} replaces {@code respawnedAt}; 4: only the ten DR ores, typed by block id
     * path ({@code deepslate_iron_ore}) instead of the vanilla name ({@code iron}). Older files are discarded (the old types
     * cannot be mapped: "iron" merged two DR ores; a capture or the cave scan finds the veins again); 5: same data, veins
     * within 3 blocks of each other are one vein. Format 4 files are read and re-clustered on load.
     */
    public static final int FORMAT = 5;

    /**
     * Version 5 (a file's legacy {@code format} is its version when it has no {@code version}), the legacy {@code format} 5 written next to
     * it. The step to 4 is for every older file (no format, 1, 2, 3): the veins go (the step logs the count only; the load keeps the old file as {@code <name>.v<N>.bak})
     * by the load. The history (git: 8757be1, dfddc9f, 588b51c, 0a3b271) shows nothing to map them from: format 1 counted buried ore
     * ({@code exposed} was a different test), format 2 and 3 typed veins by vanilla name ({@code iron} merged two DR ores). Version 4
     * to 5 changes no key; the veins within 3 blocks of each other are joined by {@link OreSet#recluster} after every load.
     */
    public static final Schema SCHEMA = Schema.withLegacy(
            5,
            "format",
            FORMAT,
            new Schema.Migration(0, 4, OreStore::dropUnmappable),
            new Schema.Migration(1, 4, OreStore::dropUnmappable),
            new Schema.Migration(2, 4, OreStore::dropUnmappable),
            new Schema.Migration(3, 4, OreStore::dropUnmappable));

    private static JsonObject dropUnmappable(JsonObject o) {
        int n = o.has("veins") && o.get("veins").isJsonArray()
                ? o.getAsJsonArray("veins").size()
                : 0;
        o.add("veins", new JsonArray());
        o.remove("nextId");
        if (n > 0)
            Failures.note("ores.json" + ObsFiles.worldOf(o) + ": " + n
                    + " veins of an older format were dropped (their ore types cannot be told apart; a capture or the cave scan finds"
                    + " them again)");
        return o;
    }

    public static String toJson(OreSet set) {
        JsonObject o = SCHEMA.header();
        o.addProperty("world", set.world);
        o.addProperty("nextId", set.nextId);
        JsonArray arr = new JsonArray();
        for (OreVeinData v : set.veins) {
            int[] b = v.box();
            JsonObject j = new JsonObject();
            j.addProperty("id", v.id);
            j.addProperty("type", v.type);
            j.addProperty("count", v.count());
            j.addProperty("centerX", v.centerX());
            j.addProperty("centerY", v.centerY());
            j.addProperty("centerZ", v.centerZ());
            j.addProperty("minX", b[0]);
            j.addProperty("maxX", b[1]);
            j.addProperty("minY", b[2]);
            j.addProperty("maxY", b[3]);
            j.addProperty("minZ", b[4]);
            j.addProperty("maxZ", b[5]);
            j.addProperty("firstSeen", v.firstSeen);
            j.addProperty("lastSeen", v.lastSeen);
            j.addProperty("mined", v.mined);
            j.addProperty("minedAt", v.minedAt);
            j.addProperty("minedCount", v.minedCount);
            j.addProperty("backAt", v.backAt);
            JsonArray parts = new JsonArray();
            for (OreCluster p : v.parts) {
                JsonObject q = new JsonObject();
                q.addProperty("cx", p.cx);
                q.addProperty("cz", p.cz);
                q.addProperty("count", p.count);
                q.addProperty("minX", p.minX);
                q.addProperty("maxX", p.maxX);
                q.addProperty("minY", p.minY);
                q.addProperty("maxY", p.maxY);
                q.addProperty("minZ", p.minZ);
                q.addProperty("maxZ", p.maxZ);
                q.addProperty("nearSurface", p.nearSurface);
                q.addProperty("gone", p.gone);
                JsonArray edge = new JsonArray();
                for (long e : p.edge) edge.add(e);
                q.add("edge", edge);
                parts.add(q);
            }
            j.add("parts", parts);
            arr.add(j);
        }
        o.add("veins", arr);
        return Gsons.prettyRows(o);
    }

    public static OreSet fromJson(String json, String world) {
        OreSet set = new OreSet(world);
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        if (SCHEMA.versionOf(o) < 4) return set; // an older file read without its step: nothing to read from it
        set.nextId = Math.max(1, o.has("nextId") ? o.get("nextId").getAsInt() : 1);
        for (JsonElement e : o.getAsJsonArray("veins")) {
            JsonObject j = e.getAsJsonObject();
            OreVeinData v =
                    new OreVeinData(j.get("id").getAsInt(), j.get("type").getAsString());
            v.firstSeen = lng(j, "firstSeen");
            v.lastSeen = lng(j, "lastSeen");
            v.mined = j.has("mined") && j.get("mined").getAsBoolean();
            v.minedAt = lng(j, "minedAt");
            v.minedCount = j.has("minedCount") ? j.get("minedCount").getAsInt() : 0;
            v.backAt = lng(j, "backAt");
            for (JsonElement pe : j.getAsJsonArray("parts")) {
                JsonObject q = pe.getAsJsonObject();
                OreCluster p = new OreCluster();
                p.type = v.type;
                p.cx = q.get("cx").getAsInt();
                p.cz = q.get("cz").getAsInt();
                p.count = q.get("count").getAsInt();
                p.minX = q.get("minX").getAsInt();
                p.maxX = q.get("maxX").getAsInt();
                p.minY = q.get("minY").getAsInt();
                p.maxY = q.get("maxY").getAsInt();
                p.minZ = q.get("minZ").getAsInt();
                p.maxZ = q.get("maxZ").getAsInt();
                p.nearSurface = q.has("nearSurface") && q.get("nearSurface").getAsBoolean();
                p.gone = q.has("gone") && q.get("gone").getAsBoolean();
                JsonArray edge = q.has("edge") ? q.getAsJsonArray("edge") : new JsonArray();
                p.edge = new long[edge.size()];
                for (int i = 0; i < p.edge.length; i++) p.edge[i] = edge.get(i).getAsLong();
                v.parts.add(p);
            }
            set.veins.add(v);
            set.nextId = Math.max(set.nextId, v.id + 1);
        }
        set.reindex();
        set.recluster(); // files written under the tighter touching rule: join what now belongs together
        return set;
    }

    private static JsonStore<OreSet> store(String world) {
        return ObsFiles.store(
                        text -> fromJson(text, world),
                        set -> {
                            OreSet copy =
                                    set.snapshot(); // JSON of a big world costs tens of ms: built on the IO thread from
                            // this copy
                            return () -> toJson(copy);
                        },
                        () -> new OreSet(world))
                .versioned(SCHEMA)
                .tracking(set -> set.dirty = false, set -> set.dirty = true);
    }

    /** Loads the file, or an empty set when it is missing; an unreadable file is kept as {@code .bad-<epoch>}. */
    public static OreSet load(File f, String world) {
        return store(world).load(f);
    }

    /** Saves on a background thread ({@link ObsIo}) from a copy taken now. Returns the task to wait on. */
    public static Future<?> saveAsync(File f, OreSet set) {
        return store(set.world).saveAsync(f, set);
    }

    /** Returns when the file is written (after any earlier background save of it). */
    public static void save(File f, OreSet set) {
        store(set.world).saveAndWait(f, set);
    }

    private static long lng(JsonObject j, String k) {
        return j.has(k) ? j.get(k).getAsLong() : 0L;
    }

    private OreStore() {}
}
