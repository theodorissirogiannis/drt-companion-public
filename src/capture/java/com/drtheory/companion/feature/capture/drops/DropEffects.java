package com.drtheory.companion.feature.capture.drops;

import com.drtheory.companion.api.v0.fact.NamedFact;
import com.drtheory.companion.api.v0.fact.ProcFired;
import com.drtheory.companion.core.chat.ItemFindLink;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.domain.ProcKind;
import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.RunCounters.AnnouncedGearBySlot;
import com.drtheory.companion.core.domain.RunCounters.AnnouncedGearByTier;
import com.drtheory.companion.core.domain.RunCounters.AnnouncedGearByTierRarity;
import com.drtheory.companion.core.domain.RunCounters.AnnouncedOther;
import com.drtheory.companion.core.domain.RunCounters.CollectionBin;
import com.drtheory.companion.core.domain.RunCounters.DropAnnouncements;
import com.drtheory.companion.core.domain.RunCounters.DropAnnouncementsByMob;
import com.drtheory.companion.core.domain.RunCounters.EliteKills;
import com.drtheory.companion.core.domain.RunCounters.EliteSpawnsCounts;
import com.drtheory.companion.core.domain.RunCounters.HotZoneElitesCounts;
import com.drtheory.companion.core.domain.RunCounters.LootSlimeKills;
import com.drtheory.companion.core.domain.RunCounters.Misc;
import com.drtheory.companion.core.domain.RunCounters.MythicProcs;
import com.drtheory.companion.core.domain.RunCounters.NamedEliteKills;
import com.drtheory.companion.core.domain.RunCounters.NamedEliteKillsByTier;
import com.drtheory.companion.core.domain.RunCounters.PortalShards;
import com.drtheory.companion.core.domain.RunCounters.PortalShardsBySource;
import com.drtheory.companion.core.domain.RunCounters.PortalShardsByTier;
import com.drtheory.companion.core.domain.RunCounters.Procs;
import com.drtheory.companion.core.domain.RunCounters.ProcsBySource;
import com.drtheory.companion.core.domain.RunCounters.RelicProcs;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.event.DropEvent;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.dry.DryFacts;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.feature.capture.ChatEvents;
import com.drtheory.companion.feature.capture.ChatRow;
import com.drtheory.companion.feature.capture.RunTracker;
import com.drtheory.companion.feature.capture.StatsFacts;
import com.drtheory.companion.feature.capture.conquest.api.ConquestEvents;
import com.drtheory.companion.feature.capture.dungeon.api.DungeonFeature;
import com.drtheory.companion.platform.input.ChatLine;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.item.HoverDrop;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.DrColors;
import com.drtheory.companion.ui.Theme;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Applies the kill, drop, proc and elite events: run counters, the DRT chat line and events.jsonl rows. */
public final class DropEffects {

    /** Same elite reported by both the shard line and the "has been killed" line within this window = one kill. */
    private static final long ELITE_DEDUPE_MS = 15000L;

    private static final Map<String, Long> LAST_ELITE_KILL = new HashMap<>();

    private DropEffects() {}

    static void apply(DropEvent event, ChatLine line) {
        switch (event) {
            case DropEvent.PortalShards e -> shards(e);
            case DropEvent.KilledAnnounce e ->
                // Broadcast to everyone nearby, NOT proof that you killed it (only the spawner gets shards): it is
                // logged but never counted as a kill.
                ChatRow.of("killed_announce")
                        .put("name", e.name())
                        .put("bold", e.bold())
                        .write();
            case DropEvent.DropAnnounced e -> announced(e, line.hoverItem());
            case DropEvent.CollectionBin e -> {
                RunTracker.count(CollectionBin.CAT, e.item(), 1);
                DungeonFeature.onCollectionBin(e.item());
                ChatRow.of("collection_bin").put("item", e.item()).write();
            }
            case DropEvent.Proc e -> proc(e.source(), e.result(), e.booster());
            case DropEvent.RelicProc e -> {
                relicFact(e);
                RunTracker.count(RelicProcs.CAT, e.kind(), 1);
                ChatRow.of("relic_proc")
                        .put("kind", e.kind())
                        .put("text", e.text())
                        .put("relic", String.valueOf(PlayerState.equipped("relic")))
                        .write();
            }
            case DropEvent.EliteCalled e ->
                ChatRow.of("elite_called").put("name", e.name()).write();
            case DropEvent.EliteSpawn e -> eliteSpawn(e);
            case DropEvent.LootSlimeAmbush e -> {
                StatsFacts.publish(new LootFacts.SlimeRoll(System.currentTimeMillis(), "ambush"));
                RunTracker.count(Misc.CAT, Misc.LOOT_SLIME_AMBUSHES, 1);
                ChatRow.of("loot_slime_ambush").write();
            }
            case DropEvent.Summoned e -> {
                RunTracker.count(Misc.CAT, "summoned: " + e.what(), 1);
                ChatRow.of("summoned").put("what", e.what()).write();
            }
        }
    }

