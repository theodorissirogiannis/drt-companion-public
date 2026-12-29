package com.drtheory.companion.feature.map.vaultkeys;

import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.io.RowUpcasters;
import com.drtheory.companion.feature.map.obs.ObsFiles;
import com.google.gson.JsonObject;
import java.util.List;

/**
 * The raw rows of {@code vault_keys.jsonl} ({@link VaultKeyObserver}): a {@code vk_kill} for each kill credited to the player and a
 * {@code vk_key} for each "The key unlocks a nearby vault" line. They are kept raw so {@link VaultKeyStats} can be recomputed whenever the
 * rules change. Pure (Gson only).
 */
public final class VaultKeyRows {

    /** Where a mob's spawn position came from, best first: the nearest bundled spawner of its kind to its first-seen point, its spawn area, the first-seen point, the death position. */
    public static final String SPAWNER = "spawner", AREA = "area", FIRST_SEEN = "firstSeen", DEATH = "death";

    /**
     * A credited kill. {@code sx, sy, sz} is the mob's spawn position ({@code src} says how it was found; {@code death} means nothing better was
     * known, so the position is where it died); {@code dx, dy, dz} the death position; {@code nvx..nvd} the nearest vault to the spawn position
     * and its 3D distance (nvd -1: no vault known).
     */
    public record Kill(
            long t,
            String uuid,
            String name,
            int tier,
            boolean elite,
            double sx,
            double sy,
            double sz,
            String src,
            double dx,
            double dy,
            double dz,
            int others,
            int nvx,
            int nvy,
            int nvz,
            double nvd) {

        /** A mob dies once: the UUID is the identity (the live rows and the replay of the same kill differ by a few ms in {@code t}). */
        public String key() {
            return uuid;
        }
    }

    /**
     * A key. {@code uuid} is the attributed dropper (null: no kill within the window, {@code delay} -1); {@code keyFind}: the key came from the
     * Key Find stat, not from a mob's drop chance.
     */
    public record Key(
            long t,
            int vx,
            int vy,
            int vz,
            String uuid,
            String name,
            double sx,
            double sy,
            double sz,
            String src,
            long delay,
            boolean keyFind) {

        public String key() {
            return t + "/" + vx + "," + vy + "," + vz;
        }
    }

    /** The version of a row (key {@code v}, written first; a row without it is version 0). Version 0 and 1 have the same rows. */
    public static final RowUpcasters ROWS = new RowUpcasters("v", 1, 0, 0, List.of(o -> o));

    private static JsonObject row(String event) {
        JsonObject o = new JsonObject();
        o.addProperty("v", ROWS.current());
        o.addProperty("event", event);
        return o;
    }

    private static double r1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    public static String toJson(Kill k) {
        JsonObject o = row("vk_kill");
        o.addProperty("t", k.t);
        o.addProperty("uuid", k.uuid);
        o.addProperty("name", k.name);
        o.addProperty("tier", k.tier);
        o.addProperty("elite", k.elite);
        o.addProperty("sx", r1(k.sx));
        o.addProperty("sy", r1(k.sy));
        o.addProperty("sz", r1(k.sz));
        o.addProperty("src", k.src);
        o.addProperty("dx", r1(k.dx));
        o.addProperty("dy", r1(k.dy));
        o.addProperty("dz", r1(k.dz));
        o.addProperty("others", k.others);
        if (k.nvd >= 0) {
            o.addProperty("vx", k.nvx);
            o.addProperty("vy", k.nvy);
            o.addProperty("vz", k.nvz);
            o.addProperty("vd", r1(k.nvd));
        }
        return o.toString();
    }

    public static String toJson(Key k) {
        JsonObject o = row("vk_key");
        o.addProperty("t", k.t);
        o.addProperty("vx", k.vx);
        o.addProperty("vy", k.vy);
        o.addProperty("vz", k.vz);
        if (k.uuid != null) {
            o.addProperty("uuid", k.uuid);
            o.addProperty("name", k.name);
            o.addProperty("sx", r1(k.sx));
            o.addProperty("sy", r1(k.sy));
            o.addProperty("sz", r1(k.sz));
            o.addProperty("src", k.src);
        }
        o.addProperty("delay", k.delay);
        o.addProperty("keyFind", k.keyFind);
        return o.toString();
    }

    /** The row's object when it is a vk_ row, else null. */
    private static JsonObject obj(String line, String event) {
        if (!line.contains("\"" + event + "\"")) return null;
        JsonObject o = Jsonl.object(line);
        return o != null && event.equals(ObsFiles.str(o, "event")) ? ROWS.current(o) : null;
    }

    /** The kill a line holds, or null (another event, or damaged). */
    public static Kill parseKill(String line) {
        JsonObject o = obj(line, "vk_kill");
        if (o == null || ObsFiles.str(o, "uuid") == null) return null;
        boolean v = o.has("vd");
        return new Kill(
                ObsFiles.lng(o, "t"),
                ObsFiles.str(o, "uuid"),
                nz(ObsFiles.str(o, "name")),
                ObsFiles.num(o, "tier"),
                o.has("elite") && o.get("elite").getAsBoolean(),
                ObsFiles.dbl(o, "sx"),
                ObsFiles.dbl(o, "sy"),
                ObsFiles.dbl(o, "sz"),
                nz(ObsFiles.str(o, "src")),
                ObsFiles.dbl(o, "dx"),
                ObsFiles.dbl(o, "dy"),
                ObsFiles.dbl(o, "dz"),
                ObsFiles.num(o, "others"),
                ObsFiles.num(o, "vx"),
                ObsFiles.num(o, "vy"),
                ObsFiles.num(o, "vz"),
                v ? ObsFiles.dbl(o, "vd") : -1);
    }

    /** The key a line holds, or null. */
    public static Key parseKey(String line) {
        JsonObject o = obj(line, "vk_key");
        if (o == null || !o.has("vx")) return null;
        return new Key(
                ObsFiles.lng(o, "t"),
                ObsFiles.num(o, "vx"),
                ObsFiles.num(o, "vy"),
                ObsFiles.num(o, "vz"),
                ObsFiles.str(o, "uuid"),
                ObsFiles.str(o, "name"),
                ObsFiles.dbl(o, "sx"),
                ObsFiles.dbl(o, "sy"),
                ObsFiles.dbl(o, "sz"),
                ObsFiles.str(o, "src"),
                o.has("delay") ? ObsFiles.lng(o, "delay") : -1,
                o.has("keyFind") && o.get("keyFind").getAsBoolean());
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private VaultKeyRows() {}
}
