package com.drtheory.companion.feature.capture;

import static com.drtheory.companion.feature.capture.RunHistory.bool;
import static com.drtheory.companion.feature.capture.RunHistory.dbl;
import static com.drtheory.companion.feature.capture.RunHistory.num;
import static com.drtheory.companion.feature.capture.RunHistory.string;

import com.drtheory.companion.core.chat.parse.DropRules;
import com.drtheory.companion.core.chat.parse.ItemRules;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.domain.DungeonTiers;
import com.drtheory.companion.core.domain.Fish;
import com.drtheory.companion.core.domain.Ores;
import com.drtheory.companion.core.domain.ProcKind;
import com.drtheory.companion.core.domain.RiftTitan;
import com.drtheory.companion.core.domain.Shard;
import com.drtheory.companion.core.domain.dungeon.DungeonModifier;
import com.drtheory.companion.core.domain.dungeon.DungeonModifiers;
import com.drtheory.companion.core.domain.dungeon.ModifierLine;
import com.drtheory.companion.core.domain.stats.AreaTier;
import com.drtheory.companion.core.domain.stats.ChestLoot;
import com.drtheory.companion.core.domain.stats.KillKinds;
import com.drtheory.companion.core.domain.stats.KillLink;
import com.drtheory.companion.core.domain.stats.LootCategory;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.domain.stats.LootFacts.Category;
import com.drtheory.companion.core.domain.stats.LootOutcomes;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.stats.StatsTally;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One run folder (or outside-runs day) of the recorded history as {@link LootFacts}, by the rules of {@code scripts/stats/seed_base_rates.py}
 * so a character's own history and the bundled base rates count alike: an item belongs to the kill whose time (within 1.5 s of the item's spawn)
 * and place (within 6 blocks) fit it, the one {@code recentKill} names first, else the closest in time; gear counts only from {@code Monster
 * Drop} origins, once per dupe id; an Item Find proc line within a second before or half a second after the kill flags the kill's items; a
 * pickup next to a chest that holds chest items is the chest's loot. Holds one folder's rows at a time, never a whole wipe.
 */
final class HistoryLoot {

    private static final String ITEM_FIND_CHAT = "Your Item Find resulted in a drop";
    private static final int MAX_ORES = 64;
    /** How far apart a chest's opening row and the time an item's context gives for it may be, ms. */
    private static final long CHEST_MATCH_MS = 5_000;

    private static final Pattern GEM_LINE = Pattern.compile("FOUND ([\\d,]+) GEMS?");

    /** A kill of yours that an item can link to. */
    private record Kill(long t, String uuid, double x, double z, LootFacts.MobKill fact, String session) {}

    /** A chest opening, for the loot that names it. */
    private record Chest(long t, int x, int y, int z, String session) {}

    private final List<LootFacts> out = new ArrayList<>();
    private final List<Kill> kills = new ArrayList<>();
    private final List<Chest> chests = new ArrayList<>();
    private final List<Long> itemFinds = new ArrayList<>();

    private record TreasureSignal(String session, LootFacts.Proc proc, String reward) {}

    private final List<TreasureSignal> treasureSignals = new ArrayList<>();

    private record Gathered(long time, int tier, LootFacts.Activity activity, String session) {}

    private final java.util.Deque<Gathered> gatheredTools = new java.util.ArrayDeque<>();

    private record TitanTitle(long t, String session, String grade) {}

    private final List<TitanTitle> titanTitles = new ArrayList<>();
    private final List<TitanTitle> realmbinderLines = new ArrayList<>();
    private final Set<String> seenDupes = new HashSet<>();
    private final Set<String> seen = new HashSet<>();
    private final String player;
    private final String needle;
    private final long cutoff;
    private final boolean testShard;
    private final RunHistory.GemWindow gemWindow;

    private HistoryLoot(String player, long cutoff, boolean testShard, RunHistory.GemWindow gemWindow) {
        this.player = player;
        this.needle = "\"player\":" + Json.str(player);
        this.cutoff = cutoff;
        this.testShard = testShard;
        this.gemWindow = gemWindow;
    }

    /** The facts of {@code player} in {@code folder} before {@code cutoff}: kills, then events, then items, then dungeons. */
    static List<LootFacts> of(
            File folder,
            String player,
            long cutoff,
            boolean testShard,
            RunHistory.GemWindow gemWindow,
            DungeonBinReplay bins) {
        HistoryLoot h = new HistoryLoot(player, cutoff, testShard, gemWindow);
        h.kills(new File(folder, "kills.jsonl"));
        h.itemFindLines(new File(folder, "chat.jsonl"));
        h.events(new File(folder, "events.jsonl"));
        h.items(new File(folder, "items.jsonl"));
        h.out.addAll(MerchantReplay.read(folder, player, cutoff, testShard));
        h.dungeons(new File(folder, "dungeons.jsonl"), bins);
        return h.out;
    }

