package com.drtheory.companion.feature.map.obs.spawns;

import com.drtheory.companion.core.domain.EventMobs;
import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.FolderVersions;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.feature.map.obs.api.ObsSteps;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * The one-off clean-up of the chance spawns earlier jars recorded (3.1.2): the loot slime areas of {@code spawns.json} and the points of
 * {@code elites.json} (the spots where chat announced a named elite). Both are no longer recorded or shown; the named-elite markers of the
 * website are untouched, and so is every other area. Each file that changes is first kept once as {@code <name>.pre-3.1.2.bak} (never
 * replaced; nothing changes when the copy fails), and the world folder records the step {@value #STEP} in its {@code migrations.json}. A file
 * of a 3.0.0 jar reads the result: the same shape with fewer rows. {@link #runEvents} is the second clean-up (batch J), a step of its own, for the
 * areas of what rifts and infernal gateways spawn. Works on the JSON tree, so it needs no Minecraft state.
 */
public final class SpawnCleanup {

    /** The step recorded in a world folder's {@code migrations.json}. */
    public static final String STEP = "spawn-cleanup";
    /** The tag of the backups: {@code spawns.json.pre-3.1.2.bak}. */
    public static final String TAG = "pre-3.1.2";

    /** The step of the second clean-up ({@link #runEvents}): the rift and gateway spawns. */
    public static final String EVENT_STEP = "event-spawn-cleanup";
    /** Its generation: 1 removed the lurkers and demons; 2 also the Rift Minions and Titans, the Imps and Witches, and the pack mobs beside them. */
    public static final int EVENT_STEP_N = 2;
    /** The tag of the backups of generation 1: {@code spawns.json.pre-3.1.2-events.bak}. */
    public static final String EVENT_TAG = "pre-3.1.2-events";
    /** The tag of the backups of generation 2: {@code spawns.json.pre-3.1.2-events2.bak}. */
    public static final String EVENT_TAG2 = "pre-3.1.2-events2";

    /** What a clean-up of one folder removed. */
    public record Result(int lootSlimeAreas, int elitePoints) {
        public boolean changed() {
            return lootSlimeAreas > 0 || elitePoints > 0;
        }
    }

    /** Cleans every world folder under {@code observations} ({@code map/observations/}); a folder that is not a world's is skipped. */
    public static void runAll(File observations) {
        File[] worlds = observations == null ? null : observations.listFiles(File::isDirectory);
        if (worlds == null) return;
        for (File w : worlds) {
            try {
                Result r = run(w);
                if (r.changed()) ObsSteps.done(w, STEP);
                if (FolderVersions.step(w, EVENT_STEP) < EVENT_STEP_N) {
                    runEvents(w);
                    ObsSteps.done(
                            w, EVENT_STEP, EVENT_STEP_N); // its own step: a folder generation 1 cleaned gets this once
                }
            } catch (RuntimeException | IOException e) {
                Failures.skipped(
                        "SpawnCleanup.runAll", e); // the files stay as they were; it is tried again next launch
            }
        }
    }

    /** Cleans one world folder. */
    public static Result run(File world) throws IOException {
        return new Result(lootSlimes(new File(world, "spawns.json")), elitePoints(new File(world, "elites.json")));
    }

    /**
     * The second clean-up: the areas of {@code spawns.json} recorded for what rifts and infernal gateways spawn ({@link EventMobs#EVENT_MOBS}),
     * and the {@link EventMobs#EVENT_PACK} areas whose centre is within {@value EventMobs#PACK_RADIUS} blocks of one of those, in the open worlds
     * (a dungeon keeps its own lurkers). The file is first kept once as {@code spawns.json.pre-3.1.2-events2.bak}. Returns how many areas went.
     */
    public static int runEvents(File world) throws IOException {
        String name = world.getName();
        if (!SpawnSet.eventSpawn(name, "Rift Lurker")) return 0; // an instance keeps its own lurkers
        File f = new File(world, "spawns.json");
        JsonObject o = read(f);
        if (o == null || !o.has("areas") || !o.get("areas").isJsonArray()) return 0;
        java.util.List<double[]> anchors = new java.util.ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("areas"))
            if (e.isJsonObject() && namesAny(name, e.getAsJsonObject(), true)) anchors.add(centre(e.getAsJsonObject()));
        JsonArray keep = new JsonArray();
        int dropped = 0;
        for (JsonElement e : o.getAsJsonArray("areas")) {
            JsonObject a = e.isJsonObject() ? e.getAsJsonObject() : null;
            boolean drop = a != null
                    && (namesAny(name, a, true)
                            || namesAny(name, a, false) && SpawnSet.near(anchors, centre(a)[0], centre(a)[1]));
            if (drop) dropped++;
            else keep.add(e);
        }
        if (dropped > 0) rewrite(f, o, "areas", keep, EVENT_TAG2);
        return dropped;
    }

    private static double[] centre(JsonObject a) {
        return new double[] {num(a, "centerX"), num(a, "centerZ")};
    }

    private static double num(JsonObject a, String key) {
        return a.has(key) && a.get(key).isJsonPrimitive() ? a.get(key).getAsDouble() : Double.NaN;
    }

    /** Whether an area row has a full name in {@code names} that is an event mob ({@code event}) or a pack mob (else). */
    static boolean namesAny(String world, JsonObject a, boolean event) {
        if (a.has("names") && a.get("names").isJsonObject())
            for (String n : a.getAsJsonObject("names").keySet())
                if (event ? SpawnSet.eventSpawn(world, n) : SpawnSet.packMob(world, n)) return true;
        return false;
    }

    private static int lootSlimes(File f) throws IOException {
        JsonObject o = read(f);
        if (o == null || !o.has("areas") || !o.get("areas").isJsonArray()) return 0;
        JsonArray keep = new JsonArray();
        int dropped = 0;
        for (JsonElement e : o.getAsJsonArray("areas")) {
            if (e.isJsonObject() && lootSlimeArea(e.getAsJsonObject())) dropped++;
            else keep.add(e);
        }
        if (dropped > 0) rewrite(f, o, "areas", keep);
        return dropped;
    }

    /** Whether an area row was recorded for loot slimes: its {@code base} or any full name in {@code names}. */
    static boolean lootSlimeArea(JsonObject a) {
        if (a.has("base") && SpawnSet.lootSlime(a.get("base").getAsString())) return true;
        if (a.has("names") && a.get("names").isJsonObject())
            for (String n : a.getAsJsonObject("names").keySet()) if (SpawnSet.lootSlime(n)) return true;
        return false;
    }

    private static int elitePoints(File f) throws IOException {
        JsonObject o = read(f);
        if (o == null || !o.has("elites") || !o.get("elites").isJsonArray()) return 0;
        int points = 0;
        for (JsonElement e : o.getAsJsonArray("elites"))
            if (e.isJsonObject() && e.getAsJsonObject().has("points"))
                points += e.getAsJsonObject().getAsJsonArray("points").size();
        if (!o.getAsJsonArray("elites").isEmpty()) rewrite(f, o, "elites", new JsonArray());
        return points;
    }

    private static JsonObject read(File f) throws IOException {
        if (!f.isFile()) return null;
        try {
            JsonElement e = JsonParser.parseString(Files.readString(f.toPath(), StandardCharsets.UTF_8));
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (RuntimeException unreadable) {
            return null; // the store keeps an unreadable file as .bad-<epoch> when it loads it
        }
    }

    private static void rewrite(File f, JsonObject o, String key, JsonArray rows) throws IOException {
        rewrite(f, o, key, rows, TAG);
    }

    private static void rewrite(File f, JsonObject o, String key, JsonArray rows, String tag) throws IOException {
        if (!AtomicFiles.keepTaggedBackup(f, tag)) throw new IOException("no backup of " + f.getName());
        o.add(key, rows);
        AtomicFiles.write(f, Gsons.PRETTY.toJson(o));
    }

    private SpawnCleanup() {}
}
