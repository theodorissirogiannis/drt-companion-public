package com.drtheory.companion.feature.map.obs.ponds;

import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.Map;

/**
 * {@code ponds.json}: the pretty-printed saved form of a {@link PondSet}. The centre is written
 * for readers and recomputed on load. Pure Gson, no Minecraft types.
 */
public final class PondStore {

    /** Version 1: files from before the version have none and read as version 0 with the same content. */
    public static final Schema SCHEMA = Schema.of(1);

    public static String toJson(PondSet set) {
        JsonObject o = SCHEMA.header();
        o.addProperty("world", set.world);
        o.addProperty("nextId", set.nextId);
        JsonArray arr = new JsonArray();
        for (PondData p : set.ponds) {
            JsonObject j = new JsonObject();
            j.addProperty("id", p.id);
            j.addProperty("minX", p.minX);
            j.addProperty("maxX", p.maxX);
            j.addProperty("minY", p.minY);
            j.addProperty("maxY", p.maxY);
            j.addProperty("minZ", p.minZ);
            j.addProperty("maxZ", p.maxZ);
            j.addProperty("centerX", p.centerX());
            j.addProperty("centerY", p.centerY());
            j.addProperty("centerZ", p.centerZ());
            j.addProperty("peakFish", p.peakFish);
            j.addProperty("seenFish", p.fishUuids.size());
            j.addProperty("lastSeen", p.lastSeen);
            if (p.variant != null) j.addProperty("variant", p.variant);
            if (!p.fishVariants.isEmpty()) {
                JsonObject fv = new JsonObject();
                p.fishVariants.forEach(fv::addProperty);
                j.add("fishVariants", fv);
            }
            if (p.hasLast) {
                j.addProperty("lastFishX", p.lastX);
                j.addProperty("lastFishY", p.lastY);
                j.addProperty("lastFishZ", p.lastZ);
            }
            if (p.seenN > 0) {
                j.addProperty("seenN", p.seenN);
                j.addProperty("seenSumX", p.seenSumX);
                j.addProperty("seenSumZ", p.seenSumZ);
                j.addProperty("seenMinX", p.seenMinX);
                j.addProperty("seenMaxX", p.seenMaxX);
                j.addProperty("seenMinZ", p.seenMinZ);
                j.addProperty("seenMaxZ", p.seenMaxZ);
            }
            j.addProperty("catches", p.catches);
            j.addProperty("unmatched", p.unmatched);
            j.addProperty("firstCatch", p.firstCatch);
            j.addProperty("lastCatch", p.lastCatch);
            j.add("species", counts(p.species));
            j.add("items", counts(p.items));
            JsonArray u = new JsonArray();
            p.fishUuids.stream().sorted().forEach(u::add);
            j.add("fishUuids", u);
            arr.add(j);
        }
        o.add("ponds", arr);
        return Gsons.PRETTY.toJson(o);
    }

    public static PondSet fromJson(String json, String world) {
        PondSet set = new PondSet(world);
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        set.nextId = Math.max(1, o.has("nextId") ? o.get("nextId").getAsInt() : 1);
        for (JsonElement e : o.getAsJsonArray("ponds")) {
            JsonObject j = e.getAsJsonObject();
            PondData p = new PondData(j.get("id").getAsInt(), world, 0, 0, 0);
            p.minX = j.get("minX").getAsDouble();
            p.maxX = j.get("maxX").getAsDouble();
            p.minY = j.get("minY").getAsDouble();
            p.maxY = j.get("maxY").getAsDouble();
            p.minZ = j.get("minZ").getAsDouble();
            p.maxZ = j.get("maxZ").getAsDouble();
            p.peakFish = num(j, "peakFish");
            p.lastSeen = lng(j, "lastSeen");
            p.variant = j.has("variant") ? j.get("variant").getAsString() : null;
            if (j.has("fishVariants"))
                for (Map.Entry<String, JsonElement> fe :
                        j.getAsJsonObject("fishVariants").entrySet())
                    p.fishVariants.put(fe.getKey(), fe.getValue().getAsString());
            if (j.has("lastFishX")) {
                p.lastX = j.get("lastFishX").getAsDouble();
                p.lastY = j.get("lastFishY").getAsDouble();
                p.lastZ = j.get("lastFishZ").getAsDouble();
                p.hasLast = true;
            }
            if (j.has("seenN") && j.get("seenN").getAsInt() > 0) {
                p.seenN = j.get("seenN").getAsInt();
                p.seenSumX = j.get("seenSumX").getAsDouble();
                p.seenSumZ = j.get("seenSumZ").getAsDouble();
                p.seenMinX = j.get("seenMinX").getAsDouble();
                p.seenMaxX = j.get("seenMaxX").getAsDouble();
                p.seenMinZ = j.get("seenMinZ").getAsDouble();
                p.seenMaxZ = j.get("seenMaxZ").getAsDouble();
            }
            p.catches = num(j, "catches");
            p.unmatched = num(j, "unmatched");
            p.firstCatch = lng(j, "firstCatch");
            p.lastCatch = lng(j, "lastCatch");
            read(j, "species", p.species);
            read(j, "items", p.items);
            if (j.has("fishUuids"))
                for (JsonElement u : j.getAsJsonArray("fishUuids")) p.fishUuids.add(u.getAsString());
            set.ponds.add(p);
            set.nextId = Math.max(set.nextId, p.id + 1);
        }
        set.remerge(); // ponds saved under a tighter rule that now belong together
        return set;
    }

    private static JsonStore<PondSet> store(String world) {
        return JsonStore.of(text -> fromJson(text, world), PondStore::toJson, () -> new PondSet(world))
                .versioned(SCHEMA)
                .tracking(set -> set.dirty = false, set -> set.dirty = true);
    }

    /** Loads the file, or an empty set when it is missing; an unreadable file is kept as {@code .bad-<epoch>}. */
    public static PondSet load(File f, String world) {
        return store(world).load(f);
    }

    /** Writes via a temp file so a crash never leaves half a file. */
    public static void save(File f, PondSet set) {
        store(set.world).save(f, set);
    }

    private static JsonObject counts(Map<String, Integer> m) {
        JsonObject o = new JsonObject();
        m.forEach(o::addProperty);
        return o;
    }

    private static void read(JsonObject j, String key, Map<String, Integer> into) {
        if (!j.has(key)) return;
        for (Map.Entry<String, JsonElement> e : j.getAsJsonObject(key).entrySet())
            into.put(e.getKey(), e.getValue().getAsInt());
    }

    private static int num(JsonObject j, String k) {
        return j.has(k) ? j.get(k).getAsInt() : 0;
    }

    private static long lng(JsonObject j, String k) {
        return j.has(k) ? j.get(k).getAsLong() : 0L;
    }

    private PondStore() {}
}