    private static void shards(DropEvent.PortalShards e) {
        Integer eliteTier = CompanionConfig.namedElites().get(e.from());
        RunTracker.count(PortalShards.CAT, PortalShards.TOTAL, e.amount());
        RunTracker.count(PortalShardsBySource.CAT, e.from(), e.amount());
        long hotShards = HotKillShards.SHARED.onShards(
                e.from(), e.amount(), System.currentTimeMillis()); // shards of a hot-zone elite kill
        if (hotShards > 0) RunTracker.count(HotZoneElitesCounts.CAT, HotZoneElitesCounts.SHARDS, hotShards);
        ConquestEvents.riftBossKilled(e.from()); // "Rift Lurker" etc.: the rift tear you joined is done
        if (eliteTier != null) RunTracker.count(PortalShardsByTier.CAT, "T" + eliteTier, e.amount());
        ChatRow.of("portal_shards")
                .put("amount", e.amount())
                .put("from", e.from())
                .put("bold", e.bold())
                .put("namedElite", eliteTier != null)
                .put("eliteTier", eliteTier == null ? 0 : eliteTier)
                .put("hotZoneElite", hotShards > 0)
                .write();
        if (e.bold() || eliteTier != null) eliteKill(e.from(), "portal_shards");
    }

    private static void announced(DropEvent.DropAnnounced e, ItemRecord hoverItem) {
        RunTracker.count(DropAnnouncementsByMob.CAT, e.mob(), 1);
        Json row = Json.obj()
                .put("mob", e.mob())
                .put("mobBold", e.mobBold())
                .put("namedElite", CompanionConfig.namedElites().containsKey(e.mob()))
                .put("label", e.label());
        RunTracker.count(DropAnnouncements.CAT, DropAnnouncements.TOTAL, 1);
        if (hoverItem != null) {
            // The hover has display NBT only (name + lore), so derive tier/rarity/slot from it.
            HoverDrop d = new HoverDrop(hoverItem);
            row.put("derived", d.toJson())
                    .put("itemName", hoverItem.cleanName())
                    .put("item", hoverItem.toJson());
            if (d.isGear()) {
                RunTracker.count(AnnouncedGearByTier.CAT, "T" + d.tier, 1);
                RunTracker.count(AnnouncedGearByTierRarity.CAT, "T" + d.tier + " " + d.rarity, 1);
                RunTracker.count(AnnouncedGearBySlot.CAT, d.slot + " T" + d.tier, 1);
            } else {
                RunTracker.count(AnnouncedOther.CAT, hoverItem.cleanName(), 1);
            }
        }
        ChatRow.of("drop_announce").raw("data", row.toString()).write();
        // DR's "X dropped: SHOW" is hidden from the main chat (DrtCompanion ALLOW_GAME); it becomes a DRT line with
        // the item on hover, ticked when the item is picked up.
        // The drop of an Item Find proc is that line (not a second one), and its rarity colours the "Item Find!" title.
        boolean viaItemFind = hoverItem != null && ItemFindLink.claim(System.currentTimeMillis());
        if (viaItemFind)
            Inputs.dispatcher()
                    .publish(new ProcFired(
                            ProcFired.Step.DROP,
                            System.currentTimeMillis(),
                            itemFindColour(new HoverDrop(hoverItem).rarity)));
        if (hoverItem != null && ChatEvents.hidesDropLines()) dropLine(e.mob(), hoverItem, viaItemFind);
    }

    /** The title colour (RGB) of an Item Find drop of this rarity name; gold when the rarity is not known. */
    static int itemFindColour(String rarity) {
        Rarity r = Rarity.parse(rarity);
        return r == null ? Theme.ITEM_FIND_GOLD : Theme.rarity(r) & 0xFFFFFF;
    }

