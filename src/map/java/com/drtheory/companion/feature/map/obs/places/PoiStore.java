package com.drtheory.companion.feature.map.obs.places;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * {@code map/observations/<dungeon>/pois.json}: {@code {"version":2,"pois":[{id,name,note,x,y,z,created}],"deleted":[id]}}. {@code deleted}
 * are tombstones: ids of points the player removed, so a map pack's copy of them is not merged back in. Version 1 files (no ids) load with
 * {@link Poi#legacyId} ids. Written through {@link AtomicFiles} (temp file and move); a file that cannot be parsed is kept as {@code .bad-<epoch>}
 * and loads as empty, so the next save does not destroy it. Rows without a position are skipped. Pure of Minecraft types.
 */
public final class PoiStore {

    public static final int VERSION = 2;

    /** Step to 2: a point of a version 1 file (no ids) gets {@link Poi#legacyId}, so a pack's copy of it matches the local one. */
    public static final Schema SCHEMA = Schema.of(
            VERSION, new Schema.Migration(0, 2, PoiStore::addIds), new Schema.Migration(1, 2, PoiStore::addIds));

    private static JsonObject addIds(JsonObject o) {
        if (!o.has("pois") || !o.get("pois").isJsonArray()) return o;
        for (JsonElement e : o.getAsJsonArray("pois")) {
            if (!e.isJsonObject()) continue;
            JsonObject p = e.getAsJsonObject();
            if (p.has("id") || !p.has("x") || !p.has("z")) continue;
            try {
                String name = p.has("name") ? p.get("name").getAsString() : null;
                // the id is what the Poi constructor makes of the same fields: name defaults and trim first
                Poi probe = new Poi(
                        null,
                        name,
                        null,
                        p.get("x").getAsInt(),
                        p.has("y") ? p.get("y").getAsInt() : 0,
                        p.get("z").getAsInt(),
                        0L);
                p.addProperty("id", probe.id());
            } catch (RuntimeException skip) {
                // a row that cannot be read stays as it is: parse skips it
            }
        }
        return o;
    }

    /** What a file holds: the points and the ids of the deleted ones. Mutable. */
    public record Data(List<Poi> pois, Set<String> deleted) {
        public Data() {
            this(new ArrayList<>(), new LinkedHashSet<>());
        }
    }

    public static String toJson(List<Poi> pois) {
        return toJson(new Data(new ArrayList<>(pois), new LinkedHashSet<>()));
    }

    public static String toJson(Data d) {
        JsonObject root = SCHEMA.header();
        JsonArray a = new JsonArray();
        for (Poi p : d.pois()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", p.id());
            o.addProperty("name", p.name());
            if (!p.note().isEmpty()) o.addProperty("note", p.note());
            o.addProperty("x", p.x());
            o.addProperty("y", p.y());
            o.addProperty("z", p.z());
            o.addProperty("created", p.created());
            a.add(o);
        }
        root.add("pois", a);
        JsonArray del = new JsonArray();
        for (String id : d.deleted()) del.add(id);
        root.add("deleted", del);
        return Gsons.PRETTY.toJson(root) + "\n";
    }

    /** Parses the text; throws {@link RuntimeException} when it is not a POI file (the caller decides what a damaged file means). */
    public static Data parse(String text) {
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        Data d = new Data();
        for (JsonElement e : root.getAsJsonArray("pois")) {
            try {
                JsonObject o = e.getAsJsonObject();
                if (!o.has("x") || !o.has("z")) continue;
                d.pois()
                        .add(new Poi(
                                o.has("id") ? o.get("id").getAsString() : null,
                                o.has("name") ? o.get("name").getAsString() : null,
                                o.has("note") ? o.get("note").getAsString() : null,
                                o.get("x").getAsInt(),
                                o.has("y") ? o.get("y").getAsInt() : 0,
                                o.get("z").getAsInt(),
                                o.has("created") ? o.get("created").getAsLong() : 0L));
            } catch (RuntimeException skip) {
                // one broken row does not lose the others
            }
        }
        if (root.has("deleted") && root.get("deleted").isJsonArray())
            for (JsonElement e : root.getAsJsonArray("deleted")) {
                try {
                    d.deleted().add(e.getAsString());
                } catch (RuntimeException skip) {
                    /* ignore */
                }
            }
        return d;
    }

    /** The points of a text (tombstones ignored). */
    public static List<Poi> fromJson(String text) {
        return parse(text).pois();
    }

    private static final JsonStore<Data> STORE =
            JsonStore.of(PoiStore::parse, PoiStore::toJson, Data::new).versioned(SCHEMA);

    /** Reads the file: empty when it is missing; empty and kept as {@code .bad-<epoch>} when damaged. */
    public static Data loadData(File f) {
        return STORE.load(f);
    }

    public static List<Poi> load(File f) {
        return loadData(f).pois();
    }

    public static boolean save(File f, Data d) {
        return STORE.save(f, d);
    }

    public static boolean save(File f, List<Poi> pois) {
        return save(f, new Data(new ArrayList<>(pois), new LinkedHashSet<>()));
    }

    private PoiStore() {}
}