    private void each(File f, java.util.function.Consumer<JsonObject> row) {
        RunHistory.rows(f, needle, player, cutoff, r -> {
            if (RunHistory.shardMatches(r, testShard)) row.accept(r);
        });
    }

    // ---------------------------------------------------------------- kills

    private void kills(File f) {
        each(f, r -> {
            if (!"kill".equals(string(r, "event")) || !"died".equals(string(r, "outcome"))) return;
            if (!RunHistory.credited(r) || !seen.add(string(r, "uuid") + "@" + num(r, "t"))) return;
            String name = string(r, "name") == null ? "" : string(r, "name");
            String dim = string(r, "dim") == null ? "" : string(r, "dim");
            long t = num(r, "t");
            double x = dbl(r, "x");
            double z = dbl(r, "z");
            boolean elite = bool(r, "bold") && !name.isEmpty();
            boolean named = CompanionConfig.namedElites().containsKey(name);
            var fact = new LootFacts.MobKill(
                    t, dim, (int) num(r, "tier"), name, x, z, elite, named, KillKinds.of(dim, name));
            out.add(fact);
            kills.add(new Kill(t, string(r, "uuid"), x, z, fact, string(r, "session")));
        });
        kills.sort((a, b) -> Long.compare(a.t(), b.t()));
        seen.clear();
    }

    // ---------------------------------------------------------------- Item Find lines and events

    private void itemFindLines(File f) {
        each(f, r -> {
            String text = string(r, "text");
            if (text != null && text.contains(ITEM_FIND_CHAT)) itemFinds.add(num(r, "t"));
            if (text != null) {
                if (DropRules.ownRealmbinder(text)
                        || text.startsWith("Your Relic") && text.contains("Mystic Realmbinder")) {
                    realmbinderLines.add(new TitanTitle(num(r, "t"), string(r, "session"), ""));
                    realmbinderSpawn(num(r, "t"), r, false);
                }
                Matcher title = Pattern.compile("^(?:✹\\s*)?(Monstrous|Colossal|Menacing|Malevolent) Rift Titan$")
                        .matcher(text.trim());
                if ("SUBTITLE".equals(string(r, "type")) && title.matches())
                    titanTitles.add(new TitanTitle(num(r, "t"), string(r, "session"), title.group(1)));
                Matcher portal = Pattern.compile(
                                "^A level \\d+ \\w+ (Rift Tear|Infernal Gateway) has appeared near .+\\.$")
                        .matcher(text.trim());
                if (portal.matches()) out.add(new LootFacts.PortalAppeared(num(r, "t"), portal.group(1)));
            }
        });
    }

    private void events(File f) {
        List<JsonObject> rows = new ArrayList<>();
        each(f, rows::add);
        for (JsonObject r : rows) // the Item Find lines first: an item row needs all of them
        if ("proc".equals(string(r, "kind")) && "drop".equals(string(r, "result")) && isItemFind(string(r, "source")))
                itemFinds.add(num(r, "t"));
        itemFinds.sort(Long::compare);
        for (JsonObject r : rows) if ("chest_opened".equals(string(r, "event")) && bool(r, "byClick")) chestOpened(r);
        for (JsonObject r : rows) if ("vault_unlocked".equals(string(r, "event"))) chestOpened(r);
        for (JsonObject r : rows) {
            String event = string(r, "event");
            if ("altar".equals(event)) altar(r);
            else if ("chat_event".equals(event)) chatEvent(r);
            else if ("rift_titan".equals(event)) titanRewards(r, rows);
            else if ("trinket_result".equals(event)) {
                String kind = string(r, "kind"), rarity = string(r, "rarity");
                if (("headhunter".equals(kind) || "merchant".equals(kind))
                        && rarity != null
                        && List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY")
                                .contains(rarity)) out.add(new LootFacts.TrinketResult(num(r, "t"), kind, rarity));
            }
        }
    }

