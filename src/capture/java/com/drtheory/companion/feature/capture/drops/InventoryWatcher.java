package com.drtheory.companion.feature.capture.drops;

import com.drtheory.companion.api.v0.fact.EnchantStats;
import com.drtheory.companion.api.v0.fact.ItemAcquired;
import com.drtheory.companion.api.v0.fact.ItemEnchanted;
import com.drtheory.companion.core.chat.parse.ItemRules;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.core.domain.ItemTypes;
import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.RunCounters.ChestLoot;
import com.drtheory.companion.core.domain.RunCounters.ChestLootByType;
import com.drtheory.companion.core.domain.RunCounters.Fishing;
import com.drtheory.companion.core.domain.RunCounters.Mining;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.event.DungeonBinChanged;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.domain.stats.LootOutcomes;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.feature.capture.ChatContext;
import com.drtheory.companion.feature.capture.ChestTracker;
import com.drtheory.companion.feature.capture.DungeonBinReplay;
import com.drtheory.companion.feature.capture.KillTracker;
import com.drtheory.companion.feature.capture.RunSettings;
import com.drtheory.companion.feature.capture.RunStore;
import com.drtheory.companion.feature.capture.RunTracker;
import com.drtheory.companion.feature.capture.StatsFacts;
import com.drtheory.companion.feature.capture.UpgradeTracker;
import com.drtheory.companion.feature.capture.conquest.api.ConquestEvents;
import com.drtheory.companion.feature.capture.dungeon.api.DungeonFeature;
import com.drtheory.companion.feature.capture.finds.FindLive;
import com.drtheory.companion.feature.capture.trinket.TrinketCapture;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.item.DrHints;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.item.KeyCensus;
import com.drtheory.companion.platform.session.DropNotices;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.text.Legacy;
import com.drtheory.companion.ui.DrColors;
import com.drtheory.companion.ui.Theme;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Detects items newly entering the player's inventory by diffing a per-tick snapshot.
 *
 * Identity: items with a DR dupe id are tracked individually by that id; everything else is tracked
 * as a "kind" (item + meta + NBT hash) with a total count. Snapshot covers main inventory, armour,
 * offhand, the 2x2 crafting grid and the cursor stack, so moving an item around inside a GUI never
 * looks like losing and re-gaining it.
 *
 * Rows (items.jsonl unless noted):
 *   acquired      dupe id never seen this session, picked up / server-given -> full NBT + source + context.
 *                 isNewDrop=false when its origin timestamp is older than freshDropMaxAgeSeconds (an old
 *                 item you dropped and picked back up) — only new drops are counted / announced.
 *   transferred_in  arrived from a container or GUI (bank, realm chest, merchant, trade) — never a drop
 *   reacquired    dupe id seen earlier (bank, trade back)   -> light row, full NBT only if it changed
 *   modified      same dupe id, different NBT (orb, enchant, augment applied) -> full NBT.
 *                 Durability / tool-xp ticks are NOT modifications (crossbow durability produced 112 noise rows
 *                 in the first capture); tool xp gains go to the run's professionXp counter instead.
 *   stack_gain    a non-dupe kind's total count went up     -> full NBT + delta. Items with no DR
 *                 "type" key (Hearthstone, Character Profile, Quest Journal menu items) are skipped —
 *                 the server re-sends them on every teleport.
 *   removed       dupe id left the inventory                -> light row
 *   duplicate_dupe  the same dupe id in two slots at once   -> anomaly row (dupe detection signal)
 *   baseline      (snapshots.jsonl) items present at join / respawn / bulk resync — not drops
 */
public final class InventoryWatcher {

    /** Client tick counter (main thread), shared with PickupTracker. */
    private static long tick = 0;

    /** The client tick counter. */
    public static long tickCount() {
        return tick;
    }

    /** More than this many unseen dupe items appearing in one tick with no GUI open = inventory resync. */
    private static final int BULK_SYNC_THRESHOLD = 4;

    private static ClientLevel lastWorld = null;
    private static LocalPlayer lastPlayer = null;
    private static int grace = 0;

    /** Per-slot cache so ItemRecords (SNBT + sha1 + hint walk) are only rebuilt when a slot changes. */
    private static final Map<String, Long> SLOT_FP = new HashMap<>();

