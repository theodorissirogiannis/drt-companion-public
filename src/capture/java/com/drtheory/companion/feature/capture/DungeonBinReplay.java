package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.chat.parse.ItemRules;
import com.drtheory.companion.core.domain.DungeonTiers;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.text.Strip;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** Projects identifiable collection-bin gear onto its original dungeon without rewriting the run logs. */
public final class DungeonBinReplay {
    private static final String TITLE = "Collection Bin";
    private static final String ORIGIN = "Dungeon Reward";

    private record RunKey(String run, long finished) {}

    private record Window(RunKey key, String dungeon, long start) {}

    private record Observation(String identity, String dungeon, long created, String name, int tier, String rarity) {}

    private final Map<RunKey, List<Observation>> rewards;

    private DungeonBinReplay(Map<RunKey, List<Observation>> rewards) {
        this.rewards = rewards;
    }

    /** The title contains resource-pack offsets and formatting before the literal name. */
    public static boolean isCollectionBin(String title) {
        if (title == null) return false;
        String cleaned =
                Strip.strip(title).replaceAll("[\\p{Co}\\u0000-\\u0020]+", " ").strip();
        return cleaned.matches("(?i)Collection Bin(?: \\(.*\\))?");
    }

    static DungeonBinReplay load(List<File> folders, String player, long cutoff, boolean testShard) {
        String needle = "\"player\":" + Json.str(player);
        Map<String, Observation> unique = new HashMap<>();
        for (File folder : folders) {
            Jsonl.each(new File(folder, "items.jsonl").toPath(), line -> {
                if (!line.contains(needle) || !line.contains(TITLE) || !line.contains(ORIGIN)) return;
                JsonObject row = Jsonl.object(line);
                if (row == null
                        || !player.equals(string(row, "player"))
                        || num(row, "t") > cutoff
                        || !RunHistory.shardMatches(row, testShard)) return;
                Observation item = observation(row, player);
                if (item != null) unique.putIfAbsent(item.identity(), item);
            });
        }
        if (unique.isEmpty()) return new DungeonBinReplay(Map.of());

        List<Window> windows = new ArrayList<>();
        for (File folder : folders) {
            List<JsonObject> enters = new ArrayList<>();
            each(folder, "events.jsonl", needle, player, cutoff, testShard, row -> {
                if ("dungeon_enter".equals(string(row, "kind"))) enters.add(row);
            });
            each(folder, "dungeons.jsonl", needle, player, cutoff, testShard, row -> {
                if (!"dungeon".equals(string(row, "event"))) return;
                String name = dungeonKey(string(row, "dungeon"));
                String runId = string(row, "run");
                if (name.isEmpty() || runId == null) return;
                long finish = num(row, "t");
                long start = enters.stream()
                        .filter(e -> runId.equals(string(e, "run")))
                        .filter(e -> dungeonKey(string(e, "dungeon")).equals(name))
                        .mapToLong(e -> num(e, "t"))
                        .filter(t -> t > 0 && t <= finish)
                        .max()
                        .orElse(0);
                if (start > 0) {
                    var window = new Window(key(row), name, start);
                    if (!windows.contains(window)) windows.add(window);
                }
            });
        }

        Map<RunKey, List<Observation>> rewards = new HashMap<>();
        for (Observation item : unique.values()) {
            List<Window> matching = windows.stream()
                    .filter(w -> w.dungeon().equals(item.dungeon()))
                    .filter(w -> item.created() >= w.start()
                            && item.created() <= w.key().finished())
                    .toList();
            if (matching.size() == 1)
                rewards.computeIfAbsent(matching.getFirst().key(), ignored -> new ArrayList<>())
                        .add(item);
        }
        rewards.values().forEach(items -> items.sort(Comparator.comparing(Observation::identity)));
        return new DungeonBinReplay(rewards);
    }