    private void titanRewards(JsonObject row, List<JsonObject> rows) {
        long t = num(row, "t");
        JsonObject defeat = null;
        for (JsonObject candidate : rows) {
            if (!"rift_titan_defeated".equals(string(candidate, "kind"))
                    || !java.util.Objects.equals(string(candidate, "session"), string(row, "session"))) continue;
            long dt = t - num(candidate, "t");
            if (dt >= 0 && dt < 10000 && (defeat == null || num(candidate, "t") > num(defeat, "t"))) defeat = candidate;
        }
        if (defeat == null || !row.has("rewards") || !row.get("rewards").isJsonArray()) return;
        int tier = (int) num(defeat, "tier");
        String grade = titanGrade(defeat);
        for (JsonElement element : row.getAsJsonArray("rewards")) {
            if (!element.isJsonObject()) continue;
            JsonObject item = element.getAsJsonObject();
            String rarity = string(item, "effectiveRarity");
            if (rarity == null) rarity = string(item, "rarity");
            List<String> lore = new ArrayList<>();
            if (item.has("loreClean") && item.get("loreClean").isJsonArray())
                for (JsonElement line : item.getAsJsonArray("loreClean"))
                    if (line.isJsonPrimitive()) lore.add(line.getAsString());
            rarity = RiftTitan.rewardRarity(string(item, "drType"), string(item, "nameClean"), rarity, lore);
            if (rarity != null)
                for (int i = 0; i < Math.min(64, Math.max(1, (int) num(item, "count"))); i++)
                    out.add(new LootFacts.TitanReward(t, tier, grade, rarity));
        }
    }

    private String titanGrade(JsonObject row) {
        String grade = string(row, "grade");
        String canonical = RiftTitan.grade(grade);
        if (!"unknown".equals(canonical)) return canonical;
        TitanTitle best = null;
        long t = num(row, "t");
        for (TitanTitle title : titanTitles) {
            long delta = title.t() - t;
            if (delta < -8000 || delta > 1500 || !java.util.Objects.equals(title.session(), string(row, "session")))
                continue;
            if (best == null || Math.abs(delta) < Math.abs(best.t() - t)) best = title;
        }
        return best == null ? "unknown" : best.grade();
    }

    private static boolean isItemFind(String source) {
        return ProcKind.ofSource(source) == ProcKind.ITEM_FIND;
    }

    private void gemsReceived(long time, JsonObject row) {
        if (num(row, "amount") <= 0) return;
        Kill match = receiptKill(time, row);
        if (match != null && StatsTally.isGemKill(match.fact()))
            out.add(new LootFacts.ItemFromKill(
                    Math.max(time, match.t()),
                    match.t(),
                    Category.GEMS,
                    match.fact().tier(),
                    "Gems",
                    false));
    }

    private Kill receiptKill(long time, JsonObject row) {
        return receiptKill(time, row, StatsTally.GEMS_AFTER_KILL_MS, StatsTally.GEMS_BEFORE_KILL_MS);
    }

    private Kill receiptKill(long time, JsonObject row, long before, long after) {
        if (gemWindow != null && !gemWindow.contains(time)) return null;
        String dimension = string(row, "dim"), session = string(row, "session");
        Kill previous = null;
        Kill following = null;
        int index = killIndex(time - before);
        for (int i = index; i < kills.size(); i++) {
            Kill kill = kills.get(i);
            if (kill.t() > time + after) break;
            if (gemWindow != null && !gemWindow.contains(kill.t())) continue;
            if (!java.util.Objects.equals(session, kill.session())) continue;
            if (dimension != null && !dimension.equals(kill.fact().dim())) continue;
            if (kill.t() <= time) previous = kill;
            else {
                following = kill;
                break;
            }
        }
        return previous != null ? previous : following;
    }

    private int killIndex(long time) {
        int lo = 0, hi = kills.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (kills.get(mid).t() < time) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }

    private void chatEvent(JsonObject r) {
        String kind = string(r, "kind");
        if (kind == null || !seen.add(kind + "/" + string(r, "session") + "/" + num(r, "seq") + "/" + num(r, "t")))
            return;
        long t = num(r, "t");
        switch (kind) {
            case "proc" -> {
                String result = string(r, "result");
                out.add(new LootFacts.Proc(t, ProcKind.ofSource(string(r, "source")), 1, result == null ? "" : result));
            }
            case "gems_received" -> gemsReceived(t, r);
            case "gem_find_proc" -> out.add(new LootFacts.Proc(t, ProcKind.GEM_FIND, 1, ""));
            case "mining_proc", "fishing_proc" -> toolProc(t, kind, string(r, "session"), string(r, "text"));
            case "loot_slime_ambush" -> out.add(new LootFacts.SlimeRoll(t, "ambush"));
            case "realmbinder" -> relic(t, r); // a relic_proc row: its own kind replaces the row kind
            case "rift_titan_defeated" -> {
                String grade = titanGrade(r);
                int tier = (int) num(r, "tier");
                out.add(new LootFacts.TitanKilled(t, tier > 0 ? "T" + tier + " " + grade : grade));
            }
            default -> {}
        }
    }

