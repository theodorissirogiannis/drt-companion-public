package com.drtheory.companion.feature.map.obs.chests;

import com.drtheory.companion.core.domain.ChestFinder;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.obs.ObsFiles;
import com.drtheory.companion.feature.map.obs.api.ObsSteps;
import com.drtheory.companion.feature.map.obs.chests.api.Chest;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.concurrent.Future;

/** {@code chests.json}: the pretty-printed saved form of a {@link ChestSet}. Pure Gson, no Minecraft types. */
public final class ChestStore {

    /** 2: chests are trial spawner / vault blocks only; records of any other block (or {@code none}, or no block) are dropped on load. */
    public static final int FORMAT = 2;

    /**
     * Version 2, the legacy {@code format} 2 written next to it. Step to 2 (a file of format 1, or with none): rows of any block that is not
     * a trial spawner or a vault go; the count is logged once.
     */
    public static final Schema SCHEMA = Schema.withLegacy(
            2,
            "format",
            FORMAT,
            new Schema.Migration(0, 2, ChestStore::keepChestBlocks),
            new Schema.Migration(1, 2, ChestStore::keepChestBlocks));

    private static JsonObject keepChestBlocks(JsonObject o) {
        if (!o.has("chests") || !o.get("chests").isJsonArray()) return o;
        JsonArray kept = new JsonArray();
        int dropped = 0;
        for (JsonElement e : o.getAsJsonArray("chests")) {
            if (ChestFinder.accepts(ObsFiles.str(e.getAsJsonObject(), "block"))) kept.add(e);
            else dropped++;
        }
        o.add("chests", kept);
        if (dropped > 0)
            Failures.note("chests.json" + ObsFiles.worldOf(o) + ": " + dropped
                    + " rows of blocks that are not chests were dropped (format 1)");
        return o;
    }

    public static String toJson(ChestSet set) {
        return Gsons.PRETTY.toJson(toTree(set));
    }

    static JsonObject toTree(ChestSet set) {
        JsonObject o = SCHEMA.header();
        o.addProperty("world", set.world);
        JsonArray arr = new JsonArray();
        for (Chest c : set.chests()) {
            JsonObject j = new JsonObject();
            j.addProperty("x", c.x);
            j.addProperty("y", c.y);
            j.addProperty("z", c.z);
            j.addProperty("type", c.type);
            j.addProperty("tier", c.tier);
            j.addProperty("firstSeen", c.firstSeen);
            j.addProperty("lastSeen", c.lastSeen);
            j.addProperty("timesOpened", c.timesOpened);
            j.addProperty("lastOpened", c.lastOpened);
            if (c.block != null) j.addProperty("block", c.block);
            if (c.state != null) j.addProperty("state", c.state);
            j.addProperty("ominous", c.ominous);
            if (c.plain) j.addProperty("plain", true);
            if (c.nearMs > 0) j.addProperty("nearMs", c.nearMs);
            arr.add(j);
        }
        o.add("chests", arr);
        return o;
    }

    public static ChestSet fromJson(String json, String world) {
        ChestSet set = new ChestSet(world);
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        for (JsonElement e : o.getAsJsonArray("chests")) {
            JsonObject j = e.getAsJsonObject();
            String block = ObsFiles.str(j, "block");
            if (!ChestFinder.accepts(block)) continue; // a dispenser, a \"none\" or an old guess: not a chest
            if (!MapWorld.contains(world, j.get("x").getAsInt(), j.get("z").getAsInt())) {
                set.rejected++;
                continue;
            } // filed under the wrong world
            String type = ObsFiles.str(j, "type");
            Chest c = new Chest(
                    j.get("x").getAsInt(),
                    j.get("y").getAsInt(),
                    j.get("z").getAsInt(),
                    type == null ? ChestSet.UNKNOWN : type,
                    ObsFiles.num(j, "tier"),
                    ObsFiles.lng(j, "firstSeen"));
            c.wikiTier = c.tier; // the saved value is the last derived one: the fallback where no spawn area is near
            c.lastSeen = ObsFiles.lng(j, "lastSeen");
            c.timesOpened = ObsFiles.num(j, "timesOpened");
            c.lastOpened = ObsFiles.lng(j, "lastOpened");
            c.state = ObsFiles.str(j, "state");
            c.block = block;
            c.ominous = j.has("ominous") && j.get("ominous").getAsBoolean();
            c.plain = j.has("plain") && j.get("plain").getAsBoolean();
            c.nearMs = ObsFiles.lng(j, "nearMs");
            ChestSet.settleByState(c); // migration: an untyped spawner in a live state is a plain one
            set.put(c);
        }
        return set;
    }

    private static JsonStore<ChestSet> store(String world) {
        return ObsFiles.store(
                        text -> fromJson(text, world),
                        set -> {
                            JsonObject tree = toTree(set);
                            return () -> Gsons.PRETTY.toJson(tree);
                        },
                        () -> new ChestSet(world))
                .versioned(SCHEMA)
                .tracking(set -> set.dirty = false, set -> set.dirty = true)
                .afterLoad((set, f) -> {
                    ObsSteps.done(
                            f.getParentFile(), ObsSteps.CHEST_SETTLE_BY_STATE); // settleByState ran on every chest read
                    if (set.rejected > 0) set.dirty = true; // the next save writes the file without them
                    if (set.reclassifyMisc() > 0 || set.rejected > 0)
                        AtomicFiles.keepBackup(
                                f); // the old file stays as chests.json.bak; the next save writes the new types
                });
    }

    /** Loads the file, or an empty set when it is missing; an unreadable file is kept as {@code .bad-<epoch>} and the set starts empty. */
    public static ChestSet load(File f, String world) {
        return store(world).load(f);
    }

    public static void save(File f, ChestSet set) {
        store(set.world).save(f, set);
    }

    /** Builds the tree now and prints / writes it on a background thread. Returns the task to wait on. */
    public static Future<?> saveAsync(File f, ChestSet set) {
        return store(set.world).saveAsync(f, set);
    }

    private ChestStore() {}
}
