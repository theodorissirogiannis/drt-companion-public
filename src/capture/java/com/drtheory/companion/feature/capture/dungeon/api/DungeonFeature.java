package com.drtheory.companion.feature.capture.dungeon.api;

import com.drtheory.companion.core.domain.DungeonInfo;
import com.drtheory.companion.feature.capture.dungeon.DungeonTracker;
import com.drtheory.companion.platform.item.ItemRecord;

/** The dungeon tracking as the rest of capture sees it: the chat line, the ticks, the inventory hooks and the HUD snapshot. */
public final class DungeonFeature {

    /** The entry facts of the dungeon you are in, or null outside one. */
    public static DungeonInfo info() {
        return DungeonTracker.info();
    }

    /** A chat line: true when it was a dungeon line (consumed). */
    public static boolean onLine(String clean, ItemRecord hoverItem) {
        return DungeonTracker.onLine(clean, hoverItem);
    }

    /** Every tick while capturing. */
    public static void tick() {
        DungeonTracker.tick();
    }

    /** Every tick with nothing recorded. */
    public static void lightTick() {
        DungeonTracker.lightTick();
    }

    /** A collection-bin line while rewards are handed out. */
    public static void onCollectionBin(String itemName) {
        DungeonTracker.onCollectionBin(itemName);
    }

    /** An item entered the inventory. */
    public static void onInventoryGain(ItemRecord r, int amount) {
        DungeonTracker.onInventoryGain(r, amount);
    }

    /** The client left the dungeon's dimension: ends the dungeon's record. */
    public static void leftDimension() {
        DungeonTracker.leftDimension();
    }

    private DungeonFeature() {}
}