    private static void dropLine(String mob, ItemRecord hoverItem, boolean viaItemFind) {
        HoverDrop d = new HoverDrop(hoverItem);
        StringBuilder bars = new StringBuilder();
        if (d.tier > 0) bars.append(" ").append(DrColors.bars(d.tier, Theme.tierCode(Tier.of(d.tier))));
        if (d.rarity != null && Rarity.rankOf(d.rarity) > 0)
            bars.append(" ").append(DrColors.bars(Rarity.rankOf(d.rarity), Rarity.codeOf(d.rarity)));
        String head = viaItemFind ? "§aItem Find§7: §r" : "§7" + mob + " §8▸ §r";
        Session.chat(head + hoverItem.name + bars, hoverItem.icon, hoverItem.cleanName());
    }

    private static void eliteSpawn(DropEvent.EliteSpawn e) {
        RunTracker.count(EliteSpawnsCounts.CAT, e.name(), 1);
        ChatRow.of("elite_spawn")
                .put("name", e.name())
                .put("by", e.by())
                .put("namedElite", CompanionConfig.namedElites().containsKey(e.name()))
                .put("x", e.x())
                .put("y", e.y())
                .put("z", e.z())
                .write();
    }

    /**
     * One elite kill, deduped per name over ELITE_DEDUPE_MS across both signals (a portal-shard line naming
     * a bold / named source, or a bold-named mob you killed dying in KillTracker). Only BOLD names are elites —
     * some elites share their name with a normal mob (e.g. Altar Guardian). Buckets, each per name + _total:
     *   namedEliteKills  in the named_elites list (all seeded at 0)
     *   lootSlimeKills   "... Loot Slime" (relic-perk ambush: Hoarding / Cursed Loot Slime)
     *   eliteKills       every other bold mob = normal elite
     */
    public static void eliteKill(String name, String via) {
        long now = System.currentTimeMillis();
        Long last = LAST_ELITE_KILL.get(name);
        if (last != null && now - last < ELITE_DEDUPE_MS) return;
        LAST_ELITE_KILL.put(name, now);
        Integer tier = CompanionConfig.namedElites().get(name);
        String bucket = eliteBucket(name);
        RunTracker.count(bucket, name, 1);
        if (tier != null) {
            Inputs.dispatcher().publish(new DryFacts.EliteKill(System.currentTimeMillis(), name));
            RunTracker.count(NamedEliteKillsByTier.CAT, "T" + tier, 1);
        } else {
            RunTracker.count(bucket, "_total", 1);
        }
        ChatRow.of("elite_kill")
                .put("name", name)
                .put("bucket", bucket)
                .put("namedElite", tier != null)
                .put("tier", tier == null ? 0 : tier)
                .put("via", via)
                .write();
    }

    public static String eliteBucket(String name) {
        if (CompanionConfig.namedElites().containsKey(name)) return NamedEliteKills.CAT;
        if (name.endsWith("Loot Slime")) return LootSlimeKills.CAT;
        return EliteKills.CAT;
    }

    /** A relic modifier that spawned a Realmbinder mob; {@code opens} when its text names a portal, rift or gateway. */
    private static void relicFact(DropEvent.RelicProc e) {
        if (!"realmbinder".equals(e.kind())) return;
        String text = e.text().toLowerCase(Locale.ROOT);
        boolean opens = text.contains("portal") || text.contains("rift") || text.contains("gateway");
        StatsFacts.publish(new LootFacts.RealmbinderSpawn(System.currentTimeMillis(), opens));
    }

    private static void proc(String source, String result, String booster) {
        StatsFacts.proc(System.currentTimeMillis(), ProcKind.ofSource(source), 1, result);
        if ("Key Find".equals(source)) VaultEffects.keyFindProc();
        boolean mythic = result.toLowerCase(Locale.ROOT).contains("mythic");
        RunTracker.count(Procs.CAT, source + " -> " + result, 1);
        RunTracker.count(ProcsBySource.CAT, source, 1);
        if (mythic) {
            // Flagged: a mythic proc is the rarest outcome: counted separately and highlighted in chat.
            RunTracker.count(Procs.CAT, Procs.MYTHIC, 1);
            RunTracker.count(MythicProcs.CAT, source, 1);
            Session.chat("§6§l✦ MYTHIC PROC §r§6(" + source + (booster != null ? " by " + booster : "") + ")");
            // A notice for the notifications module (a toast, when that module is on): its id is the run module's own.
            Inputs.dispatcher()
                    .publish(new NamedFact(
                            Id.of("capture", "notice"),
                            1,
                            Map.of("text", "§6§l✦ MYTHIC PROC §r§e" + source, "tone", "GOLD")));
        }
        ChatRow row =
                ChatRow.of("proc").put("source", source).put("result", result).put("mythic", mythic);
        if (booster != null) row.put("booster", booster);
        row.write();
    }
}