    /** The find lines DR prints for ore, fish, treasure and junk, as the live tool-proc facts say them. */
    private void toolProc(long t, String kind, String session, String text) {
        if (text == null) return;
        String line = text.replaceAll("§.", "").trim();
        var activity = kind.equals("mining_proc") ? LootFacts.Activity.MINING : LootFacts.Activity.FISHING;
        if (line.equals("DOUBLE ORE DROP") || line.equals("DOUBLE FISH CATCH"))
            out.add(new LootFacts.Proc(t, ProcKind.DOUBLE_FIND, 1, ""));
        else if (line.equals("TRIPLE ORE DROP") || line.equals("TRIPLE FISH CATCH"))
            out.add(new LootFacts.Proc(t, ProcKind.TRIPLE_FIND, 1, ""));
        else if (GEM_LINE.matcher(line).matches()) {
            Matcher m = GEM_LINE.matcher(line);
            m.matches();
            out.add(new LootFacts.Proc(
                    t, ProcKind.GEM_FIND, Integer.parseInt(m.group(1).replace(",", "")), line, activity));
        } else if (line.startsWith("YOU FOUND SOME TREASURE! -- ")) {
            String result = line.substring(line.indexOf("-- ") + 3).trim();
            var proc = new LootFacts.Proc(t, ProcKind.TREASURE_FIND, 1, result, activity);
            out.add(proc);
            String reward = LootOutcomes.professionReward(result, List.of());
            treasureSignals.add(new TreasureSignal(session, proc, reward));
            if (reward != null) out.add(new LootFacts.ProfessionTreasure(t, activity, reward));
        } else if (line.startsWith("YOU FOUND SOME JUNK! -- "))
            out.add(new LootFacts.Proc(
                    t,
                    ProcKind.JUNK_FIND,
                    1,
                    line.substring(line.indexOf("-- ") + 3).trim(),
                    activity));
    }

    private void relic(long t, JsonObject r) {
        if (!r.has("relic")) return;
        for (TitanTitle line : realmbinderLines)
            if (Math.abs(line.t() - t) < 400 && java.util.Objects.equals(line.session(), string(r, "session"))) return;
        String text = string(r, "text") == null ? "" : string(r, "text").toLowerCase(Locale.ROOT);
        realmbinderSpawn(t, r, text.contains("portal") || text.contains("rift") || text.contains("gateway"));
    }

    private void realmbinderSpawn(long time, JsonObject row, boolean opens) {
        Kill linked = receiptKill(time, row);
        int tier = linked != null && StatsTally.isGemKill(linked.fact())
                ? linked.fact().tier()
                : -1;
        out.add(new LootFacts.RealmbinderSpawn(time, opens, tier));
    }

    private void chestOpened(JsonObject r) {
        int x = (int) num(r, "x"), y = (int) num(r, "y"), z = (int) num(r, "z");
        long time = num(r, "t");
        String type = string(r, "type");
        if (type == null || !Set.of("normal", "elite", "food").contains(type))
            out.add(new LootFacts.ChestOpened(time, type == null ? "unknown" : type, AreaTier.at(x, z), x, y, z));
        else chestOpening(time, type, x, y, z, string(r, "session"));
    }

    private long chestOpening(long time, String type, int x, int y, int z, String session) {
        long previous = openedAt(x, y, z, time, session);
        if (previous != Long.MIN_VALUE) return previous;
        if (type == null || !Set.of("normal", "elite", "food").contains(type)) return time;
        chests.add(new Chest(time, x, y, z, session));
        out.add(new LootFacts.ChestOpened(time, type, AreaTier.at(x, z), x, y, z));
        return time;
    }

    private void altar(JsonObject r) {
        LootFacts.AltarRitual ritual = altarRitual(r);
        if (ritual == null) return;
        if (!ritual.testShard())
            out.add(new LootFacts.AltarResult(
                    ritual.t(),
                    ritual.rewards().isEmpty()
                            ? ritual.outcome()
                            : ritual.rewards().getFirst().name()));
        out.add(ritual);
    }

