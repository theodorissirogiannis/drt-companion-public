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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The model of {@code elites.json}, exact named-elite spawn points of one map world. 3.1.2 no longer records or shows them
 * ({@link SpawnCleanup} empties the files of earlier jars); the model stays as the file's reader and writer. DR announces a named elite's spawn in chat
 * with its coordinates ({@code Mitsuki, The Dominator has spawned from Player1 at [-1, 2, 3].}), the only exact spawn
 * information the server gives. Each elite keeps its distinct points (announcements within {@value #SAME} blocks of a
 * known point count as that point) with a count and the last time. Pure (no Minecraft types).
 */
public final class EliteSpawns {

    private static final Pattern LINE =
            Pattern.compile("^(.+) has spawned from (.+) at \\[(-?\\d+), (-?\\d+), (-?\\d+)\\]\\.$");
    /** Announcements this close (blocks, each axis) to a known point are the same point. */
    public static final int SAME = 3;

    /** A parsed announcement. */
    public record Spawn(String name, String by, int x, int y, int z) {}

    /** One spawn point of an elite. */
    public static final class Point {
        public final int x, y, z;
        public int count;
        public long last;

        Point(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /** One elite and its points, most announced first. */
    public static final class Elite {
        public final String name;
        public final List<Point> points = new ArrayList<>();

        Elite(String name) {
            this.name = name;
        }

        public int count() {
            int n = 0;
            for (Point p : points) n += p.count;
            return n;
        }

        public long last() {
            long t = 0;
            for (Point p : points) t = Math.max(t, p.last);
            return t;
        }
    }

    public final String world;
    final Map<String, Elite> elites = new LinkedHashMap<>();
    /** Changed since the last save. */
    boolean dirty;
    /** Bumped on every change (unlike {@code dirty}, a save never resets it): the map's spatial index rebuilds when it moves. */
    private long version;

    public long version() {
        return version;
    }

    private void touch() {
        dirty = true;
        version++;
    }

    public EliteSpawns(String world) {
        this.world = world;
    }

    /** The announcement in a clean chat line, or null. A leading symbol of the name ("☣ ") is dropped. */
    public static Spawn parse(String clean) {
        if (clean == null) return null;
        Matcher m = LINE.matcher(clean.trim());
        if (!m.matches()) return null;
        String name = m.group(1).replaceFirst("^[^\\p{L}\\p{N}]+\\s*", "").trim();
        if (name.isEmpty()) return null;
        return new Spawn(
                name,
                m.group(2),
                Integer.parseInt(m.group(3)),
                Integer.parseInt(m.group(4)),
                Integer.parseInt(m.group(5)));
    }

    public void add(Spawn s, long now) {
        Elite e = elites.computeIfAbsent(s.name(), Elite::new);
        Point hit = null;
        for (Point p : e.points) {
            if (Math.abs(p.x - s.x()) <= SAME && Math.abs(p.y - s.y()) <= SAME && Math.abs(p.z - s.z()) <= SAME) {
                hit = p;
                break;
            }
        }
        if (hit == null) {
            hit = new Point(s.x(), s.y(), s.z());
            e.points.add(hit);
        }
        hit.count++;
        hit.last = Math.max(hit.last, now);
        e.points.sort((a, b) -> Integer.compare(b.count, a.count));
        touch();
    }

    /** Version 2: every elite's {@code name} gets {@code id} next to it (D3.6). Files from before the version have none and read as version 0. */
    public static final Schema SCHEMA = Schema.of(2, new Schema.Migration(1, 2, EliteSpawns::addIds));

    private static JsonObject addIds(JsonObject o) {
        if (o.has("elites") && o.get("elites").isJsonArray())
            for (JsonElement e : o.getAsJsonArray("elites"))
                if (e.isJsonObject()) NameIds.put(e.getAsJsonObject(), "name", "id");
        return o;
    }

    public static String toJson(EliteSpawns set) {
        JsonObject o = SCHEMA.header();
        o.addProperty("world", set.world);
        JsonArray arr = new JsonArray();
        for (Elite e : set.elites.values()) {
            JsonObject j = new JsonObject();
            j.addProperty("name", e.name);
            NameIds.put(j, "name", "id");
            j.addProperty("count", e.count());
            j.addProperty("last", e.last());
            JsonArray pts = new JsonArray();
            for (Point p : e.points) {
                JsonObject q = new JsonObject();
                q.addProperty("x", p.x);
                q.addProperty("y", p.y);
                q.addProperty("z", p.z);
                q.addProperty("count", p.count);
                q.addProperty("last", p.last);
                pts.add(q);
            }
            j.add("points", pts);
            arr.add(j);
        }
        o.add("elites", arr);
        return Gsons.PRETTY.toJson(o);
    }

    public static EliteSpawns fromJson(String json, String world) {
        EliteSpawns set = new EliteSpawns(world);
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        for (JsonElement e : o.getAsJsonArray("elites")) {
            JsonObject j = e.getAsJsonObject();
            Elite el = new Elite(j.get("name").getAsString());
            for (JsonElement p : j.getAsJsonArray("points")) {
                JsonObject q = p.getAsJsonObject();
                Point pt = new Point(ObsFiles.num(q, "x"), ObsFiles.num(q, "y"), ObsFiles.num(q, "z"));
                pt.count = ObsFiles.num(q, "count");
                pt.last = ObsFiles.lng(q, "last");
                el.points.add(pt);
            }
            set.elites.put(el.name, el);
        }
        return set;
    }

    private static JsonStore<EliteSpawns> store(String world) {
        return JsonStore.of(text -> fromJson(text, world), EliteSpawns::toJson, () -> new EliteSpawns(world))
                .versioned(SCHEMA)
                .tracking(set -> set.dirty = false, set -> set.dirty = true);
    }

    /** Loads the file, or an empty set when it is missing; an unreadable file is kept as {@code .bad-<epoch>}. */
    public static EliteSpawns load(File f, String world) {
        return store(world).load(f);
    }

    public static void save(File f, EliteSpawns set) {
        store(set.world).save(f, set);
    }

    public Map<String, Elite> elites() {
        return elites;
    }
}
