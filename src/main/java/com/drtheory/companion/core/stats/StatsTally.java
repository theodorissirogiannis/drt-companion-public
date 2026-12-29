package com.drtheory.companion.core.stats;

import com.drtheory.companion.core.domain.RiftTitan;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.domain.stats.LootFacts.Category;
import com.drtheory.companion.core.domain.stats.LootFacts.KillKind;
import com.drtheory.companion.core.domain.world.OutpostAreas;
import com.drtheory.companion.core.domain.world.OutpostAreas.SubRegionRef;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Counts live {@link LootFacts} into one character's {@link StatsModel}, under the row names {@code scripts/stats/seed_base_rates.py}
 * writes into {@code base_rates.json}, so your own rate and the bundled one speak of the same rows. Pure: no Minecraft.
 *
 * <p>Counts are raw hits and trials; each trial also adds its weight to the row ({@link StatsModel.Counts#weight()}): 1 + Find/100 for
 * a table a Find rerolls (the Find the {@link #finds} source gives at that moment), times 2 for an elite's gear and tablets. The
 * expectation of a row is its base rate times that weight sum, so it does not change when your Find does. One tally serves one character
 * (a test shard has its own key, so its play is never pooled with the main shards'). A Realmbinder spawn counts for the
 * T4 spawn row of the kill just before it. A parchment no kill claimed counts for the ore or catch just before it.
 * Altar rituals are tracked by the Altars module.
 */
public final class StatsTally {

    private static final int KILLS_KEPT = 400;
    private static final int PROFESSION_KEPT = 8;
    private static final long ORE_WINDOW_MS = 3000;
    private static final long CATCH_WINDOW_MS = 4000;
    /** A kill counts for a proc line when the line came up to 1 s after it (the seed's window: the line within 0.5 s before to 1 s after). */
    private static final long PROC_BEFORE_KILL_MS = 500;

    private static final long PROC_AFTER_KILL_MS = 1000;
    public static final long GEMS_AFTER_KILL_MS = 3000;
    public static final long GEMS_BEFORE_KILL_MS = 500;
    /** A Realmbinder spawn belongs to the latest kill of yours up to this long before it (and a moment after). */
    private static final long SPAWN_AFTER_KILL_MS = 3000;
    /** A parchment nobody dropped belongs to the ore or catch up to this long before it (the seed's window). */
    private static final long PARCHMENT_WINDOW_MS = 120_000;

    private static final Pattern GEMS = Pattern.compile("(\\d+) Gems|Gems");
    private static final Pattern ORB = Pattern.compile("Orb of (\\w+)");
    private static final Set<String> NAMED_SKIPPED = Set.of(
            "Orb of Augmentation",
            "Orb of Chaos",
            "Orb of Nullification",
            "Orb of Wisdom",
            "other",
            "Healing potion",
            "Artifact",
            "Scrap",
            "Gear");

    private static final class KillRec {
        final LootFacts.MobKill kill;
        final Set<String> got = new HashSet<>();
        boolean slimeIf;
        int slimeRolls;

        KillRec(LootFacts.MobKill kill) {
            this.kill = kill;
        }
    }

    private static final class PendingGemProc {
        final long time;
        int tier;
        long distance;

        PendingGemProc(long time, int tier, long distance) {
            this.time = time;
            this.tier = tier;
            this.distance = distance;
        }
    }

    private static final class ChestRec {
        final String type;
        final int tier;
        final Set<String> cats = new HashSet<>();

        ChestRec(String type, int tier) {
            this.type = type;
            this.tier = tier;
        }
    }

    private final StatsModel model;
    private final Map<String, List<SubRegionRef>> areas;
    private final BaseRates base;
    private final Map<Long, KillRec> kills = new LinkedHashMap<>();
    private final Map<Long, ChestRec> chests = new LinkedHashMap<>();
    private final Deque<PendingGemProc> pendingGemProcs = new ArrayDeque<>();
    private final Deque<LootFacts.GemsReceived> pendingGems = new ArrayDeque<>();
    private final Deque<LootFacts.MobDropReceipt> pendingReceipts = new ArrayDeque<>();
    private final Deque<LootFacts.Proc> pendingProfession = new ArrayDeque<>();
    private final Deque<long[]> ores = new ArrayDeque<>();
    private final Deque<long[]> catches = new ArrayDeque<>();
    private final Set<String> touched = new HashSet<>();
    private final Deque<Long> portalSpawns = new ArrayDeque<>();
    private final Deque<Long> pendingSpawnTiers = new ArrayDeque<>();
    private final Deque<Long> classifiedSpawns = new ArrayDeque<>();
    private final Deque<LootFacts.PortalAppeared> portals = new ArrayDeque<>();
    private long[] lastOre;
    private long[] lastCatch;
    private Supplier<Finds> finds = () -> Finds.NONE;

    /** A tally of {@code model}; the tablets' areas and the named elites' tiers come from {@code base}. */
    public StatsTally(StatsModel model, BaseRates base) {
        this.model = model;
        this.base = base;
        this.areas = base.tabletAreas();
    }

    /** Where the Find in effect comes from; asked at every trial, so a trial keeps the Find of its moment. Default: none. */
    public void finds(Supplier<Finds> source) {
        this.finds = source == null ? () -> Finds.NONE : source;
    }

    public StatsModel model() {
        return model;
    }

    // ------------------------------------------------------------------ the facts

    /** Counts one fact; a fact no table counts is ignored. */
    public void apply(LootFacts f) {
        touched.clear();
        switch (f) {
            case LootFacts.MobKill k -> kill(k);
            case LootFacts.ItemFromKill i -> item(i);
            case LootFacts.MobDropReceipt r -> receipt(r);
            case LootFacts.TabletPickup p -> tabletPickup(p.tier(), tabletName(p.name()), p.amount());
            case LootFacts.TreasureScroll s -> scroll(s);
            case LootFacts.Proc p -> proc(p);
            case LootFacts.GemsReceived g -> gemsReceived(g);
            case LootFacts.RealmbinderSpawn r -> spawn(r);
            case LootFacts.RealmbinderEncounter r -> realmbinderEncounter(r);
            case LootFacts.PortalAppeared p -> portal(p);
            case LootFacts.TitanReward r -> titanReward(r);
            case LootFacts.TrinketResult r -> trinketResult(r);
            case LootFacts.BossMythics b -> boss(b);
            case LootFacts.ItemPicked p -> picked(p);
            case LootFacts.OreMined o -> ore(o);
            case LootFacts.FishCaught c -> fish(c);
            case LootFacts.ChestOpened c -> chestOpened(c);
            case LootFacts.ChestLootItem c -> chestItem(c);
            case LootFacts.TitanKilled t -> titan(t);
            case LootFacts.DungeonResult d -> dungeon(d);
            default -> {}
        }
        for (String table : touched) syncTable(table);
    }

    private static boolean normal(LootFacts.MobKill k) {
        return k.kind() == KillKind.NORMAL && k.tier() >= 1 && k.tier() <= 5;
    }

    public static boolean isGemKill(LootFacts.MobKill kill) {
        return normal(kill);
    }

    private void kill(LootFacts.MobKill k) {
        KillRec recent = new KillRec(k);
        kills.put(k.t(), recent);
        while (kills.size() > KILLS_KEPT) kills.remove(kills.keySet().iterator().next());
        for (Iterator<LootFacts.MobDropReceipt> it = pendingReceipts.iterator(); it.hasNext(); ) {
            var drop = it.next();
            if (k.t() - drop.t() > GEMS_BEFORE_KILL_MS) it.remove();
            else if (k.t() >= drop.t() && matchesReceipt(drop, k)) {
                if (normal(k)) creditReceipt(drop, k);
                it.remove();
            }
        }
        for (Iterator<LootFacts.GemsReceived> it = pendingGems.iterator(); it.hasNext(); ) {
            LootFacts.GemsReceived gem = it.next();
            if (k.t() - gem.t() > GEMS_BEFORE_KILL_MS) it.remove();
            else if (k.t() >= gem.t() && sameDimension(gem, k)) {
                if (normal(k)) creditGems(recent);
                it.remove();
            }
        }
        if (normal(k)) {
            while (!pendingSpawnTiers.isEmpty() && k.t() - pendingSpawnTiers.peekFirst() > PROC_BEFORE_KILL_MS)
                pendingSpawnTiers.removeFirst();
            while (!pendingSpawnTiers.isEmpty() && k.t() >= pendingSpawnTiers.peekFirst()) {
                pendingSpawnTiers.removeFirst();
                hit("T4", false, 1, "tier", k.tier(), "kind", "spawn");
            }
            while (!pendingGemProcs.isEmpty() && k.t() - pendingGemProcs.peekFirst().time > PROC_BEFORE_KILL_MS)
                pendingGemProcs.removeFirst();
            for (PendingGemProc p : pendingGemProcs) {
                long distance = k.t() - p.time;
                if (distance < 0 || distance >= p.distance) continue;
                if (p.tier > 0) addHits("T7", -1, "tier", p.tier, "kind", "gem_find_proc");
                hit("T7", false, 1, "tier", k.tier(), "kind", "gem_find_proc");
                p.tier = k.tier();
                p.distance = distance;
            }
            int t = k.tier();
            trial("T1", "tier", t, "elite", k.elite());
            trial("T2", "tier", t, "source", "mob");
            for (String kind : List.of("fragment", "key_find_fragment", "key_find_vault_key"))
                trial("T6", "tier", t, "kind", kind);
            for (String kind : List.of("gem_pile", "gem_find_proc")) trial("T7", "tier", t, "kind", kind);
            trial("T4", "tier", t, "kind", "spawn");
            trial("T8", "source", "mob", "tier", t);
            for (String tablet : OutpostAreas.tabletsAt(k.x(), k.z(), areas))
                trial("T9", "tablet", tablet, "tier", t, "elite", k.elite());
        }
        if (k.named()) trial("T5", "elite", k.mobName(), "tier", base.namedTier(k.mobName(), k.tier()));
        switch (k.kind()) {
            case SLIME -> {
                slimeRolls(0, false).add(1, 0, 0);
                if (tieredSlime(k)) slimeRolls(k.tier(), false).add(1, 0, 0);
            }
            case REALMBINDER -> trial("T4", "kind", "outcome");
            case RIFT -> {
                if ("Rift Minion".equals(k.mobName()) && k.tier() >= 1 && k.tier() <= 5)
                    trial("T2", "tier", k.tier(), "source", "rift_minion");
            }
            default -> {}
        }
    }

    private void item(LootFacts.ItemFromKill i) {
        KillRec rec = kills.get(i.killT());
        if (rec == null) return;
        LootFacts.MobKill k = rec.kill;
        String kind = itemKind(i.category(), i.itemName());
        boolean first = rec.got.add(kind);
        boolean iff = i.itemFind();
        if (!normal(k) && i.category() == Category.TABLET) tabletPickup(i.tier(), tabletName(i.itemName()), i.amount());
        if (k.kind() == KillKind.SLIME) {
            slimeItem(rec, kind, iff);
            return;
        }
        if (k.kind() == KillKind.REALMBINDER) {
            if (first && (kind.equals("Relic") || kind.equals("Infernal Beacon") || kind.equals("Void Beacon")))
                hit("T4", false, 1, "kind", "outcome", "item", kind);
            return;
        }
        if (k.kind() == KillKind.RIFT) {
            if (first && "Artifact".equals(kind) && "Rift Minion".equals(k.mobName()) && k.tier() >= 1 && k.tier() <= 5)
                hit("T2", iff, 1, "tier", k.tier(), "source", "rift_minion");
            return;
        }
        if (k.named()) {
            String namedKind = i.mythic() && kind.equals("Gear") ? "Mythic" : kind;
            boolean firstNamed = namedKind.equals(kind) ? first : rec.got.add(namedKind);
            if (firstNamed && !NAMED_SKIPPED.contains(namedKind))
                hit(
                        "T5",
                        iff,
                        1,
                        "elite",
                        k.mobName(),
                        "tier",
                        base.namedTier(k.mobName(), k.tier()),
                        "item",
                        namedKind);
        }
        if (!normal(k)) return;
        int t = k.tier();
        switch (kind) {
            case "Gear" -> {
                if (first) hit("T1", iff, 1, "tier", t, "elite", k.elite());
            }
            case "Artifact" -> {
                if (first) hit("T2", iff, 1, "tier", t, "source", "mob");
            }
            case "Dungeon key fragment" -> hit("T6", false, Math.max(1, i.amount()), "tier", t, "kind", "fragment");
            case "Gems" -> {
                if (first) hit("T7", false, 1, "tier", t, "kind", "gem_pile");
            }
            case "Fated Tablet" -> tablet(rec, i);
            default -> {
                if (i.category() == Category.PARCHMENT) hit("T8", false, 1, "source", "mob", "tier", t);
            }
        }
    }

    private void gemsReceived(LootFacts.GemsReceived g) {
        if (g.amount() <= 0) return;
        KillRec best = null;
        for (KillRec rec : kills.values()) {
            if (!sameDimension(g, rec.kill) || rec.kill.t() > g.t() || g.t() - rec.kill.t() > GEMS_AFTER_KILL_MS)
                continue;
            if (best == null || rec.kill.t() > best.kill.t()) best = rec;
        }
        if (best == null) {
            while (pendingGems.size() >= KILLS_KEPT) pendingGems.removeFirst();
            pendingGems.addLast(g);
        } else if (normal(best.kill)) creditGems(best);
    }

    private static boolean sameDimension(LootFacts.GemsReceived receipt, LootFacts.MobKill kill) {
        return receipt.dim().isEmpty() || receipt.dim().equals(kill.dim());
    }

    private void creditGems(KillRec rec) {
        if (rec.got.add("Gems")) hit("T7", false, 1, "tier", rec.kill.tier(), "kind", "gem_pile");
    }

    private void receipt(LootFacts.MobDropReceipt drop) {
        LootFacts.MobKill previous = null;
        for (KillRec stored : kills.values()) {
            var kill = stored.kill;
            long delta = drop.t() - kill.t();
            if (matchesReceipt(drop, kill)
                    && delta >= 0
                    && delta <= GEMS_AFTER_KILL_MS
                    && (previous == null || kill.t() > previous.t())) previous = kill;
        }
        if (previous != null) {
            if (normal(previous)) creditReceipt(drop, previous);
            else if (drop.category() == Category.TABLET && drop.pickup())
                tabletPickup(drop.tier(), tabletName(drop.itemName()), drop.amount());
        } else if (drop.category() == Category.TABLET && drop.pickup()) {
            tabletPickup(drop.tier(), tabletName(drop.itemName()), drop.amount());
        } else {
            while (pendingReceipts.size() >= KILLS_KEPT) pendingReceipts.removeFirst();
            pendingReceipts.addLast(drop);
        }
    }

    private static boolean matchesReceipt(LootFacts.MobDropReceipt drop, LootFacts.MobKill kill) {
        return drop.dim().isEmpty() || drop.dim().equals(kill.dim());
    }

    private void creditReceipt(LootFacts.MobDropReceipt drop, LootFacts.MobKill kill) {
        item(new LootFacts.ItemFromKill(
                drop.t(), kill.t(), drop.category(), drop.tier(), drop.itemName(), false, false, drop.amount()));
    }

    private void tablet(KillRec rec, LootFacts.ItemFromKill item) {
        LootFacts.MobKill k = rec.kill;
        String name = tabletName(item.itemName());
        if (name.isEmpty()) return;
        int tier = item.tier() >= 1 && item.tier() <= 5 ? item.tier() : k.tier();
        if (tier == k.tier() && OutpostAreas.tabletsAt(k.x(), k.z(), areas).contains(name))
            hit("T9", item.itemFind(), Math.max(1, item.amount()), "tablet", name, "tier", tier, "elite", k.elite());
        else tabletPickup(tier, name, item.amount());
    }

    private static String tabletName(String item) {
        String prefix = "Fated Tablet:";
        return item != null && item.startsWith(prefix)
                ? item.substring(prefix.length()).trim()
                : "";
    }

    private void tabletPickup(int tier, String name, int amount) {
        if (tier >= 1 && tier <= 5 && !name.isEmpty())
            hit("T9", false, Math.max(1, amount), "tablet", name, "tier", tier, "area", "unverified");
    }

    private static boolean tieredSlime(LootFacts.MobKill kill) {
        return kill.tier() >= 1 && kill.tier() <= 5;
    }

    private StatsModel.Counts slimeRolls(int tier, boolean itemFind) {
        return tier == 0
                ? counts("T3", "kind", "rolls_per_slime", "itemFind", itemFind)
                : counts("T3", "kind", "rolls_per_slime", "itemFind", itemFind, "tier", tier);
    }

    private void slimeItem(KillRec rec, String kind, boolean iff) {
        if (kind.equals("other") || kind.equals("Healing potion")) return;
        slimeItemAtTier(rec, kind, iff, 0);
        if (tieredSlime(rec.kill)) slimeItemAtTier(rec, kind, iff, rec.kill.tier());
        rec.slimeIf |= iff;
        rec.slimeRolls++;
    }

    private void slimeItemAtTier(KillRec rec, String kind, boolean iff, int tier) {
        if (iff && !rec.slimeIf) {
            // The late Item Find line moves this kill and its earlier rolls to the Item Find row.
            slimeRolls(tier, false).add(-1, -rec.slimeRolls, 0);
            slimeRolls(tier, true).add(1, rec.slimeRolls, 0);
        }
        StatsModel.Counts rolls = slimeRolls(tier, rec.slimeIf || iff);
        rolls.add(0, 1, 0);
        rolls.addWeight(finds.get().itemWeight());
        if (tier == 0) hit("T3", false, 1, "kind", kind);
        else hit("T3", false, 1, "kind", kind, "tier", tier);
    }

    private void proc(LootFacts.Proc p) {
        switch (p.kind()) {
            case KEY_FIND -> {
                LootFacts.MobKill k = nearestKill(p.t());
                if (k != null && normal(k))
                    hit(
                            "T6",
                            false,
                            1,
                            "tier",
                            k.tier(),
                            "kind",
                            p.what() != null
                                            && p.what()
                                                    .toLowerCase(java.util.Locale.ROOT)
                                                    .contains("fragment")
                                    ? "key_find_fragment"
                                    : "key_find_vault_key");
            }
            case GEM_FIND -> {
                if (p.activity() == LootFacts.Activity.MINING) {
                    if (!profession(p)) rememberProfession(p);
                    break;
                }
                LootFacts.MobKill k = nearestKill(p.t());
                long[] o = nearest(ores, p.t(), ORE_WINDOW_MS);
                boolean kill = k != null && normal(k);
                if (kill && (o == null || Math.abs(k.t() - p.t()) <= Math.abs(o[0] - p.t()))) {
                    hit("T7", false, 1, "tier", k.tier(), "kind", "gem_find_proc");
                    if (o == null)
                        pendingGemProcs.addLast(new PendingGemProc(p.t(), k.tier(), Math.abs(k.t() - p.t())));
                } else if (o != null) {
                    hit("T12", false, 1, "tier", (int) o[1], "kind", "gem_find");
                    if (p.what() != null && !p.what().isEmpty()) {
                        StatsModel.Counts samples = counts("T12", "tier", (int) o[1], "kind", "gem_find_amount");
                        samples.add(1, p.amount(), 0);
                    }
                } else {
                    pendingGemProcs.addLast(new PendingGemProc(p.t(), 0, Long.MAX_VALUE));
                }
                while (pendingGemProcs.size() > KILLS_KEPT) pendingGemProcs.removeFirst();
            }
            case TREASURE_FIND, JUNK_FIND -> {
                if (p.activity() == null)
                    findResult(p, p.kind() == com.drtheory.companion.core.domain.ProcKind.JUNK_FIND);
                else if (!profession(p)) rememberProfession(p);
            }
            default -> {}
        }
    }

    private void rememberProfession(LootFacts.Proc p) {
        while (pendingProfession.size() >= KILLS_KEPT) pendingProfession.removeFirst();
        pendingProfession.addLast(p);
    }

    private void matchProfession(long time, LootFacts.Activity source) {
        for (Iterator<LootFacts.Proc> it = pendingProfession.iterator(); it.hasNext(); ) {
            var proc = it.next();
            if (time - proc.t() > CATCH_WINDOW_MS || proc.activity() == source && profession(proc)) it.remove();
        }
    }

    private boolean profession(LootFacts.Proc p) {
        boolean mining = p.activity() == LootFacts.Activity.MINING;
        long[] opportunity = nearest(mining ? ores : catches, p.t(), mining ? ORE_WINDOW_MS : CATCH_WINDOW_MS);
        if (opportunity == null) return false;
        int tier = (int) opportunity[1];
        if (mining && p.kind() == com.drtheory.companion.core.domain.ProcKind.GEM_FIND) {
            hit("T12", false, 1, "tier", tier, "kind", "gem_find");
            if (p.amount() > 0)
                counts("T12", "tier", tier, "kind", "gem_find_amount").add(1, p.amount(), 0);
        } else {
            String table = mining ? "T12" : "T13";
            String kind = p.kind() == com.drtheory.companion.core.domain.ProcKind.JUNK_FIND ? "junk" : "treasure";
            hit(table, false, 1, "tier", tier, "kind", kind);
            hit(table, false, 1, "tier", tier, "kind", kind, "item", findItem(p.what() == null ? "?" : p.what()));
        }
        return true;
    }

    private void findResult(LootFacts.Proc p, boolean junk) {
        String item = findItem(p.what() == null ? "?" : p.what());
        long[] o = nearest(ores, p.t(), ORE_WINDOW_MS);
        long[] c = nearest(catches, p.t(), CATCH_WINDOW_MS);
        long dOre = o == null ? Long.MAX_VALUE : Math.abs(o[0] - p.t());
        long dCatch = c == null ? Long.MAX_VALUE : Math.abs(c[0] - p.t());
        if (dOre < dCatch && !junk) {
            hit("T12", false, 1, "tier", (int) o[1], "kind", "treasure");
            hit("T12", false, 1, "tier", (int) o[1], "kind", "treasure", "item", item);
        } else if (c != null) {
            String kind = junk ? "junk" : "treasure";
            hit("T13", false, 1, "tier", (int) c[1], "kind", kind);
            hit("T13", false, 1, "tier", (int) c[1], "kind", kind, "item", item);
        }
    }

    /** A Realmbinder spawn is the T4 spawn hit of the latest kill of yours just before it, at that kill's tier. */
    private void spawn(LootFacts.RealmbinderSpawn s) {
        if (s.tier() > 0) hit("T4", false, 1, "tier", s.tier(), "kind", "spawn");
        else if (s.tier() == 0) liveSpawnTier(s.t());
        portalSpawns.addLast(s.t());
        matchPortals();
    }

    private void liveSpawnTier(long time) {
        LootFacts.MobKill best = null;
        for (KillRec r : kills.values()) {
            LootFacts.MobKill k = r.kill;
            if (k.t() > time || time - k.t() > SPAWN_AFTER_KILL_MS) continue;
            if (best == null || k.t() > best.t()) best = k;
        }
        if (best != null) {
            if (normal(best)) hit("T4", false, 1, "tier", best.tier(), "kind", "spawn");
        } else {
            while (pendingSpawnTiers.size() >= 32) pendingSpawnTiers.removeFirst();
            pendingSpawnTiers.addLast(time);
        }
    }

    /** A parchment no kill claimed is the T8 hit of the ore mined or the fish caught most recently before it. */
    private void picked(LootFacts.ItemPicked p) {
        if (p.category() != Category.PARCHMENT) return;
        long[] ore =
                lastOre != null && p.t() - lastOre[0] >= 0 && p.t() - lastOre[0] < PARCHMENT_WINDOW_MS ? lastOre : null;
        long[] catchd = lastCatch != null && p.t() - lastCatch[0] >= 0 && p.t() - lastCatch[0] < PARCHMENT_WINDOW_MS
                ? lastCatch
                : null;
        if (ore != null && (catchd == null || ore[0] >= catchd[0]))
            hit("T8", false, 1, "source", "mining", "tier", (int) ore[1]);
        else if (catchd != null) hit("T8", false, 1, "source", "fishing", "tier", (int) catchd[1]);
    }

    private void scroll(LootFacts.TreasureScroll scroll) {
        String source = switch (scroll.source()) {
            case COMBAT -> "mob";
            case MINING -> "mining";
            case FISHING -> "fishing";
        };
        int tier = scroll.tier();
        if (tier == 0) {
            long time = scroll.t();
            tier = switch (scroll.source()) {
                case COMBAT ->
                    kills.values().stream()
                            .map(r -> r.kill)
                            .filter(k -> normal(k) && time >= k.t() && time - k.t() <= 15_000)
                            .max(java.util.Comparator.comparingLong(LootFacts.MobKill::t))
                            .map(LootFacts.MobKill::tier)
                            .orElse(-1);
                case MINING -> scrollToolTier(time, lastOre);
                case FISHING -> scrollToolTier(time, lastCatch);
            };
        }
        hit("T8", false, 1, "source", source, "tier", tier >= 1 && tier <= 5 ? tier : 0);
    }

    private static int scrollToolTier(long time, long[] opportunity) {
        return opportunity != null && time >= opportunity[0] && time - opportunity[0] <= PARCHMENT_WINDOW_MS
                ? (int) opportunity[1]
                : -1;
    }

    private void ore(LootFacts.OreMined o) {
        if (o.tier() < 1 || o.tier() > 5) return;
        lastOre = new long[] {o.t(), o.tier()};
        remember(ores, o.t(), o.tier());
        matchProfession(o.t(), LootFacts.Activity.MINING);
        for (String kind : List.of("gem_find", "treasure")) trial("T12", "tier", o.tier(), "kind", kind);
        trial("T8", "source", "mining", "tier", o.tier());
    }

    private void fish(LootFacts.FishCaught c) {
        if (c.tier() < 1 || c.tier() > 5) return;
        lastCatch = new long[] {c.t(), c.tier()};
        remember(catches, c.t(), c.tier());
        matchProfession(c.t(), LootFacts.Activity.FISHING);
        trial("T13", "tier", c.tier(), "kind", "catch");
        trial("T8", "source", "fishing", "tier", c.tier());
    }

    private void chestOpened(LootFacts.ChestOpened c) {
        if (!Set.of("normal", "elite", "food").contains(c.type())) return;
        int tier = c.tier() >= 1 && c.tier() <= 5 ? c.tier() : 0;
        chests.put(c.t(), new ChestRec(c.type(), tier));
        while (chests.size() > PROFESSION_KEPT * 8)
            chests.remove(chests.keySet().iterator().next());
        trial("T14", "chest", c.type(), "tier", tier, "item", "(chest)");
    }

    private void chestItem(LootFacts.ChestLootItem c) {
        ChestRec rec = chests.get(c.chestT());
        String cat = chestCategory(c.itemName());
        if (rec == null || cat == null || !rec.cats.add(cat)) return;
        hit("T14", false, 1, "chest", rec.type, "tier", rec.tier, "item", cat);
        touched.add("T14");
    }

    private void portal(LootFacts.PortalAppeared p) {
        if (!Set.of("Rift Tear", "Infernal Gateway").contains(p.outcome())) return;
        portals.addLast(p);
        matchPortals();
    }

    /** A portal near the start of an attributed fight can identify the Realmbinder's spawn. */
    private void realmbinderEncounter(LootFacts.RealmbinderEncounter encounter) {
        if (encounter.firstHitT() <= 0 || encounter.firstHitT() > encounter.t()) return;
        for (Long spawn : classifiedSpawns)
            if (encounter.firstHitT() - spawn >= -2000 && encounter.firstHitT() - spawn <= 20000) return;
        LootFacts.PortalAppeared best = null;
        for (LootFacts.PortalAppeared p : portals) {
            long delta = encounter.firstHitT() - p.t();
            if (delta < -2000 || delta > 20000 || p.t() > encounter.t()) continue;
            if (best != null) return; // Ambiguous concurrent world announcements.
            best = p;
        }
        if (best == null) return;
        portals.remove(best);
        trial("T4", "kind", "rift");
        hit("T4", false, 1, "kind", "rift", "outcome", best.outcome());
    }

    private void matchPortals() {
        while (portalSpawns.size() > 32) portalSpawns.removeFirst();
        while (portals.size() > 32) portals.removeFirst();
        for (Long spawn : new ArrayList<>(portalSpawns)) {
            LootFacts.PortalAppeared best = null;
            for (LootFacts.PortalAppeared p : portals)
                if (Math.abs(p.t() - spawn) <= 2500
                        && (best == null || Math.abs(p.t() - spawn) < Math.abs(best.t() - spawn))) best = p;
            if (best == null) continue;
            portalSpawns.remove(spawn);
            classifiedSpawns.addLast(spawn);
            while (classifiedSpawns.size() > 32) classifiedSpawns.removeFirst();
            portals.remove(best);
            trial("T4", "kind", "rift");
            hit("T4", false, 1, "kind", "rift", "outcome", best.outcome());
        }
    }

    private void titan(LootFacts.TitanKilled t) {
        String type = t.type() == null ? "" : t.type();
        Matcher m = Pattern.compile("^T([1-5])\\s+(.+)$").matcher(type);
        int tier = m.matches() ? Integer.parseInt(m.group(1)) : 0;
        String grade = RiftTitan.grade(tier > 0 ? m.group(2).trim() : type.trim());
        trial("T10", "kind", "titan");
        hit("T10", false, 1, "kind", "titan", "grade", grade);
        if (tier == 0) return;
        trial("T10", "kind", "titan", "tier", tier);
        hit("T10", false, 1, "kind", "titan", "tier", tier, "grade", grade);
        trial("T10", "kind", "trinket", "tier", tier, "grade", grade);
    }

    private void titanReward(LootFacts.TitanReward r) {
        if (r.tier() < 1 || r.tier() > 5 || r.rarity() == null || r.rarity().isBlank()) return;
        hit(
                "T10",
                false,
                1,
                "kind",
                "trinket",
                "tier",
                r.tier(),
                "grade",
                RiftTitan.grade(r.grade()),
                "rarity",
                r.rarity());
    }

    private void trinketResult(LootFacts.TrinketResult r) {
        if ((!"headhunter".equals(r.kind()) && !"merchant".equals(r.kind()))
                || !java.util.List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY")
                        .contains(r.rarity())) return;
        trial("T16", "kind", r.kind());
        hit("T16", false, 1, "kind", r.kind(), "rarity", r.rarity());
    }

    private void boss(LootFacts.BossMythics b) {
        if (b.dungeon() == null
                || b.dungeon().isBlank()
                || b.boss() == null
                || b.boss().isBlank()) return;
        trial("T11", "kind", "boss_mythic", "dungeon", b.dungeon(), "boss", b.boss());
        for (String item : new HashSet<>(b.items()))
            if (item != null && !item.isBlank())
                hit("T11", false, 1, "kind", "boss_mythic", "dungeon", b.dungeon(), "boss", b.boss(), "item", item);
    }

    private void dungeon(LootFacts.DungeonResult d) {
        if (d.dungeon() == null || d.dungeon().isEmpty() || !d.eligible()) return;
        trial("T11", "dungeon", d.dungeon(), "kind", "transcendence");
        hit("T11", false, Math.max(0, d.transOrbs()), "dungeon", d.dungeon(), "kind", "transcendence");
    }

    // ------------------------------------------------------------------ the seed's naming rules

    /** What an item that came from a kill is, as the tables tell them apart ({@code item_kind} of the seed). */
    public static String itemKind(Category category, String name) {
        String n = name == null ? "" : name;
        switch (category) {
            case GEAR:
                return "Gear";
            case ARTIFACT:
                return "Artifact";
            case TABLET:
                return "Fated Tablet";
            case KEY_FRAGMENT:
                return "Dungeon key fragment";
            case GEMS:
                return "Gems";
            case SCROLL:
                return "Enchant scroll";
            case ORB:
                Matcher m = ORB.matcher(n);
                return m.find() ? "Orb of " + m.group(1) : "other";
            default:
                break;
        }
        if (n.contains("Gem Pile")) return "Gems";
        if (n.contains("Infernal Beacon")) return "Infernal Beacon";
        if (n.contains("Void Beacon")) return "Void Beacon";
        if (n.contains("Relic")) return "Relic";
        if (n.startsWith("Scroll: Enchant")) return "Enchant scroll";
        if (n.contains("Elixir")) return "Healing potion";
        if (n.contains("Scrap")) return "Scrap";
        if (n.contains("Key Fragment")) return "Dungeon key fragment";
        if (n.startsWith("Fated Tablet")) return "Fated Tablet";
        Matcher m = ORB.matcher(n);
        if (m.find()) return "Orb of " + m.group(1);
        return "other";
    }

    /** The kind of a Treasure or Junk Find reward ({@code find_item} of the seed). */
    static String findItem(String text) {
        if (GEMS.matcher(text).matches()) return "Gems";
        if (text.contains("Elixir")) return text.contains("Splash") ? "potion splash" : "potion singular";
        if (text.contains("Scrap")) return "scrap";
        Matcher m = ORB.matcher(text);
        if (m.lookingAt()) return "Orb of " + m.group(1);
        if (text.startsWith("Scroll: Enchant")) return "enchant scroll";
        if (text.equals("Lore Book") || text.equals("Name Tag")) return text;
        return "gear";
    }

    /** The category of a chest's loot ({@code chest_category} of the seed), null for what the table does not count. */
    static String chestCategory(String name) {
        if (name == null) return null;
        if (name.contains("Elixir")) return name.contains("Splash") ? "potion splash" : "potion singular";
        Matcher m = ORB.matcher(name);
        if (m.find()) return m.group(1).equals("Alteration") ? "Orb of Alteration" : null;
        if (name.startsWith("Scroll: Enchant"))
            return "enchant scroll " + (name.contains("Weapon") ? "weapon" : "armor");
        if (name.contains("Gem Pouch")) return "gem pouch";
        return null;
    }

    // ------------------------------------------------------------------ helpers

    private LootFacts.MobKill nearestKill(long t) {
        LootFacts.MobKill best = null;
        for (KillRec r : kills.values()) {
            long kt = r.kill.t();
            if (t < kt - PROC_BEFORE_KILL_MS || t > kt + PROC_AFTER_KILL_MS) continue;
            if (best == null || Math.abs(kt - t) < Math.abs(best.t() - t)) best = r.kill;
        }
        return best;
    }

    private static void remember(Deque<long[]> list, long t, int tier) {
        list.addLast(new long[] {t, tier});
        while (list.size() > PROFESSION_KEPT) list.removeFirst();
    }

    private static long[] nearest(Deque<long[]> list, long t, long window) {
        long[] best = null;
        for (long[] e : list)
            if (Math.abs(e[0] - t) <= window && (best == null || Math.abs(e[0] - t) < Math.abs(best[0] - t))) best = e;
        return best;
    }

    private StatsModel.Counts counts(String table, Object... fields) {
        String key = StatsKey.of(table, fields);
        touched.add(table);
        return model.counts(key);
    }

    private void trial(String table, Object... fields) {
        StatsModel.Counts c = counts(table, fields);
        c.add(1, 0, 0);
        c.addWeight(weightOf(table, fields));
    }

    /** What one trial of the row is worth: its Find's reroll factor, doubled for an elite's gear and tablets. */
    private double weightOf(String table, Object[] fields) {
        Finds f = finds.get();
        String kind = String.valueOf(field(fields, "kind"));
        boolean elite = "true".equals(String.valueOf(field(fields, "elite")));
        return switch (table) {
            case "T1", "T9" -> f.itemWeight() * (elite ? 2 : 1);
            case "T2", "T5" -> f.itemWeight();
            case "T3" -> "rolls_per_slime".equals(kind) ? 0 : 1; // its weight is the rolls', added with each roll
            case "T6" -> kind.startsWith("key_find") ? f.keyWeight() : 1;
            case "T7" -> "gem_find_proc".equals(kind) ? f.gemWeight() : 1;
            case "T12" -> "gem_find".equals(kind) ? f.gemWeight() : 1;
            default -> 1;
        };
    }

    private static Object field(Object[] fields, String name) {
        for (int i = 0; i + 1 < fields.length; i += 2) if (name.equals(fields[i])) return fields[i + 1];
        return "";
    }

    private void hit(String table, boolean ifLine, long n, Object... fields) {
        if (n <= 0) return;
        counts(table, fields).add(0, ifLine ? 0 : n, ifLine ? n : 0);
    }

    private void addHits(String table, long n, Object... fields) {
        counts(table, fields).add(0, n, 0);
    }

    // ------------------------------------------------------------------ rows that share the trials of another row

    /** Rows split by item, grade or kind share the trials of the row without that field (the seed's {@code finish}). */
    private void syncTable(String table) {
        Map<String, StatsModel.Counts> rows = model.rows();
        List<String> keys = new ArrayList<>();
        for (String k : rows.keySet()) if (k.startsWith(table + "|")) keys.add(k);
        switch (table) {
            case "T3" -> {
                for (String key : keys) {
                    Map<String, String> fields = StatsKey.fields(key);
                    if (!"rolls_per_slime".equals(fields.get("kind")))
                        rows.get(key).shareTrialsOf(StatsView.slimeTrials(model, fields.get("tier")));
                }
            }
            case "T14" -> {
                for (String k : keys) {
                    Map<String, String> f = StatsKey.fields(k);
                    if ("(chest)".equals(f.get("item"))) continue;
                    f.put("item", "(chest)");
                    StatsModel.Counts chest = rows.get(StatsKey.of(table, f));
                    if (chest != null) rows.get(k).shareTrialsOf(chest);
                }
            }
            case "T13" -> {
                for (String k : keys) {
                    Map<String, String> f = StatsKey.fields(k);
                    if (f.containsKey("item") || "catch".equals(f.get("kind"))) continue;
                    f.put("kind", "catch");
                    StatsModel.Counts catches = rows.get(StatsKey.of(table, f));
                    rows.get(k).shareTrialsOf(catches);
                }
                splitByField(table, keys, rows, "item");
            }
            case "T4", "T5", "T10", "T11", "T12", "T16" ->
                splitByField(table, keys, rows, "item", "grade", "rarity", "outcome");
            default -> {}
        }
    }

    private static void splitByField(
            String table, List<String> keys, Map<String, StatsModel.Counts> rows, String... fields) {
        for (String k : keys) {
            Map<String, String> f = StatsKey.fields(k);
            for (String field : fields) {
                if (!f.containsKey(field)) continue;
                if (table.equals("T10") && field.equals("grade") && "trinket".equals(f.get("kind"))) continue;
                f.remove(field);
                if (table.equals("T4") && field.equals("item")) {
                    f.clear();
                    f.put("kind", "outcome");
                }
                StatsModel.Counts parent = rows.get(StatsKey.of(table, f));
                rows.get(k).shareTrialsOf(parent);
            }
        }
    }
}