    private static final Map<String, ItemRecord> SLOT_REC = new HashMap<>();

    /** What was held a tick ago, and the record of each item in it (by {@link InventoryDiff.Held#key()}). */
    private static InventoryDiff.Snapshot prev = InventoryDiff.Snapshot.EMPTY;

    private static Map<String, ItemRecord> prevRecords = new HashMap<>();

    private static final InventoryDiff.State STATE = new InventoryDiff.State();
    private static final Set<String> BIN_SEEN = new HashSet<>();
    private static boolean binOpen;

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            if (lastWorld != null) resetSession();
            return;
        }
        if (mc.level != lastWorld || mc.player != lastPlayer) {
            if (lastWorld == null) Session.startSession();
            lastWorld = mc.level;
            lastPlayer = mc.player;
            grace = RunSettings.BASELINE_GRACE_TICKS.get();
            forgetPrevious();
            SLOT_FP.clear();
            SLOT_REC.clear();
            PickupTracker.clear();
        }
        tick++;
        TrinketCapture.tick(mc);
        RunTracker.tick();
        DungeonFeature.tick();
        try {
            diff(mc);
            observeCollectionBin(mc);
        } catch (Throwable t) {
            // A capture bug must never crash the client; drop this tick.
        }
        if (grace > 0) grace--;
    }

    private static void resetSession() {
        FoundItems.reset();
        // Disconnect / shard transfer keeps the run: DR prints no zone line on login, so the run simply
        // continues in the next session (user decision after capture 5).
        Session.flushAll();
        lastWorld = null;
        lastPlayer = null;
        forgetPrevious();
        SLOT_FP.clear();
        SLOT_REC.clear();
        STATE.clearSession();
        BIN_SEEN.clear();
        PickupTracker.clear();
    }

    private static void forgetPrevious() {
        prev = InventoryDiff.Snapshot.EMPTY;
        prevRecords = new HashMap<>();
    }

    // ------------------------------------------------------------------ snapshot

    /** Ordered slot label -> stack for everything the player personally holds. */
    private static Map<String, ItemStack> playerSlots(LocalPlayer p) {
        Map<String, ItemStack> out = new LinkedHashMap<>();
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getNonEquipmentItems().size(); i++)
            out.put(
                    (i < 9 ? "hotbar:" : "main:") + i,
                    inv.getNonEquipmentItems().get(i));
        out.put("armor:feet", p.getItemBySlot(EquipmentSlot.FEET));
        out.put("armor:legs", p.getItemBySlot(EquipmentSlot.LEGS));
        out.put("armor:chest", p.getItemBySlot(EquipmentSlot.CHEST));
        out.put("armor:head", p.getItemBySlot(EquipmentSlot.HEAD));
        out.put("offhand", p.getItemBySlot(EquipmentSlot.OFFHAND));
        AbstractContainerMenu c = p.inventoryMenu;
        for (int i = 1; i <= 4 && i < c.slots.size(); i++)
            out.put("craft:" + i, c.getSlot(i).getItem());
        out.put("cursor", p.containerMenu.getCarried());
        return out;
    }

    private static ItemRecord recordFor(String slot, ItemStack s) {
        long fp = (((long) System.identityHashCode(s)) << 32)
                ^ (s.getCount() * 31L
                        + s.getDamageValue() * 1009L
                        + s.getComponentsPatch().hashCode() * 7919L);
        Long old = SLOT_FP.get(slot);
        if (old != null && old == fp) return SLOT_REC.get(slot);
        ItemRecord r = new ItemRecord(s);
        SLOT_FP.put(slot, fp);
        SLOT_REC.put(slot, r);
        return r;
    }

    // ------------------------------------------------------------------ diff

    private static void diff(Minecraft mc) {
        InventoryDiff.Snapshot cur = new InventoryDiff.Snapshot();
        Map<String, ItemRecord> records = new HashMap<>();
        for (Map.Entry<String, ItemStack> e : playerSlots(mc.player).entrySet()) {
            ItemStack s = e.getValue();
            if (s == null || s.isEmpty()) {
                SLOT_FP.remove(e.getKey());
                SLOT_REC.remove(e.getKey());
                if (grace == 0 && e.getKey().startsWith("armor:")) FindLive.armor(e.getKey(), null);
                continue;
            }
            ItemRecord r = recordFor(e.getKey(), s);
            if (grace == 0 && e.getKey().startsWith("armor:")) FindLive.armor(e.getKey(), r);
            InventoryDiff.Held h = InventoryDiff.Held.of(r, e.getKey());
            cur.add(h);
            records.put(h.key(), r);
        }
        InventoryDiff.Context ctx = new InventoryDiff.Context(
                Session.capturing(),
                grace,
                mc.gui.screen() != null,
                RunSettings.LOG_REMOVALS.get(),
                RunSettings.LOG_STACKABLES.get());
        if (grace == 0) observeTrinkets(mc, prev, cur, records);
        for (InventoryDiff.Change c : InventoryDiff.diff(prev, cur, STATE, ctx)) apply(mc, c, records);
        if (grace == 0) {
            observeEnchants(prev, cur, records);
            observeUpgrades(mc, prev, cur);
        }
        UpgradeTracker.tick();
        prev = cur;
        prevRecords = records;
    }

    private static void observeTrinkets(
            Minecraft mc,
            InventoryDiff.Snapshot before,
            InventoryDiff.Snapshot after,
            Map<String, ItemRecord> records) {
        for (String key : before.dupes.keySet()) {
            if (!after.dupes.containsKey(key) && prevRecords.get(key) != null)
                TrinketCapture.removed(mc, prevRecords.get(key));
        }
        for (String key : after.dupes.keySet()) {
            if (!before.dupes.containsKey(key) && records.get(key) != null)
                TrinketCapture.gain(mc, records.get(key), 1);
        }
        for (var entry : after.kinds.entrySet()) {
            int delta = entry.getValue() - before.kinds.getOrDefault(entry.getKey(), 0);
            if (delta > 0 && records.get(entry.getKey()) != null)
                TrinketCapture.gain(mc, records.get(entry.getKey()), delta);
        }
    }

    /** Items held in both snapshots whose data changed: the enchant level and Chaos flag go to the line-80 streak (it works with capture off). */
    private static void observeEnchants(
            InventoryDiff.Snapshot before, InventoryDiff.Snapshot after, Map<String, ItemRecord> now) {
        for (Map.Entry<String, InventoryDiff.Held> e : after.dupes.entrySet()) {
            InventoryDiff.Held was = before.dupes.get(e.getKey());
            if (was == null || was.nbtHash().equals(e.getValue().nbtHash())) continue;
            ItemRecord a = prevRecords.get(e.getKey()), b = now.get(e.getKey());
            if (a == null || b == null) continue;
            Inputs.dispatcher().publish(new ItemEnchanted(streakStats(a), streakStats(b)));
            UpgradeTracker.changed(a, b);
        }
    }

    /** The upgrade tracker's other inputs: dupe items that left, and a stack of Orbs of Chaos that shrank (only with no container open). */
    private static void observeUpgrades(Minecraft mc, InventoryDiff.Snapshot before, InventoryDiff.Snapshot after) {
        if (mc.player == null || mc.player.containerMenu != mc.player.inventoryMenu) return;
        for (String k : before.dupes.keySet())
            if (!after.dupes.containsKey(k) && prevRecords.get(k) != null) UpgradeTracker.gone(prevRecords.get(k));
        if (chaosOrbs(after) < chaosOrbs(before)) UpgradeTracker.orbUsed();
    }

    private static int chaosOrbs(InventoryDiff.Snapshot s) {
        int n = 0;
        for (Map.Entry<String, InventoryDiff.Held> e : s.kindHeld.entrySet())
            if (ItemTypes.CHAOS_ORB.equals(e.getValue().drType())) n += s.kinds.getOrDefault(e.getKey(), 0);
        return n;
    }

    private static EnchantStats streakStats(ItemRecord r) {
        return new EnchantStats(
                r.num(DrTags.ENCHANT_LEVEL, 0), r.num(DrTags.ITEM_FLAGS, 0), r.num(DrTags.ENCHANT_PROTECTED, 0) > 0);
    }

    private static void apply(Minecraft mc, InventoryDiff.Change c, Map<String, ItemRecord> now) {
        switch (c) {
            case InventoryDiff.Duplicate d -> writeDuplicate(d, now.get(d.key()));
            case InventoryDiff.Appeared a -> appeared(mc, a, now.get(a.now().key()));
            case InventoryDiff.ToolXp x -> toolXp(now.get(x.now().key()), x.gained());
            case InventoryDiff.Modified m ->
                modified(mc, prevRecords.get(m.before().key()), m, now);
            case InventoryDiff.Removed r ->
                removed(mc, prevRecords.get(r.before().key()), r);
            case InventoryDiff.KindBaseline b -> kindBaseline(b, now.get(b.now().key()));
            case InventoryDiff.KindGain g -> kindGain(mc, g, now.get(g.now().key()));
            case InventoryDiff.ItemLeft l ->
                ConquestEvents.itemLeft(mc, prevRecords.get(l.kind().key()), l.count());
        }
    }

    private static void writeDuplicate(InventoryDiff.Duplicate d, ItemRecord r) {
        Session.itemsWriter()
                .write(Session.baseRow("duplicate_dupe")
                        .put("dupe", r.dupe)
                        .putStrings("slots", d.slots())
                        .put("item", r.toJson())
                        .toString());
    }

    /** A dupe item that was not held a tick ago: a baseline row, an acquisition, or a re-acquisition. */
    private static void appeared(Minecraft mc, InventoryDiff.Appeared a, ItemRecord r) {
        String slot = a.now().slot();
        if (a.baselineReason() != null) {
            KeyCensus.record(r.tag, r.itemId);
            Session.snapshotsWriter()
                    .write(Session.baseRow("baseline")
                            .put("reason", a.baselineReason())
                            .put("slot", slot)
                            .put("item", r.toJson())
                            .toString());
            return;
        }
        Json ctx = Json.obj();
        String source = source(mc, r, ctx);
        if (a.lastHash() == null) acquired(mc, r, slot, source, ctx);
        else reacquired(mc, r, slot, source, ctx, a.lastHash());
    }

    private static void acquired(Minecraft mc, ItemRecord r, String slot, String source, Json ctx) {
        KeyCensus.record(r.tag, r.itemId);
        long now = System.currentTimeMillis();
        long age = r.originAgeMs(now);
        boolean gathered = isGathered(source);
        boolean newDrop = gathered
                && (age < 0 || age <= RunSettings.FRESH_DROP_MAX_AGE_SECONDS.get() * 1000L)
                // gem notes made at the bank arrive from the server; only notes picked up are drops
                && !(ItemRules.kind(r.drType) == ItemKind.GEM_NOTE && !"pickup".equals(source));
        Session.itemsWriter()
                .write(Session.baseRow(gathered ? "acquired" : "transferred_in", now)
                        .put("source", source)
                        .put("slot", slot)
                        .put("isNewDrop", newDrop)
                        .put("originAgeMs", age)
                        .put("item", r.toJson())
                        .put("context", context(mc, ctx))
                        .toString());
        if (!gathered && Session.saving() && DungeonBinReplay.isCollectionBin(containerTitle(mc)) && newBinItem(mc, r))
            notifyBinChanged();
        if (!newDrop) return;
        Inputs.dispatcher().publish(new ItemAcquired(r.cleanName(), 1, source, rarityOf(r)));
        RunTracker.gathered(r, 1, source);
        announceGathered(r, 1, now);
        DungeonFeature.onInventoryGain(r, 1);
        // Announced as a drop a moment ago → tick that DRT line instead of a second one.
        if (RunSettings.CHAT_ON_ACQUIRE.get() && !DropNotices.claim(r.cleanName()))
            Session.chat("§r" + r.name + bars(r) + sourceTag(source), r.icon, null);
    }

    private static void reacquired(Minecraft mc, ItemRecord r, String slot, String source, Json ctx, String lastHash) {
        boolean same = lastHash.equals(r.semHash);
        Json row = Session.baseRow("reacquired")
                .put("source", source)
                .put("slot", slot)
                .put("dupe", r.dupe)
                .put("semHash", r.semHash)
                .put("nbtSameAsLastSeen", same);
        if (!same) {
            KeyCensus.record(r.tag, r.itemId);
            row.put("prevNbtHash", lastHash).put("item", r.toJson());
        }
        Session.itemsWriter().write(row.put("context", context(mc, ctx)).toString());
    }

    /** Only durability / xp moved. Tool xp (pickaxe, rod) is a useful run stat. */
    private static void toolXp(ItemRecord cur, int gained) {
        String prof = ProfessionEffects.category(ItemRules.kind(cur.drType), cur.drType);
        RunTracker.count(prof, prof.equals(Fishing.CAT) ? Fishing.XP : Mining.XP, gained);
    }

    private static void modified(Minecraft mc, ItemRecord prev, InventoryDiff.Modified m, Map<String, ItemRecord> now) {
        ItemRecord cur = now.get(m.now().key());
        KeyCensus.record(cur.tag, cur.itemId);
        Session.itemsWriter()
                .write(Session.baseRow("modified")
                        .put("slot", m.now().slot())
                        .put("prevNbtHash", prev.nbtHash)
                        .put("prevSnbt", prev.snbt)
                        .put("item", cur.toJson())
                        .put("context", context(mc, Json.obj()))
                        .toString());
    }

    private static void removed(Minecraft mc, ItemRecord r, InventoryDiff.Removed removed) {
        if (removed.inWorld()) ConquestEvents.itemLeft(mc, r, 1);
        Session.itemsWriter()
                .write(Session.baseRow("removed")
                        .put("dupe", r.dupe)
                        .put("nbtHash", r.nbtHash)
                        .put("name", r.name)
                        .put("lastSlot", removed.before().slot())
                        .put("screen", screenName(mc))
                        .put("container", containerTitle(mc))
                        .toString());
    }

    /** The pickup the latest {@link #source} call matched, for the Statistics facts of the same arrival. */
    private static PickupTracker.Pickup claimed;

    private static void announceGathered(ItemRecord r, int amount, long now) {
        if ("Tattered Parchment".equals(r.cleanName())) {
            LootFacts.Activity scroll = LootOutcomes.scrollSource(r.cleanName(), r.lore, r.str(DrTags.ORIGIN));
            if (scroll != null) StatsFacts.publish(new LootFacts.TreasureScroll(now, scroll));
            return;
        }
        if (r.drType == null || CompanionConfig.isNonLoot(r.drType)) return;
        ItemKind kind = ItemRules.kind(r.drType);
        if (kind == ItemKind.GEM_NOTE) return;
        PickupTracker.Pickup p = claimed;
        ItemFacts.Ground ground = p == null ? null : p.ground();
        ChestTracker.Opened chest = ground == null ? null : ChestTracker.lootOf(ground.x(), ground.y(), ground.z());
        ItemFacts.gathered(
                kind,
                r.drType,
                r.tier,
                r.cleanName(),
                ItemRules.isMythic(r.effectiveRarity()),
                amount,
                now,
                ground,
                chest);
    }

    private static void kindBaseline(InventoryDiff.KindBaseline b, ItemRecord r) {
        KeyCensus.record(r.tag, r.itemId);
        Session.snapshotsWriter()
                .write(Session.baseRow("baseline")
                        .put("reason", b.reason())
                        .put("slot", b.now().slot())
                        .put("total", b.total())
                        .put("item", r.toJson())
                        .toString());
    }

    private static void kindGain(Minecraft mc, InventoryDiff.KindGain g, ItemRecord r) {
        int delta = g.delta();
        long now = System.currentTimeMillis();
        Json ctx = Json.obj();
        String source = source(mc, r, ctx);
        if (g.firstCensus()) KeyCensus.record(r.tag, r.itemId);
        boolean gathered = isGathered(source);
        if (gathered) {
            Inputs.dispatcher().publish(new ItemAcquired(r.cleanName(), delta, source, rarityOf(r)));
            RunTracker.gathered(r, delta, source);
            announceGathered(r, delta, now);
            DungeonFeature.onInventoryGain(r, delta);
            announceStackGain(r, delta, source);
        }
        Session.itemsWriter()
                .write(Session.baseRow(gathered ? "stack_gain" : "transferred_in", now)
                        .put("source", source)
                        .put("slot", g.now().slot())
                        .put("delta", delta)
                        .put("total", g.total())
                        .put("item", r.toJson())
                        .put("context", context(mc, ctx))
                        .toString());
    }

    /**
     * Stackable drops (orbs, tablets, scrolls, books, fragments...) are announced like gear; gems are already announced by DR
     * itself, and non-loot items are skipped.
     */
    private static void announceStackGain(ItemRecord r, int delta, String source) {
        if (!RunSettings.CHAT_ON_ACQUIRE.get()
                || ItemRules.kind(r.drType) == ItemKind.GEM
                || CompanionConfig.isNonLoot(r.drType)) return;
        if (!DropNotices.claim(r.cleanName()))
            Session.chat(
                    (delta > 1 ? "§7" + delta + "× " : "") + "§r" + r.name + bars(r) + sourceTag(source), r.icon, null);
    }

    /** Pickups are the normal case and get no tag (user); other sources (server, bank…) stay visible. */
    static String sourceTag(String source) {
        return "pickup".equals(source) ? "" : " §7(" + source + ")";
    }

    /** " |||||  |||||" — tier bars in the tier colour, then rarity bars in the rarity colour (grey = remaining). */
    static String bars(ItemRecord r) {
        StringBuilder sb = new StringBuilder();
        if (r.tier > 0) sb.append(" ").append(DrColors.bars(r.tier, Theme.tierCode(Tier.of(r.tier))));
        String rar = r.effectiveRarity();
        if (rar != null && Rarity.rankOf(rar) > 0)
            sb.append(" ").append(DrColors.bars(Rarity.rankOf(rar), Rarity.codeOf(rar)));
        return sb.toString();
    }

    // ------------------------------------------------------------------ context

    /** Decide how the item arrived; a matched pickup is written into ctx. */
    private static String source(Minecraft mc, ItemRecord r, Json ctx) {
        PickupTracker.Pickup p = PickupTracker.claim(r, tick);
        claimed = p;
        if (p != null) {
            ctx.put("pickup", p.toJson(r, tick));
            ChestTracker.Opened chest = ChestTracker.lootOf(p.x, p.y, p.z);
            if (chest != null) {
                ctx.put("chestLoot", ChestTracker.toJson(chest));
                RunTracker.count(ChestLootByType.CAT, chest.type == null ? "unknown" : chest.type, 1);
                RunTracker.count(ChestLoot.CAT, (r.drType == null ? "?" : r.drType) + " " + r.cleanName(), 1);
            }
            return "pickup";
        }
        // The player's own inventory screen is not a transfer source — gems kept arriving while it was open
        // (1.12 capture 4). Only foreign containers / GUIs are.
        Screen screen = mc.gui.screen();
        if (screen == null || screen instanceof InventoryScreen || screen instanceof ChatScreen) {
            // A mining / fishing treasure or junk find announced just before: a find, not a drop (not "gathered").
            String found = FoundItems.claim(r);
            return found != null ? found : "server";
        }
        if (screen instanceof AbstractContainerScreen<?>) return "container";
        return "gui";
    }

    /**
     * Whether an arrival is gathered (a drop): ground pickups and server-given items (gems, ore, fish go
     * straight into the inventory). Anything taken out of a container GUI is NOT — DR loot chests
     * spill their loot on the ground when opened with a key, so a container is always storage (bank,
     * realm chest), a merchant or an NPC (capture 2: realm-chest potions/orbs and bank T4 pieces were
     * wrongly counted). Other GUIs (trades, menus) are not drops either.
     */
    private static boolean isGathered(String source) {
        return "pickup".equals(source) || "server".equals(source);
    }

    private static Json context(Minecraft mc, Json ctx) {
        LocalPlayer p = mc.player;
        ctx.put("screen", screenName(mc))
                .put("container", containerTitle(mc))
                .put(
                        "pos",
                        Json.obj()
                                .put("x", p.getX())
                                .put("y", p.getY())
                                .put("z", p.getZ())
                                .put("cx", p.getBlockX() >> 4)
                                .put("cz", p.getBlockZ() >> 4))
                .put("heldSlot", p.getInventory().getSelectedSlot())
                .raw("recentKill", KillTracker.recentKillJson())
                .raw("chat", ChatContext.recentJson());
        return ctx;
    }

    private static String screenName(Minecraft mc) {
        Screen s = mc.gui.screen();
        return s == null ? null : s.getClass().getName();
    }

    private static String containerTitle(Minecraft mc) {
        Screen s = mc.gui.screen();
        if (!(s instanceof AbstractContainerScreen<?>) || s instanceof InventoryScreen) return null;
        return Legacy.of(s.getTitle());
    }

    // ------------------------------------------------------------------ manual dump (K)

    /** A visible bin stack can identify a reward even before the player withdraws it. */
    private static void observeCollectionBin(Minecraft mc) {
        String title = containerTitle(mc);
        if (!Session.saving() || !DungeonBinReplay.isCollectionBin(title)) {
            if (binOpen) {
                SLOT_FP.keySet().removeIf(key -> key.startsWith("bin:"));
                SLOT_REC.keySet().removeIf(key -> key.startsWith("bin:"));
                binOpen = false;
            }
            return;
        }
        binOpen = true;
        boolean added = false;
        for (Slot slot : mc.player.containerMenu.slots) {
            if (slot.container == mc.player.getInventory() || !slot.hasItem()) continue;
            ItemRecord item = recordFor("bin:" + slot.index, slot.getItem());
            if (!newBinItem(mc, item)) continue;
            Json detail = Json.obj()
                    .put("dupe", item.dupe)
                    .put("nameClean", item.cleanName())
                    .put("drType", item.drType)
                    .put("tier", item.tier)
                    .put("effectiveRarity", item.effectiveRarity())
                    .put("origin", DrHints.parseOrigin(item.str(DrTags.ORIGIN)));
            Session.itemsWriter()
                    .write(Session.baseRow("collection_bin_seen")
                            .put("container", title)
                            .put("item", detail)
                            .toString());
            added = true;
        }
        if (added) notifyBinChanged();
    }

    private static boolean newBinItem(Minecraft mc, ItemRecord item) {
        if (item.dupe == null || !ItemRules.isGear(item.drType)) return false;
        String[] source = DrHints.originCategoryAndPlayer(item.str(DrTags.ORIGIN));
        if (!"Dungeon Reward".equals(source[0])
                || !mc.player.getName().getString().equalsIgnoreCase(source[1])) return false;
        return BIN_SEEN.add(PlayerState.characterKey(mc.player.getUUID()) + ":" + item.dupe);
    }

    private static void notifyBinChanged() {
        Session.itemsWriter().flush();
        RunStore.collectionBinChanged();
        Inputs.dispatcher().publish(new DungeonBinChanged());
    }

    /** Write the full NBT of every inventory item (and the open container's items) to snapshots.jsonl. */
    public static void manualDump(boolean includeContainer) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int inv = 0, cont = 0;
        for (Map.Entry<String, ItemStack> e : playerSlots(mc.player).entrySet()) {
            if (e.getValue() == null || e.getValue().isEmpty()) continue;
            ItemRecord r = new ItemRecord(e.getValue());
            KeyCensus.record(r.tag, r.itemId);
            Session.snapshotsWriter()
                    .write(Session.baseRow("dump")
                            .put("scope", "inventory")
                            .put("slot", e.getKey())
                            .put("item", r.toJson())
                            .toString());
            inv++;
        }
        AbstractContainerMenu c = mc.player.containerMenu;
        if (includeContainer && c != null && c != mc.player.inventoryMenu) {
            String title = containerTitle(mc);
            for (Slot s : c.slots) {
                if (s.container == mc.player.getInventory() || !s.hasItem()) continue;
                ItemRecord r = new ItemRecord(s.getItem());
                KeyCensus.record(r.tag, r.itemId);
                Session.snapshotsWriter()
                        .write(Session.baseRow("dump")
                                .put("scope", "container")
                                .put("container", title)
                                .put("slot", "c:" + s.index)
                                .put("item", r.toJson())
                                .toString());
                cont++;
            }
        }
        Session.flushAll();
        Session.chat("Dumped §e" + inv + "§r inventory" + (includeContainer ? " + §e" + cont + "§r container" : "")
                + " items.");
    }

    /** The item's effective rarity for {@link ItemAcquired}, "" when it has none. */
    private static String rarityOf(ItemRecord r) {
        String x = r.effectiveRarity();
        return x == null ? "" : x;
    }
}
