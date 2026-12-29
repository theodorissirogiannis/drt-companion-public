package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.domain.RiftTitan;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.capture.trinket.MerchantExchange;
import com.drtheory.companion.feature.capture.trinket.TrinketTransactions;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Recovers confirmed pre-tracking merchant batches within the same recording and session. */
final class MerchantReplay {
    private record Row(String source, JsonObject data) {}

    private record Recorded(String session, long time) {}

    private MerchantReplay() {}

    static List<LootFacts> read(File folder, String player, long cutoff) {
        return read(folder, player, cutoff, false);
    }

    static List<LootFacts> read(File folder, String player, long cutoff, boolean testShard) {
        String needle = "\"player\":" + Json.str(player);
        List<Row> rows = new ArrayList<>();
        List<Recorded> canonical = new ArrayList<>();
        for (String file : List.of("items", "chat", "events")) {
            RunHistory.rows(new File(folder, file + ".jsonl"), needle, player, cutoff, r -> {
                if (!RunHistory.shardMatches(r, testShard)) return;
                String session = str(r, "session");
                if (session == null || session.isEmpty()) return;
                if (file.equals("events")) {
                    if ("trinket_result".equals(str(r, "event")) && "merchant".equals(str(r, "kind")))
                        canonical.add(new Recorded(session, num(r, "t")));
                } else if (file.equals("chat")) {
                    if ("SYSTEM".equals(str(r, "type"))
                            && str(r, "text") != null
                            && str(r, "text").startsWith("Exchanged trinkets for ")) rows.add(new Row(file, r));
                } else if ("removed".equals(str(r, "event")) && merchant(str(r, "container"))) {
                    rows.add(new Row(file, r));
                } else if ("transferred_in".equals(str(r, "event")) && "container".equals(str(r, "source"))) {
                    JsonObject context = object(r, "context");
                    if (context != null && merchant(str(context, "container"))) rows.add(new Row(file, r));
                }
            });
        }
        rows.sort(Comparator.comparingLong(r -> num(r.data(), "t")));
        Map<String, MerchantExchange> trackers = new HashMap<>();
        List<LootFacts> result = new ArrayList<>();
        for (Row row : rows) {
            JsonObject r = row.data();
            String session = str(r, "session");
            long time = num(r, "t");
            MerchantExchange tracker = trackers.computeIfAbsent(
                    session,
                    key -> new MerchantExchange((at, rarity) -> {
                        boolean covered = canonical.stream()
                                .anyMatch(c -> c.session().equals(key) && Math.abs(c.time() - at) <= 5000);
                        if (!covered) result.add(new LootFacts.TrinketResult(at, "merchant", rarity));
                    }));
            tracker.tick(time);
            if (row.source().equals("chat")) {
                if ("SYSTEM".equals(str(r, "type"))) tracker.chat(time, str(r, "text"));
            } else if ("removed".equals(str(r, "event")) && merchant(str(r, "container"))) {
                String id = str(r, "dupe"), type = TrinketTransactions.type(Strip.strip(str(r, "name")));
                if (id != null && type != null)
                    tracker.removed(time, new TrinketTransactions.Item("dupe:" + id, type, null));
            } else if ("transferred_in".equals(str(r, "event")) && "container".equals(str(r, "source"))) {
                JsonObject context = object(r, "context"), item = object(r, "item");
                if (context == null
                        || item == null
                        || !merchant(str(context, "container"))
                        || !"TRINKET".equals(str(item, "drType"))) continue;
                String id = str(item, "dupe"), name = str(item, "nameClean"), type = TrinketTransactions.type(name);
                List<String> lore = new ArrayList<>();
                if (item.has("loreClean") && item.get("loreClean").isJsonArray())
                    for (JsonElement line : item.getAsJsonArray("loreClean"))
                        if (line.isJsonPrimitive()) lore.add(line.getAsString());
                String rarity = RiftTitan.rewardRarity("TRINKET", name, str(item, "effectiveRarity"), lore);
                if (id != null && type != null)
                    tracker.gain(time, new TrinketTransactions.Item("dupe:" + id, type, rarity));
            }
        }
        for (MerchantExchange tracker : trackers.values()) tracker.tick(Long.MAX_VALUE);
        return result;
    }

    private static boolean merchant(String title) {
        return title != null && Strip.strip(title).trim().endsWith("Merchant - Exchange Trinkets");
    }

    private static String str(JsonObject r, String key) {
        return RunHistory.string(r, key);
    }

    private static long num(JsonObject r, String key) {
        return RunHistory.num(r, key);
    }

    private static JsonObject object(JsonObject r, String key) {
        return r.has(key) && r.get(key).isJsonObject() ? r.getAsJsonObject(key) : null;
    }
}
