package com.drtheory.companion.feature.capture.drops.api;

import com.drtheory.companion.core.domain.event.ChatEvent;
import com.drtheory.companion.feature.capture.drops.DropEffects;
import com.drtheory.companion.feature.capture.drops.DropLog;
import com.drtheory.companion.feature.capture.drops.DropStacks;
import com.drtheory.companion.feature.capture.drops.HotKillShards;
import com.drtheory.companion.feature.capture.drops.InventoryWatcher;
import com.drtheory.companion.feature.capture.drops.LootEffects;
import com.drtheory.companion.feature.capture.drops.PickupTracker;
import com.drtheory.companion.platform.input.ChatLine;
import com.drtheory.companion.platform.item.ItemRecord;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/** The loot side of a run as the rest of capture sees it: inventory and pickup watching, drop facts, chat effects. */
public final class DropFacts {

    /** Key of the item stack in a stored drop row. */
    public static final String STACK = DropStacks.STACK;

    /** The client tick: diffs the inventory against the last one. */
    public static void tick(Minecraft mc) {
        InventoryWatcher.tick(mc);
    }

    /** The dump key: writes the inventory (and, with {@code chest}, the open container) to the debug log. */
    public static void manualDump(boolean chest) {
        InventoryWatcher.manualDump(chest);
    }

    /** Forgets the pickups seen so far (world change). */
    public static void resetPickups() {
        PickupTracker.reset();
    }

    /** A collect packet: an item entity was picked up. */
    public static void onCollect(int itemEntityId, int collectorId, int amount) {
        PickupTracker.onCollect(itemEntityId, collectorId, amount);
    }

    /** Appends a drop to the drops log of the current run. */
    public static void writeDrop(ItemRecord r) {
        DropLog.write(r);
    }

    /** Applies a chat event (gems, vault, professions, drops, session) to the run counters. */
    public static void apply(ChatEvent event, ChatLine line) {
        LootEffects.apply(event, line);
    }

    /** An elite mob died. */
    public static void eliteKill(String baseName, String via) {
        DropEffects.eliteKill(baseName, via);
    }

    /** The counter bucket of an elite mob, or null. */
    public static String eliteBucket(String baseName) {
        return DropEffects.eliteBucket(baseName);
    }

    /** Shards of a hot kill that arrived late: how many. */
    public static long hotKillLate(String name, boolean hot, long now) {
        return HotKillShards.SHARED.onKill(name, hot, now);
    }

    /** The item stack of a stored drop row. */
    public static ItemStack stack(JsonObject d) {
        return DropStacks.of(d);
    }

    /** The coloured name of a stored drop row. */
    public static String coloured(JsonObject d) {
        return DropStacks.coloured(d);
    }

    /** One line summary of a stored drop row. */
    public static String summary(JsonObject d) {
        return DropStacks.summary(d);
    }

    private DropFacts() {}
}