    static LootFacts.AltarRitual altarRitual(JsonObject r) {
        long t = num(r, "t");
        String outcome = string(r, "outcome");
        if (outcome == null) outcome = "unknown";
        String shard = string(r, "shard");
        String server = string(r, "server");
        boolean test = shard != null
                ? Shard.of(shard).kind() == Shard.Kind.TEST
                : server != null && server.toLowerCase(Locale.ROOT).contains("test");
        if (shard != null && Shard.of(shard).kind() == Shard.Kind.LOBBY) return null;
        List<LootFacts.AltarItem> offerings = altarItems(r, "offered");
        List<LootFacts.AltarItem> rewards = altarItems(r, "rewards");
        JsonObject legacy = obj(r, "reward");
        if (rewards.isEmpty() && legacy != null) {
            LootFacts.AltarItem item = altarItem(legacy);
            if (item != null) rewards.add(item);
        }
        return new LootFacts.AltarRitual(t, outcome, offerings, rewards, test);
    }

    private static List<LootFacts.AltarItem> altarItems(JsonObject row, String field) {
        List<LootFacts.AltarItem> result = new ArrayList<>();
        JsonElement list = row.get(field);
        if (list != null && list.isJsonArray())
            for (JsonElement value : list.getAsJsonArray())
                if (value.isJsonObject()) {
                    LootFacts.AltarItem item = altarItem(value.getAsJsonObject());
                    if (item != null) result.add(item);
                }
        return result;
    }

    private static LootFacts.AltarItem altarItem(JsonObject item) {
        String name = string(item, "nameClean");
        if (name == null) name = string(item, "name");
        if (name == null || name.isBlank()) return null;
        List<String> lore = new ArrayList<>();
        JsonElement list = item.has("lore") ? item.get("lore") : item.get("loreClean");
        if (list != null && list.isJsonArray())
            for (JsonElement line : list.getAsJsonArray()) if (line.isJsonPrimitive()) lore.add(line.getAsString());
        return new LootFacts.AltarItem(
                com.drtheory.companion.core.text.Strip.strip(name),
                (int) Math.max(1, num(item, "count")),
                (int) num(item, "tier"),
                string(item, "effectiveRarity") != null ? string(item, "effectiveRarity") : string(item, "rarity"),
                string(item, "drType") != null ? string(item, "drType") : string(item, "type"),
                string(item, "stack"),
                string(item, "id"),
                lore);
    }

    // ---------------------------------------------------------------- items

    private void items(File f) {
        seen.clear();
        each(f, r -> {
            String event = string(r, "event");
            String source = string(r, "source");
            boolean treasure = "mining treasure".equals(source) || "fishing treasure".equals(source);
            if (!treasure && !"acquired".equals(event) && !"stack_gain".equals(event)) return;
            if (!seen.add(string(r, "session") + "/" + num(r, "seq") + "/" + num(r, "t"))) return;
            if (!r.has("item") || !r.get("item").isJsonObject()) return;
            JsonObject item = r.getAsJsonObject("item");
            if (treasure) itemTreasure(r, item, source);
            else item(r, event, item);
        });
    }

    private void itemTreasure(JsonObject row, JsonObject item, String source) {
        String name = string(item, "nameClean");
        String reward = LootOutcomes.professionReward(name, itemLore(item));
        var activity = "mining treasure".equals(source) ? LootFacts.Activity.MINING : LootFacts.Activity.FISHING;
        String session = string(row, "session");
        long time = num(row, "t");
        for (Iterator<TreasureSignal> it = treasureSignals.iterator(); it.hasNext(); ) {
            TreasureSignal signal = it.next();
            var prior = signal.proc();
            if (prior.activity() == activity
                    && java.util.Objects.equals(session, signal.session())
                    && time >= prior.t()
                    && time - prior.t() <= 5000
                    && (reward != null && reward.equals(signal.reward())
                            || name != null && sameTreasureName(name, prior.what()))) {
                it.remove();
                if (reward != null && signal.reward() == null)
                    out.add(new LootFacts.ProfessionTreasure(prior.t(), activity, reward));
                return;
            }
        }
        // The recorded source identifies a successful proc even if its announcement was absent.
        if (reward != null) {
            out.add(new LootFacts.Proc(time, ProcKind.TREASURE_FIND, 1, name == null ? reward : name, activity));
            out.add(new LootFacts.ProfessionTreasure(time, activity, reward));
        }
    }

