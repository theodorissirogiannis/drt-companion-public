package com.drtheory.companion.feature.capture;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.SettingsEntry;
import com.drtheory.companion.api.v0.SettingsPage;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.dry.DrySwitch;
import com.drtheory.companion.feature.capture.dashboard.api.Dashboard;
import java.util.ArrayList;
import java.util.List;

/** The run module's settings: section {@code run} of drtcompanion.json (the upgrade step {@code drtcompanion:core/settings-modules} copies the 3.1.x values). */
public final class RunSettings {

    /** After joining / respawning / changing world, items that appear within this many ticks are the server re-sending the existing inventory, not drops. They are logged as "baseline". */
    public static final Setting<Integer> BASELINE_GRACE_TICKS = Setting.integer("capture", "baselineGraceTicks", 60);

    /** A pickup packet is matched to an inventory change at most this many ticks later. */
    public static final Setting<Integer> PICKUP_MATCH_TICKS = Setting.integer("capture", "pickupMatchTicks", 60);

    /** Log count increases of items with no dupe id (gems, orbs, scrolls, food...). */
    public static final Setting<Boolean> LOG_STACKABLES = Setting.bool("capture", "logStackables", true);

    /** Write a row to upgrades.jsonl for each enchant scroll and Orb of Chaos result seen on an item (the +4 to +8 and chaos odds). */
    public static final Setting<Boolean> TRACK_UPGRADES = Setting.bool("capture", "trackUpgrades", true);

    /** Log a light "removed" row when a dupe-tracked item leaves the inventory. */
    public static final Setting<Boolean> LOG_REMOVALS = Setting.bool("capture", "logRemovals", true);

    /**
     * What the run module records of the kills the core's kill watch sees: the death rows in kills.jsonl (the drop-rate denominator) and the run's kill
     * counters. The watch itself, the on-kill buff rows and Death Rites do not depend on it.
     */
    public static final Setting<Boolean> TRACK_KILLS = Setting.bool("capture", "trackKills", true);

    /** Seconds after your last hit during which an entity's death still counts as your kill. */
    public static final Setting<Integer> KILL_TRACK_SECONDS = Setting.integer("capture", "killTrackSeconds", 20);

    /** Chat lines received in the last N seconds are attached to each acquisition as context. */
    public static final Setting<Integer> CHAT_CONTEXT_SECONDS = Setting.integer("capture", "chatContextSeconds", 5);

    public static final Setting<Integer> CHAT_CONTEXT_MAX_LINES = Setting.integer("capture", "chatContextMaxLines", 6);

    /** Write every SYSTEM / CHAT line (not the action bar) to chat.jsonl, for discovering new message patterns. */
    public static final Setting<Boolean> LOG_CHAT = Setting.bool("capture", "logChat", true);

    /** Print a one-line chat confirmation for every captured acquisition (handy while testing). */
    public static final Setting<Boolean> CHAT_ON_ACQUIRE = Setting.bool("capture", "chatOnAcquire", true);

    /** HUD corner: TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT. */
    public static final Setting<String> HUD_CORNER = Setting.string("capture", "hudCorner", "TOP_RIGHT");

    /** HUD scale (0.5 - 2.0) relative to the GUI scale. */
    public static final Setting<Float> HUD_SCALE = Setting.decimal("capture", "hudScale", 1.0F);

    /** Start / end runs from DR's zone banners (leave safe zone = start, enter safe zone = end). */
    public static final Setting<Boolean> AUTO_RUNS = Setting.bool("capture", "autoRuns", true);

    /** Start a run named after the dungeon when you enter one (and no run is active); it ends with the dungeon. */
    public static final Setting<Boolean> DUNGEON_RUNS = Setting.bool("capture", "dungeonRuns", true);

    /** Start a run named after the conquest when you enter its world (and no run of yours is active); it ends with the conquest. */
    public static final Setting<Boolean> CONQUEST_RUNS = Setting.bool("capture", "conquestRuns", true);