    private static Observation observation(JsonObject row, String player) {
        String event = string(row, "event");
        if (!"transferred_in".equals(event) && !"collection_bin_seen".equals(event)) return null;
        JsonObject context = object(row, "context");
        if (!isCollectionBin(context == null ? string(row, "container") : string(context, "container"))) return null;
        JsonObject item = object(row, "item");
        if (item == null || !ItemRules.isGear(string(item, "drType"))) return null;
        JsonObject origin = object(item, "origin");
        if (origin == null
                || !ORIGIN.equals(string(origin, "category"))
                || !player.equalsIgnoreCase(string(origin, "player"))) return null;
        String identity = string(item, "dupe"), name = string(item, "nameClean");
        String dungeon = dungeonKey(string(origin, "context"));
        String rarity = string(item, "effectiveRarity");
        if (rarity == null) rarity = string(item, "rarity");
        long created = num(origin, "tsMs");
        if (identity == null
                || identity.isBlank()
                || name == null
                || name.isBlank()
                || dungeon.isEmpty()
                || created <= 0
                || created > num(row, "t")) return null;
        return new Observation(identity, dungeon, created, name, (int) num(item, "tier"), rarity);
    }

    /** Chat rewards are aggregated by name. A matching bin item enriches that count before it can add a missing item. */
    JsonObject enrich(JsonObject row) {
        List<Observation> items = rewards.get(key(row));
        if (items == null) return row;
        JsonObject enriched = row.deepCopy();
        JsonArray old = enriched.has("rewards") && enriched.get("rewards").isJsonArray()
                ? enriched.getAsJsonArray("rewards")
                : new JsonArray();
        JsonArray result = new JsonArray();
        List<Observation> remaining = new ArrayList<>(items);
        long gearDelta = 0, otherDelta = 0;
        for (var element : old) {
            if (!element.isJsonObject()) {
                result.add(element);
                continue;
            }
            JsonObject reward = element.getAsJsonObject();
            String name = string(reward, "name");
            String kind = string(reward, "kind");
            long count = num(reward, "count");
            long matched = 0;
            if ("gear".equals(kind) || "other".equals(kind)) {
                for (var iter = remaining.iterator(); iter.hasNext() && matched < count; ) {
                    Observation item = iter.next();
                    String knownRarity = string(reward, "rarity");
                    if (!item.name().equals(name)
                            || knownRarity != null
                                    && item.rarity() != null
                                    && !knownRarity.equalsIgnoreCase(item.rarity())) continue;
                    iter.remove();
                    result.add(asReward(item));
                    matched++;
                }
            }
            if (matched < count || count <= 0) {
                if (matched > 0) reward.addProperty("count", count - matched);
                result.add(reward);
            }
            if ("other".equals(kind)) {
                gearDelta += matched;
                otherDelta -= matched;
            }
        }
        for (Observation item : remaining) result.add(asReward(item));
        enriched.add("rewards", result);
        enriched.addProperty("gear", num(row, "gear") + gearDelta + remaining.size());
        enriched.addProperty("otherDrops", Math.max(0, num(row, "otherDrops") + otherDelta));
        return enriched;
    }

    private static JsonObject asReward(Observation item) {
        JsonObject reward = new JsonObject();
        reward.addProperty("name", item.name());
        reward.addProperty("kind", "gear");
        reward.addProperty("count", 1);
        reward.addProperty("tier", item.tier());
        reward.addProperty("rarity", item.rarity());
        return reward;
    }

    private static void each(
            File folder,
            String file,
            String needle,
            String player,
            long cutoff,
            boolean testShard,
            Consumer<JsonObject> action) {
        RunHistory.rows(new File(folder, file), needle, player, cutoff, row -> {
            if (RunHistory.shardMatches(row, testShard)) action.accept(row);
        });
    }

    private static RunKey key(JsonObject row) {
        return new RunKey(string(row, "run"), num(row, "t"));
    }

    private static JsonObject object(JsonObject row, String key) {
        return row.has(key) && row.get(key).isJsonObject() ? row.getAsJsonObject(key) : null;
    }

    private static String dungeonKey(String name) {
        return name == null
                ? ""
                : DungeonTiers.canonical(name.replace('_', ' '))
                        .toUpperCase(Locale.ROOT)
                        .replaceAll("[^A-Z0-9]", "");
    }

    private static String string(JsonObject row, String key) {
        return RunHistory.string(row, key);
    }

    private static long num(JsonObject row, String key) {
        return RunHistory.num(row, key);
    }
}