    private static boolean sameTreasureName(String a, String b) {
        String item = a.strip().toLowerCase(Locale.ROOT);
        String announcement = b.strip().toLowerCase(Locale.ROOT);
        return !item.isEmpty()
                && !announcement.isEmpty()
                && (item.contains(announcement) || announcement.contains(item));
    }

    private static List<String> itemLore(JsonObject item) {
        var lore = item.get("loreClean");
        if (lore == null || !lore.isJsonArray()) lore = item.get("lore");
        List<String> lines = new ArrayList<>();
        if (lore != null && lore.isJsonArray())
            for (var line : lore.getAsJsonArray()) if (line.isJsonPrimitive()) lines.add(line.getAsString());
        return lines;
    }

    private void item(JsonObject r, String event, JsonObject it) {
        long t = num(r, "t");
        String drType = string(it, "drType");
        String name = string(it, "nameClean") != null ? string(it, "nameClean") : string(it, "name");
        if (name == null) name = "";
        int tier = (int) num(it, "tier");
        int delta = r.has("delta") && r.get("delta").isJsonPrimitive() ? Math.max(1, (int) num(r, "delta")) : 1;
        String source = string(r, "source");
        boolean gathered = "pickup".equals(source) || "server".equals(source);
        String session = string(r, "session");
        if ("ORE".equals(drType)) {
            if (gathered) {
                int oreTier = Ores.tierOfName(tier, name);
                rememberTool(t, oreTier, LootFacts.Activity.MINING, session);
                for (int i = 0; i < Math.min(delta, MAX_ORES); i++) out.add(new LootFacts.OreMined(t, oreTier, name));
            }
            return;
        }
        if ("FISH".equals(drType)) {
            if (gathered) {
                int caughtTier = fishTier(tier, name);
                rememberTool(t, caughtTier, LootFacts.Activity.FISHING, session);
                out.add(new LootFacts.FishCaught(t, caughtTier, name, delta));
            }
            return;
        }
        if ("Tattered Parchment".equals(name)) {
            String dupe = string(it, "dupe");
            if (gathered
                    && (!r.has("isNewDrop") || bool(r, "isNewDrop"))
                    && (dupe == null || seenDupes.add("parchment:" + dupe))) {
                JsonObject origin = obj(it, "origin");
                LootFacts.Activity parchment = LootOutcomes.scrollSource(
                        name, itemLore(it), origin == null ? string(it, "origin") : string(origin, "category"));
                if (parchment != null) out.add(new LootFacts.TreasureScroll(t, parchment, scrollTier(t, r, parchment)));
            }
            return;
        }
        JsonObject ctx = obj(r, "context");
        JsonObject pickup = ctx == null ? null : obj(ctx, "pickup");
        Category category = LootCategory.of(drType);
        boolean receipt = gathered
                && (category == Category.KEY_FRAGMENT || category == Category.TABLET)
                && (!r.has("isNewDrop") || bool(r, "isNewDrop"));
        if (pickup == null
                || !pickup.has("groundAgeTicks")
                || pickup.get("groundAgeTicks").isJsonNull()) {
            if (receipt) itemReceipt(t, r, category, tier, name, delta);
            return;
        }
        double px = dbl(pickup, "x");
        double pz = dbl(pickup, "z");
        JsonObject chest = ctx == null ? null : obj(ctx, "chestLoot");
        if (chest != null && chestItem(t, chest, pickup, px, pz, drType, category, name, delta, string(r, "session")))
            return;
        if ((category == Category.GEAR || category == Category.ARTIFACT) && !monsterDrop(it, event)) return;
        Kill k = link(ctx, t, (int) num(pickup, "groundAgeTicks"), px, pz);
        if (k == null) {
            if (receipt) itemReceipt(t, r, category, tier, name, delta);
            return;
        }
        boolean mythic = bool(it, "mythic")
                || ItemRules.isMythic(string(it, "effectiveRarity"))
                || ItemRules.isMythic(string(it, "rarity"));
        out.add(new LootFacts.ItemFromKill(t, k.t(), category, tier, name, itemFindNear(k.t()), mythic, delta));
    }

    private void rememberTool(long time, int tier, LootFacts.Activity source, String session) {
        if (tier < 1 || tier > 5) return;
        while (!gatheredTools.isEmpty() && time - gatheredTools.peekFirst().time() > 120_000L)
            gatheredTools.removeFirst();
        gatheredTools.addLast(new Gathered(time, tier, source, session));
    }

