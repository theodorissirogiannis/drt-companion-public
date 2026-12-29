package com.drtheory.companion.feature.map.obs.places;

import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.core.io.NameIds;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.obs.places.api.Npc;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** {@code npcs.json}: the saved form of the remembered NPCs and the format of the bundled resource ({@code {"npcs":[{name, role, world, x, y, z, subRegion}]}}). Pure Gson. */
public final class NpcStore {

    /**
     * Version 2: every NPC's {@code name} gets {@code id} and its {@code subRegion} gets {@code subRegionId} next to it (D3.6). Files from
     * before the version have none and read as version 0.
     */
    public static final Schema SCHEMA = Schema.of(2, new Schema.Migration(1, 2, NpcStore::addIds));

    private static JsonObject addIds(JsonObject o) {
        if (o.has("npcs") && o.get("npcs").isJsonArray())
            for (JsonElement e : o.getAsJsonArray("npcs")) if (e.isJsonObject()) putIds(e.getAsJsonObject());
        return o;
    }

    private static void putIds(JsonObject j) {
        NameIds.put(j, "name", "id");
        NameIds.put(j, "subRegion", "subRegionId");
    }

    public static String toJson(NpcSet set) {
        JsonObject o = SCHEMA.header();
        o.addProperty("world", set.world);
        JsonArray a = new JsonArray();
        for (Npc n : set.npcs) {
            JsonObject j = new JsonObject();
            j.addProperty("name", n.name());
            j.addProperty("role", n.role());
            j.addProperty("x", n.x());
            j.addProperty("y", n.y());
            j.addProperty("z", n.z());
            if (n.subRegion() != null) j.addProperty("subRegion", n.subRegion());
            putIds(j);
            a.add(j);
        }
        o.add("npcs", a);
        return Gsons.prettyRows(o);
    }

    /** The NPCs of a world in a file's text; entries with a "world" of another world are skipped (a file without one is all this world's). */
    public static List<Npc> parse(String json, String world) {
        return parse(json, world, null);
    }

    /** As above; rows outside the world's bounds ({@link com.drtheory.companion.core.domain.world.MapWorld#contains}) are left out and counted in {@code rejected[0]} when given. */
    public static List<Npc> parse(String json, String world, int[] rejected) {
        List<Npc> out = new ArrayList<>();
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        if (!o.has("npcs")) return out;
        for (JsonElement e : o.getAsJsonArray("npcs")) {
            JsonObject j = e.getAsJsonObject();
            if (j.has("world") && !j.get("world").getAsString().equals(world)) continue;
            if (!MapWorld.contains(world, j.get("x").getAsDouble(), j.get("z").getAsDouble())) {
                if (rejected != null) rejected[0]++; // filed under the wrong world
                continue;
            }
            out.add(new Npc(
                    j.get("name").getAsString(),
                    j.has("role") ? j.get("role").getAsString() : "",
                    j.get("x").getAsDouble(),
                    j.has("y") ? j.get("y").getAsDouble() : 0,
                    j.get("z").getAsDouble(),
                    j.has("subRegion") ? j.get("subRegion").getAsString() : null));
        }
        return out;
    }

    private static JsonStore<NpcSet> store(String world) {
        return JsonStore.of(
                        text -> {
                            NpcSet set = new NpcSet(world);
                            int[] rejected = new int[1];
                            set.npcs.addAll(parse(text, world, rejected));
                            set.rejected = rejected[0];
                            set.dirty = rejected[0] > 0; // the next save writes the file without them
                            return set;
                        },
                        NpcStore::toJson,
                        () -> new NpcSet(world))
                .versioned(SCHEMA)
                .tracking(set -> set.dirty = false, set -> set.dirty = true)
                .afterLoad((set, f) -> {
                    if (set.rejected > 0) AtomicFiles.keepBackup(f); // the old file stays as npcs.json.bak
                });
    }

    /** Loads the file, or an empty set when it is missing; an unreadable file is kept as {@code .bad-<epoch>}. */
    public static NpcSet load(File f, String world) {
        return store(world).load(f);
    }

    public static void save(File f, NpcSet set) {
        store(set.world).save(f, set);
    }

    private NpcStore() {}
}
