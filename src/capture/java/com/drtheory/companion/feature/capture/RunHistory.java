package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.chat.parse.ItemRules;
import com.drtheory.companion.core.domain.KillCredit;
import com.drtheory.companion.core.domain.Shard;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.dry.DryFacts;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.platform.item.DrHints;
import com.drtheory.companion.platform.run.PastActivity;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The recorded history of a character ({@link PastActivity}): the kills ({@code kills.jsonl}), named-elite kills ({@code elite_kill} rows of
 * {@code events.jsonl}), gear drops ({@code drops.jsonl}) and completed dungeons ({@code dungeons.jsonl}) of every run under {@code runs/}
 * and {@code outside-runs/}, for the rows of one character (by the name the rows carry), before a cut-off time.
 */
public final class RunHistory implements PastActivity {

    private final Supplier<File> root;

    /** @param root the folder that holds {@code runs/} and {@code outside-runs/}; null while the data folder is not known */
    public RunHistory(Supplier<File> root) {
        this.root = root;
    }

    @Override
    public List<DryFacts> of(String player, long cutoff) {
        return of(player, cutoff, false);
    }

    @Override
    public List<DryFacts> of(String player, long cutoff, boolean testShard) {
        List<DryFacts> out = new ArrayList<>();
        File dir = root.get();
        if (dir == null) return out;
        String needle = "\"player\":" + Json.str(player);
        List<File> folders = runFolders(dir);
        DungeonBinReplay bins = DungeonBinReplay.load(folders, player, cutoff, testShard);
        for (File run : folders) {
            read(new File(run, "kills.jsonl"), needle, player, cutoff, testShard, RunHistory::kill, out);
            read(new File(run, "events.jsonl"), needle, player, cutoff, testShard, RunHistory::eliteKill, out);
            read(new File(run, "drops.jsonl"), needle, player, cutoff, testShard, RunHistory::drop, out);
            read(
                    new File(run, "dungeons.jsonl"),
                    needle,
                    player,
                    cutoff,
                    testShard,
                    row -> dungeon(bins.enrich(row)),
                    out);
        }
        return out;
    }

    @Override
    public List<LootFacts> loot(String player, long cutoff) {
        return loot(player, cutoff, false);
    }

    @Override
    public List<LootFacts> loot(String player, long cutoff, boolean testShard) {
        List<LootFacts> out = new ArrayList<>();
        File dir = root.get();
        if (dir == null) return out;
        String needle = "\"player\":" + Json.str(player);
        Map<String, GemWindow> windows = new HashMap<>();
        rows(new File(dir, "runs.jsonl"), needle, player, Long.MAX_VALUE, row -> {
            if (!"run_summary".equals(string(row, "event")) || !shardMatches(row, testShard)) return;
            String id = string(row, "runId");
            long start = num(row, "startedAt"), end = num(row, "endedAt");
            if (id != null && start > 0 && end >= start)
                windows.merge(
                        id,
                        new GemWindow(start, end),
                        (a, b) -> new GemWindow(Math.min(a.start(), b.start()), Math.max(a.end(), b.end())));
        });
        List<File> folders = runFolders(dir);
        DungeonBinReplay bins = DungeonBinReplay.load(folders, player, cutoff, testShard);
        for (File run : folders)
            out.addAll(HistoryLoot.of(run, player, cutoff, testShard, windows.get(run.getName()), bins));
        return out;
    }

    record GemWindow(long start, long end) {
        boolean contains(long time) {
            return time >= start && time <= end;
        }
    }

    static boolean shardMatches(JsonObject row, boolean testShard) {
        String name = string(row, "shard");
        Shard.Kind kind = name == null ? Shard.Kind.UNKNOWN : Shard.of(name).kind();
        if (kind == Shard.Kind.LOBBY) return false;
        return testShard == (kind == Shard.Kind.TEST || kind == Shard.Kind.UNKNOWN && bool(row, "testShard"));
    }

    @Override
    public List<LootFacts.AltarRitual> altars(String player, long cutoff) {
        List<LootFacts.AltarRitual> out = new ArrayList<>();
        File dir = root.get();
        if (dir == null) return out;
        String needle = "\"player\":" + Json.str(player);
        Set<String> seen = new HashSet<>();
        for (File run : runFolders(dir)) {
            rows(new File(run, "events.jsonl"), needle, player, cutoff, row -> {
                if (!"altar".equals(string(row, "event"))) return;
                String key = string(row, "session") + "/" + num(row, "seq") + "/" + num(row, "t");
                if (!seen.add(key)) return;
                LootFacts.AltarRitual ritual = HistoryLoot.altarRitual(row);
                if (ritual != null) out.add(ritual);
            });
        }
        return out;
    }