    private int scrollTier(long time, JsonObject row, LootFacts.Activity source) {
        if (source == LootFacts.Activity.COMBAT) {
            Kill kill = receiptKill(time, row, 15_000, 0);
            return kill != null && StatsTally.isGemKill(kill.fact())
                    ? kill.fact().tier()
                    : -1;
        }
        String session = string(row, "session");
        for (Iterator<Gathered> it = gatheredTools.descendingIterator(); it.hasNext(); ) {
            Gathered tool = it.next();
            if (tool.activity() == source
                    && java.util.Objects.equals(tool.session(), session)
                    && time >= tool.time()
                    && time - tool.time() <= 120_000) return tool.tier();
        }
        return -1;
    }

    private void itemReceipt(long t, JsonObject row, Category category, int tier, String name, int delta) {
        Kill kill = receiptKill(t, row);
        if (kill != null && StatsTally.isGemKill(kill.fact()))
            out.add(new LootFacts.ItemFromKill(
                    Math.max(t, kill.t()), kill.t(), category, tier, name, itemFindNear(kill.t()), false, delta));
        else if (category == Category.TABLET && "pickup".equals(string(row, "source")))
            out.add(new LootFacts.TabletPickup(t, tier, name, delta));
    }

    /** Gear and artifacts count once each, when they dropped from a monster. */
    private boolean monsterDrop(JsonObject it, String event) {
        String origin = it.has("origin") && it.get("origin").isJsonObject()
                ? string(it.getAsJsonObject("origin"), "raw")
                : string(it, "origin");
        if (origin == null || !origin.startsWith("Monster Drop") || !"acquired".equals(event)) return false;
        String dupe = string(it, "dupe");
        return dupe == null || seenDupes.add(dupe);
    }

    private boolean chestItem(
            long t,
            JsonObject chest,
            JsonObject pickup,
            double px,
            double pz,
            String drType,
            Category category,
            String name,
            int delta,
            String session) {
        if (!chest.has("x") || !chest.has("z")) return false;
        double dx = px - chest.get("x").getAsDouble() - 0.5;
        double dz = pz - chest.get("z").getAsDouble() - 0.5;
        double dy = pickup.has("y") && chest.has("y")
                ? dbl(pickup, "y") - chest.get("y").getAsDouble() - 0.5
                : 0;
        if (!ChestLoot.isChestLoot(drType, Math.sqrt(dx * dx + dy * dy + dz * dz))) return false;
        long guess = t - num(chest, "msSinceOpen");
        long opened = chestOpening(
                guess,
                string(chest, "type"),
                (int) num(chest, "x"),
                (int) num(chest, "y"),
                (int) num(chest, "z"),
                session);
        out.add(new LootFacts.ChestLootItem(t, opened, category, name, delta));
        return true;
    }

    /** Nearby legacy unlock and block-state events can describe the same chest. */
    private long openedAt(int x, int y, int z, long guess, String session) {
        long best = Long.MIN_VALUE;
        long gap = CHEST_MATCH_MS + 1;
        for (Chest c : chests)
            if (java.util.Objects.equals(c.session(), session)
                    && Math.abs(c.x() - x) + Math.abs(c.y() - y) + Math.abs(c.z() - z) <= 2
                    && Math.abs(c.t() - guess) < gap) {
                gap = Math.abs(c.t() - guess);
                best = c.t();
            }
        return best;
    }

    private static int fishTier(int tier, String name) {
        if (tier > 0) return tier;
        for (String f : Fish.NAMES) if (name.contains(f)) return Fish.tier(f);
        return 0;
    }

    /** The kill an item came from: the one the item's {@code recentKill} names when it fits, else the fitting one closest in time. */
    private Kill link(JsonObject ctx, long pickupT, int ageTicks, double x, double z) {
        long spawn = KillLink.spawnTime(pickupT, ageTicks);
        JsonObject recent = obj(ctx, "recentKill");
        JsonObject named = recent == null ? null : obj(recent, "kill");
        String uuid = named == null ? null : string(named, "uuid");
        if (uuid != null) for (Kill k : kills) if (uuid.equals(k.uuid()) && fits(k, pickupT, ageTicks, x, z)) return k;
        Kill best = null;
        int i = firstKillAfter(spawn - KillLink.SPAWN_WINDOW_MS);
        for (; i < kills.size() && kills.get(i).t() <= spawn + KillLink.SPAWN_WINDOW_MS; i++) {
            Kill k = kills.get(i);
            if (fits(k, pickupT, ageTicks, x, z)
                    && (best == null || Math.abs(spawn - k.t()) < Math.abs(spawn - best.t()))) best = k;
        }
        return best;
    }

