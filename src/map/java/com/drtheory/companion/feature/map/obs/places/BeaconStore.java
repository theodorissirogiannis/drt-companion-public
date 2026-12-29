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
import java.util.List;

/**
 * The beacons of a conquest map: {@code map/observations/conquest-<slug>/beacons.json}, {@code {"version":1,"beacons":[{x,y,z,rgb,active,seen}]}}.
 * A beacon is told apart by its block position; {@code rgb} is the colour of its beam (the stained glass above it, white without), {@code active}
 * whether a beam showed when it was last seen, {@code seen} that time in ms. Pure of Minecraft types; written through {@link AtomicFiles}, a file that
 * cannot be parsed is kept as {@code .bad-<epoch>} and loads as empty.
 */
public final class BeaconStore {

    public static final int VERSION = 1;

    public static final Schema SCHEMA = Schema.of(VERSION);

    public record Beacon(int x, int y, int z, int rgb, boolean active, long seen) {}

    /**
     * Records one reading in the list: adds the beacon, or updates its colour / state / last-seen time. Returns whether anything but the time changed
     * (a new beacon, another colour, switched on or off), which is what is worth a save.
     */
    public static boolean apply(List<Beacon> list, int x, int y, int z, int rgb, boolean active, long now) {
        rgb &= 0xFFFFFF;
        for (int i = 0; i < list.size(); i++) {
            Beacon b = list.get(i);
            if (b.x() != x || b.y() != y || b.z() != z) continue;
            list.set(i, new Beacon(x, y, z, rgb, active, now));
            return b.rgb() != rgb || b.active() != active;
        }
        list.add(new Beacon(x, y, z, rgb, active, now));
        return true;
    }

    /** Adds the beacons of {@code under} whose block position {@code into} does not have; returns how many were added. */
    public static int mergeUnder(List<Beacon> into, List<Beacon> under) {
        int n = 0;
        for (Beacon q : under) {
            boolean have = false;
            for (Beacon b : into)
                if (b.x() == q.x() && b.y() == q.y() && b.z() == q.z()) {
                    have = true;
                    break;
                }
            if (!have) {
                into.add(q);
                n++;
            }
        }
        return n;
    }

    public static String toJson(List<Beacon> beacons) {
        JsonObject root = SCHEMA.header();
        JsonArray a = new JsonArray();
        for (Beacon b : beacons) {
            JsonObject o = new JsonObject();
            o.addProperty("x", b.x());
            o.addProperty("y", b.y());
            o.addProperty("z", b.z());
            o.addProperty("rgb", b.rgb());
            o.addProperty("active", b.active());
            o.addProperty("seen", b.seen());
            a.add(o);
        }
        root.add("beacons", a);
        return Gsons.PRETTY.toJson(root) + "\n";
    }

    /** Parses the text; throws {@link RuntimeException} when it is not a beacon file. Rows without a position are skipped. */
    public static List<Beacon> parse(String text) {
        List<Beacon> out = new ArrayList<>();
        for (JsonElement e : JsonParser.parseString(text).getAsJsonObject().getAsJsonArray("beacons")) {
            try {
                JsonObject o = e.getAsJsonObject();
                if (!o.has("x") || !o.has("y") || !o.has("z")) continue;
                out.add(new Beacon(
                        o.get("x").getAsInt(),
                        o.get("y").getAsInt(),
                        o.get("z").getAsInt(),
                        o.has("rgb") ? o.get("rgb").getAsInt() & 0xFFFFFF : 0xFFFFFF,
                        o.has("active") && o.get("active").getAsBoolean(),
                        o.has("seen") ? o.get("seen").getAsLong() : 0L));
            } catch (RuntimeException skip) {
                // one broken row does not lose the others
            }
        }
        return out;
    }

    private static final JsonStore<List<Beacon>> STORE = JsonStore.of(
                    BeaconStore::parse, BeaconStore::toJson, ArrayList::new)
            .versioned(SCHEMA);

    /** The beacons in the file; empty when it is missing or damaged (a damaged one is kept as {@code .bad-<epoch>}). */
    public static List<Beacon> load(File f) {
        return STORE.load(f);
    }

    public static void save(File f, List<Beacon> beacons) {
        STORE.save(f, beacons); // a failed write is retried by the next change
    }

    private BeaconStore() {}
}
