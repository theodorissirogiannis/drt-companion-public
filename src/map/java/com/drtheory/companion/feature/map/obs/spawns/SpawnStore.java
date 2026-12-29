package com.drtheory.companion.feature.map.obs.spawns;

import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.core.io.NameIds;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.obs.ObsFiles;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.concurrent.Future;

/**
 * {@code spawns.json}: the pretty-printed saved form of a {@link SpawnSet}. Centre, seen count and
 * the respawn estimate are written for readers and recomputed on load. Pure Gson, no Minecraft types.
 */
public final class SpawnStore {

    /**
     * Version 2: every area's mob name {@code base} gets {@code baseId} next to it (D3.6). Files from before the version have none and read as
     * version 0; they and version 1 files differ only by that id.
     */
    public static final Schema SCHEMA = Schema.of(2, new Schema.Migration(1, 2, SpawnStore::addIds));

    private static JsonObject addIds(JsonObject o) {
        if (o.has("areas") && o.get("areas").isJsonArray())
            for (JsonElement e : o.getAsJsonArray("areas"))
                if (e.isJsonObject()) NameIds.put(e.getAsJsonObject(), "base", "baseId");
        return o;
    }

    public static String toJson(SpawnSet set) {
        return Gsons.PRETTY.toJson(toTree(set));
    }

    /** The set as a JSON tree (a copy: nothing in it points back into the set). */
    static JsonObject toTree(SpawnSet set) {
        JsonObject o = SCHEMA.header();
        o.addProperty("world", set.world);
        o.addProperty("nextId", set.nextId);
        JsonArray arr = new JsonArray();
        for (SpawnAreaData a : set.areas) {
            JsonObject j = new JsonObject();
            j.addProperty("id", a.id);
            j.addProperty("base", a.base);
            NameIds.put(j, "base", "baseId");
            j.addProperty("tier", a.tier);
            j.addProperty("elite", a.elite);
            if (a.flip) j.addProperty("flip", true);
            j.addProperty("minX", a.minX);
            j.addProperty("maxX", a.maxX);
            j.addProperty("minY", a.minY);
            j.addProperty("maxY", a.maxY);
            j.addProperty("minZ", a.minZ);
            j.addProperty("maxZ", a.maxZ);
            j.addProperty("centerX", a.centerX());
            j.addProperty("centerY", a.centerY());
            j.addProperty("centerZ", a.centerZ());
            j.addProperty("peakAlive", a.peakAlive);
            j.addProperty("seenMobs", a.uuids.size());
            j.addProperty("kills", a.kills);
            j.addProperty("respawnEstimateMs", a.respawnEstimate());
            j.addProperty("firstSeen", a.firstSeen);
            j.addProperty("lastSeen", a.lastSeen);
            j.add("levels", ObsFiles.counts(a.levels));
            j.add("names", ObsFiles.counts(a.names));
            j.add("types", ObsFiles.counts(a.types));
            JsonArray r = new JsonArray();
            a.respawnMs.forEach(r::add);
            j.add("respawnMs", r);
            JsonArray u = new JsonArray();
            a.uuids.stream().sorted().forEach(u::add);
            j.add("uuids", u);
            arr.add(j);
        }
        o.add("areas", arr);
        return o;
    }

    public static SpawnSet fromJson(String json, String world) {
        SpawnSet set = new SpawnSet(world);
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        set.nextId = Math.max(1, ObsFiles.num(o, "nextId"));
        for (JsonElement e : o.getAsJsonArray("areas")) {
            JsonObject j = e.getAsJsonObject();
            SpawnAreaData a = new SpawnAreaData(
                    j.get("id").getAsInt(),
                    j.get("base").getAsString(),
                    ObsFiles.num(j, "tier"),
                    j.has("elite") && j.get("elite").getAsBoolean(),
                    0,
                    0,
                    0);
            a.flip = j.has("flip") && j.get("flip").getAsBoolean();
            a.minX = ObsFiles.dbl(j, "minX");
            a.maxX = ObsFiles.dbl(j, "maxX");
            a.minY = ObsFiles.dbl(j, "minY");
            a.maxY = ObsFiles.dbl(j, "maxY");
            a.minZ = ObsFiles.dbl(j, "minZ");
            a.maxZ = ObsFiles.dbl(j, "maxZ");
            a.peakAlive = ObsFiles.num(j, "peakAlive");
            a.kills = ObsFiles.num(j, "kills");
            a.firstSeen = ObsFiles.lng(j, "firstSeen");
            a.lastSeen = ObsFiles.lng(j, "lastSeen");
            ObsFiles.readCounts(j, "levels", (k, v) -> a.levels.put(Integer.parseInt(k), v));
            ObsFiles.readCounts(j, "names", a.names::put);
            ObsFiles.readCounts(j, "types", a.types::put);
            if (j.has("respawnMs")) for (JsonElement r : j.getAsJsonArray("respawnMs")) a.addSample(r.getAsLong());
            if (j.has("uuids")) for (JsonElement u : j.getAsJsonArray("uuids")) a.uuids.add(u.getAsString());
            set.add(a);
        }
        return set;
    }

    private static JsonStore<SpawnSet> store(String world) {
        return ObsFiles.store(
                        text -> fromJson(text, world),
                        set -> {
                            JsonObject tree = toTree(set);
                            return () -> Gsons.PRETTY.toJson(tree);
                        },
                        () -> new SpawnSet(world))
                .versioned(SCHEMA)
                .tracking(set -> set.dirty = false, set -> set.dirty = true);
    }

    /** Loads the file, or an empty set when it is missing; an unreadable file is kept as {@code .bad-<epoch>}. */
    public static SpawnSet load(File f, String world) {
        return store(world).load(f);
    }

    public static void save(File f, SpawnSet set) {
        store(set.world).save(f, set);
    }

    /** Builds the tree now and prints / writes it on a background thread. Returns the task to wait on. */
    public static Future<?> saveAsync(File f, SpawnSet set) {
        return store(set.world).saveAsync(f, set);
    }

    private SpawnStore() {}
}
