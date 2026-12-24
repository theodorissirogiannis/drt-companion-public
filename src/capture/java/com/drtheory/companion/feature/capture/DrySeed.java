package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.domain.KillCredit;
import com.drtheory.companion.core.dry.DryModel;
import com.drtheory.companion.core.dry.DryTally;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.feature.capture.parse.ItemRules;
import com.drtheory.companion.platform.item.DrHints;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * Reads the player's recorded history once, to start the dry counters with real numbers: the kills ({@code kills.jsonl}), named-elite kills
 * ({@code elite_kill} rows of {@code events.jsonl}), gear drops ({@code drops.jsonl}) and completed dungeons ({@code dungeons.jsonl}) of every
 * run under {@code runs/} and {@code outside-runs/}, for the rows of one character (by the name the rows carry), before a cut-off time.
 *
 * <p>The rows of all files are put in the order of their time stamp (milliseconds) and run through {@link DryTally}, the rules live play
 * uses. Within one millisecond a kill comes first, then a named-elite kill, a drop, a completed dungeon. The precision is the log's: a drop's
 * time is when the item reached the inventory, a kill's when the mob died, so a kill that happened after you picked a drop up (picked up
 * late) can only be counted before it when the stamps say so. A mob drop of a run the log never saw (the mod was off) is missing, as are
 * kills made then.
 */
public final class DrySeed {

    private record Ev(long t, int rank, Consumer<DryTally> apply) {}

    /** The model read from {@code dir} for {@code player}: only rows before {@code cutoff} (epoch ms) count; its {@code seededAt} is the cut-off. */
    public static DryModel seed(File dir, String player, long cutoff) {
        List<Ev> events = new ArrayList<>();
        String needle = "\"player\":" + Json.str(player);
        DryEvents event = new DryEvents();
        for (File run : runFolders(dir)) {
            read(new File(run, "kills.jsonl"), needle, player, cutoff, r -> kill(r, event), events);
            read(new File(run, "events.jsonl"), needle, player, cutoff, DrySeed::eliteKill, events);
            read(new File(run, "drops.jsonl"), needle, player, cutoff, DrySeed::drop, events);
            read(new File(run, "dungeons.jsonl"), needle, player, cutoff, DrySeed::dungeon, events);
        }
        events.sort(Comparator.comparingLong(Ev::t).thenComparingInt(Ev::rank));
        DryTally tally = new DryTally(new DryModel());
        for (Ev e : events) e.apply.accept(tally);
        tally.model().seededAt(cutoff);
        tally.model().rules(DryModel.RULES);
        return tally.model();
    }

    private static List<File> runFolders(File dir) {
        List<File> out = new ArrayList<>();
        for (String top : new String[] {"runs", "outside-runs"}) {
            File[] kids = new File(dir, top).listFiles(File::isDirectory);
            if (kids != null) for (File k : kids) out.add(k);
        }
        return out;
    }

    private interface Reader {
        Ev of(JsonObject row);
    }

    private static void read(File f, String needle, String player, long cutoff, Reader reader, List<Ev> out) {
        Jsonl.each(
                f.toPath(),
                line -> { // a closed log may be compressed: Jsonl opens either form
                    if (!line.contains(needle)) return;
                    try {
                        JsonElement e = JsonParser.parseString(line);
                        if (!e.isJsonObject()) return;
                        JsonObject row = e.getAsJsonObject();
                        if (!player.equals(string(row, "player")) || num(row, "t") >= cutoff) return;
                        Ev ev = reader.of(row);
                        if (ev != null) out.add(ev);
                    } catch (RuntimeException bad) {
                        // a row that does not parse is skipped, like everywhere else the logs are read
                    }
                });
    }

    private static Ev kill(JsonObject r, DryEvents events) {
        if (!"kill".equals(string(r, "event"))) return null;
        boolean attributed = bool(r, "attributed");
        double dist = r.has("distance") && !r.get("distance").isJsonNull()
                ? r.get("distance").getAsDouble()
                : 1e9;
        if (!attributed && !KillCredit.soloInferred((int) num(r, "otherPlayersNearby"), dist * dist)) return null;
        String dim = string(r, "dim");
        int tier = (int) num(r, "tier");
        String name = string(r, "name");
        long at = num(r, "t");
        double x = dbl(r, "x"), z = dbl(r, "z");
        // The event check runs when the kill is applied, in time order: it remembers where the event mobs died.
        return new Ev(at, 0, t -> t.kill(dim, tier, events.event(name, x, z, at)));
    }

    private static Ev eliteKill(JsonObject r) {
        if (!"elite_kill".equals(string(r, "kind")) || !bool(r, "namedElite")) return null;
        String name = string(r, "name");
        return name == null ? null : new Ev(num(r, "t"), 1, t -> t.killElite(name));
    }

    private static Ev drop(JsonObject r) {
        if (!"gear_drop".equals(string(r, "event"))) return null;
        String[] origin = DrHints.originCategoryAndPlayer(string(r, "origin"));
        boolean mine = origin[1] != null && origin[1].equals(string(r, "player"));
        long at = num(r, "t");
        int tier = (int) num(r, "tier");
        String rarity = string(r, "rarity");
        String elite = DryElites.of(string(r, "set"), string(r, "name"));
        Consumer<DryTally> effects = dropEffects(mine, origin[0], tier, rarity, elite, at);
        return effects == null ? null : new Ev(at, 2, effects);
    }

    /**
     * What a gear drop does, or null when it counts for nothing: a mob's drop for you ({@code Monster Drop} or {@code Reward}) counts for its
     * tier and rarity; an item of a named elite also counts for the elite when it came from a mob or as a dungeon reward. Live play
     * ({@link DryLive}) applies the same.
     */
    static Consumer<DryTally> dropEffects(
            boolean mine, String originCategory, int tier, String rarity, String elite, long at) {
        boolean mob = mine && ItemRules.isMobDrop(originCategory);
        boolean named = elite != null && mine && (mob || "Dungeon Reward".equals(originCategory));
        if (!mob && !named) return null;
        return t -> {
            if (mob) t.mobDrop(tier, rarity, at);
            if (named) t.eliteDrop(elite, at);
        };
    }

    private static Ev dungeon(JsonObject r) {
        if (!"dungeon".equals(string(r, "event"))) return null;
        String name = string(r, "dungeon");
        boolean mythic = false;
        if (r.has("rewards") && r.get("rewards").isJsonArray())
            for (JsonElement e : r.getAsJsonArray("rewards")) {
                JsonObject w = e.getAsJsonObject();
                if ("gear".equals(string(w, "kind")) && ItemRules.isMythic(string(w, "rarity")) && num(w, "count") > 0)
                    mythic = true;
            }
        boolean m = mythic;
        long at = num(r, "t");
        return new Ev(at, 3, t -> t.dungeonCompleted(name, m, at));
    }

    private static String string(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : null;
    }

    private static long num(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsLong() : 0;
    }

    private static double dbl(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsDouble() : 0;
    }

    private static boolean bool(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsBoolean();
    }

    private DrySeed() {}
}