    static List<File> runFolders(File dir) {
        List<File> out = new ArrayList<>();
        for (String top : new String[] {"runs", "outside-runs"}) {
            File[] kids = new File(dir, top).listFiles(File::isDirectory);
            if (kids != null) for (File k : kids) out.add(k);
        }
        return out;
    }

    private static void read(
            File f,
            String needle,
            String player,
            long cutoff,
            boolean testShard,
            Function<JsonObject, DryFacts> reader,
            List<DryFacts> out) {
        rows(f, needle, player, cutoff, row -> {
            if (!shardMatches(row, testShard)) return;
            DryFacts ev = reader.apply(row);
            if (ev != null) out.add(ev);
        });
    }

    /**
     * The rows of {@code player} before {@code cutoff} in one log, each to {@code each}. {@code needle} is the player's {@code "player":"…"}
     * text: a line without it is not parsed. A row that does not parse (or that {@code each} throws on) is skipped.
     */
    static void rows(File f, String needle, String player, long cutoff, Consumer<JsonObject> each) {
        Jsonl.each(
                f.toPath(),
                line -> { // a closed log may be compressed: Jsonl opens either form
                    if (!line.contains(needle)) return;
                    try {
                        JsonElement e = JsonParser.parseString(line);
                        if (!e.isJsonObject()) return;
                        JsonObject row = e.getAsJsonObject();
                        if (!player.equals(string(row, "player")) || num(row, "t") >= cutoff) return;
                        each.accept(row);
                    } catch (RuntimeException bad) {
                        // a row that does not parse is skipped, like everywhere else the logs are read
                    }
                });
    }

    /** Whether a kill row is yours: the server attributed it, or you were alone and close enough. */
    static boolean credited(JsonObject r) {
        boolean attributed = bool(r, "attributed");
        double dist = r.has("distance") && !r.get("distance").isJsonNull()
                ? r.get("distance").getAsDouble()
                : 1e9;
        return attributed || KillCredit.soloInferred((int) num(r, "otherPlayersNearby"), dist * dist);
    }

    private static DryFacts kill(JsonObject r) {
        if (!"kill".equals(string(r, "event"))) return null;
        if (!credited(r)) return null;
        return new DryFacts.Kill(
                num(r, "t"), string(r, "dim"), (int) num(r, "tier"), string(r, "name"), dbl(r, "x"), dbl(r, "z"));
    }

    private static DryFacts eliteKill(JsonObject r) {
        if (!"elite_kill".equals(string(r, "kind")) || !bool(r, "namedElite")) return null;
        String name = string(r, "name");
        return name == null ? null : new DryFacts.EliteKill(num(r, "t"), name);
    }

    private static DryFacts drop(JsonObject r) {
        if (!"gear_drop".equals(string(r, "event"))) return null;
        String[] origin = DrHints.originCategoryAndPlayer(string(r, "origin"));
        boolean mine = origin[1] != null && origin[1].equals(string(r, "player"));
        return new DryFacts.GearDrop(
                num(r, "t"),
                mine,
                origin[0],
                (int) num(r, "tier"),
                string(r, "rarity"),
                string(r, "set"),
                string(r, "name"));
    }

    private static DryFacts dungeon(JsonObject r) {
        if (!"dungeon".equals(string(r, "event"))) return null;
        boolean mythic = mythicRewards(r);
        return new DryFacts.DungeonDone(num(r, "t"), string(r, "dungeon"), mythic);
    }

    /** Whether a mythic (or red mythic) gear piece is among a dungeon row's rewards. */
    static boolean mythicRewards(JsonObject r) {
        if (r.has("rewards") && r.get("rewards").isJsonArray())
            for (JsonElement e : r.getAsJsonArray("rewards")) {
                JsonObject w = e.getAsJsonObject();
                if ("gear".equals(string(w, "kind")) && ItemRules.isMythic(string(w, "rarity")) && num(w, "count") > 0)
                    return true;
            }
        return false;
    }

    static String string(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : null;
    }

    static long num(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsLong() : 0;
    }

    static double dbl(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsDouble() : 0;
    }

    static boolean bool(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsBoolean();
    }
}