    /** Name a run the mod started by what it was mostly about when it ends ("Farming #3", "Mining & Farming #1"). */
    public static final Setting<Boolean> NAME_RUNS = Setting.bool("capture", "nameRuns", true);

    /** Region lines containing any of these words are SAFE places that show only a popup, not a chat banner (Trollsbane / Lazy Skeleton Tavern, capture 6). Comma-separated, case-insensitive. */
    public static final Setting<String> SAFE_REGION_KEYWORDS =
            Setting.string("capture", "safeRegionKeywords", "Tavern");

    /** An interrupted run (crash, force-close, relog, shard change) is resumed if you are back within this. */
    public static final Setting<Integer> RUN_RESUME_MINUTES = Setting.integer("capture", "runResumeMinutes", 10);

    /** Items picked up within this many blocks of a normal chest opened in the last 60 s count as chest loot. */
    public static final Setting<Integer> CHEST_LOOT_RADIUS = Setting.integer("capture", "chestLootRadius", 4);

    /** A dupe item whose origin timestamp is older than this is an old item picked back up, not a new drop. Real drops in capture 2 were 0.5-5 s old at pickup. */
    public static final Setting<Integer> FRESH_DROP_MAX_AGE_SECONDS =
            Setting.integer("capture", "freshDropMaxAgeSeconds", 300);

    /** The Dry tab's switch ({@link DrySwitch#TRACKER}, section {@code dry}): registered here, read by the Dry module. */
    public static final Setting<Boolean> DRY_TRACKER = DrySwitch.TRACKER;

    /** The module's settings, for the host to register. */
    public static Setting<?>[] all() {
        Setting<?>[] own = {
            BASELINE_GRACE_TICKS,
            PICKUP_MATCH_TICKS,
            LOG_STACKABLES,
            LOG_REMOVALS,
            TRACK_UPGRADES,
            TRACK_KILLS,
            KILL_TRACK_SECONDS,
            CHAT_CONTEXT_SECONDS,
            CHAT_CONTEXT_MAX_LINES,
            LOG_CHAT,
            CHAT_ON_ACQUIRE,
            DRY_TRACKER,
            HUD_CORNER,
            HUD_SCALE,
            AUTO_RUNS,
            DUNGEON_RUNS,
            CONQUEST_RUNS,
            NAME_RUNS,
            SAFE_REGION_KEYWORDS,
            RUN_RESUME_MINUTES,
            CHEST_LOOT_RADIUS,
            FRESH_DROP_MAX_AGE_SECONDS
        };
        Setting<?>[] dashboard = Dashboard.settings();
        Setting<?>[] out = java.util.Arrays.copyOf(own, own.length + dashboard.length);
        System.arraycopy(dashboard, 0, out, own.length, dashboard.length);
        return out;
    }

    /** The module's page of the Settings screen. */
    static SettingsPage page() {
        return SettingsPage.tab(CaptureDrtModule.ID, CaptureDrtModule.ID, null, "modules", 0, entries());
    }

    private static List<SettingsEntry> entries() {
        List<SettingsEntry> out = new ArrayList<>(List.of(
                new SettingsEntry.Header("runs"),
                new SettingsEntry.Toggle("saveToDisk", Settings.SAVE_TO_DISK),
                new SettingsEntry.Toggle("autoRuns", AUTO_RUNS),
                new SettingsEntry.Toggle("dungeonRuns", DUNGEON_RUNS),
                new SettingsEntry.Toggle("conquestRuns", CONQUEST_RUNS),
                new SettingsEntry.Toggle("nameRuns", NAME_RUNS),
                new SettingsEntry.Header("pickups"),
                new SettingsEntry.Toggle("chatPickup", CHAT_ON_ACQUIRE)));
        out.addAll(Dashboard.pageRows());
        return out;
    }

    /** Registers the settings and the page with the host. */
    public static void register(ModuleContext ctx) {
        ctx.settings().register(all());
        ctx.settings().page(page());
    }

    private RunSettings() {}
}