    private static boolean fits(Kill k, long pickupT, int ageTicks, double x, double z) {
        return KillLink.belongs(k.t(), k.x(), k.z(), pickupT, ageTicks, x, z);
    }

    private int firstKillAfter(long t) {
        int lo = 0;
        int hi = kills.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (kills.get(mid).t() < t) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }

    private boolean itemFindNear(long killT) {
        for (long p : itemFinds) if (KillLink.itemFindLinked(p, killT)) return true;
        return false;
    }

    // ---------------------------------------------------------------- dungeons

    private void dungeons(File f, DungeonBinReplay bins) {
        seen.clear();
        each(f, original -> {
            JsonObject r = bins.enrich(original);
            String name = string(r, "dungeon");
            if (!"dungeon".equals(string(r, "event")) || name == null) return;
            String group = string(r, "group");
            boolean confirmed = group != null && !group.isBlank();
            if (num(r, "killScore") == 0 && !confirmed) return;
            if (!seen.add(String.valueOf(num(r, "t")))) return;
            boolean hasMods = r.has("modifiers") && r.get("modifiers").isJsonArray();
            double recorded = positive(r, "lootMultiplier");
            double base = hasMods && !r.getAsJsonArray("modifiers").isEmpty()
                    ? modifierMultiplier(name, r.getAsJsonArray("modifiers"))
                    : firstPositive(positive(r, "baseLootMultiplier"), recorded, 1.0);
            double multiplier = firstPositive(recorded, positive(r, "completionLootMultiplier"), 1.0);
            int orbs = (int) num(r, "transcendenceOrbs");
            int rewardOrbs = 0;
            if (r.has("rewards") && r.get("rewards").isJsonArray())
                for (JsonElement element : r.getAsJsonArray("rewards")) {
                    if (!element.isJsonObject()) continue;
                    JsonObject reward = element.getAsJsonObject();
                    String rewardName = string(reward, "name");
                    if ("transcendence".equals(string(reward, "kind"))
                            || (rewardName != null
                                    && rewardName.toLowerCase(Locale.ROOT).contains("transcendence")))
                        rewardOrbs += Math.max(0, (int) num(reward, "count"));
                }
            orbs = Math.max(orbs, rewardOrbs);
            int items = orbs + (int) (num(r, "wisdomOrbs") + num(r, "scrap") + num(r, "gear") + num(r, "otherDrops"));
            out.add(new LootFacts.DungeonResult(
                    num(r, "t"),
                    name,
                    base,
                    multiplier,
                    orbs,
                    RunHistory.mythicRewards(r),
                    (int) num(r, "killScore"),
                    items,
                    confirmed));
            String boss = string(r, "boss");
            if (num(r, "killScore") > 0 && boss != null && !boss.isBlank()) {
                List<String> mythics = new ArrayList<>();
                if (r.has("rewards") && r.get("rewards").isJsonArray())
                    for (JsonElement element : r.getAsJsonArray("rewards")) {
                        if (!element.isJsonObject()) continue;
                        JsonObject reward = element.getAsJsonObject();
                        String item = string(reward, "name");
                        if ("gear".equals(string(reward, "kind"))
                                && ItemRules.isMythic(string(reward, "rarity"))
                                && num(reward, "count") > 0
                                && item != null) mythics.add(item);
                    }
                out.add(new LootFacts.BossMythics(num(r, "t"), name, boss, mythics));
            }
        });
    }

    /** The key's multiplier from its modifier lines: 1 plus the loot weight of each line's modifier times its quantity. */
    private static double modifierMultiplier(String dungeon, JsonArray lines) {
        List<DungeonModifier> wiki = DungeonModifiers.forTier(DungeonTiers.of(dungeon));
        double m = 1;
        for (JsonElement e : lines) {
            if (!e.isJsonPrimitive()) continue;
            String line = e.getAsString();
            if (ModifierLine.clean(line).isEmpty() || ModifierLine.isTotal(line)) continue;
            ModifierLine.Match hit = ModifierLine.match(line, wiki);
            if (hit != null) m += hit.mod().loot() * hit.quantity();
        }
        return m;
    }

    // ---------------------------------------------------------------- small helpers

    private static JsonObject obj(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonObject() ? o.getAsJsonObject(k) : null;
    }

    private static double positive(JsonObject o, String k) {
        return dbl(o, k) > 0 ? dbl(o, k) : 0;
    }

    private static double firstPositive(double... v) {
        return Arrays.stream(v).filter(d -> d > 0).findFirst().orElse(1.0);
    }
}
