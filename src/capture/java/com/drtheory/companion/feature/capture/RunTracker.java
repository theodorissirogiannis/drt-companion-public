package com.drtheory.companion.feature.capture;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.fact.NamedFact;
import com.drtheory.companion.api.v0.fact.PlayerDied;
import com.drtheory.companion.core.chat.parse.ItemRules;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.domain.DrWorlds;
import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.core.domain.RunCounters.Altars;
import com.drtheory.companion.core.domain.RunCounters.AreasVisited;
import com.drtheory.companion.core.domain.RunCounters.Drops;
import com.drtheory.companion.core.domain.RunCounters.Dungeons;
import com.drtheory.companion.core.domain.RunCounters.EliteKills;
import com.drtheory.companion.core.domain.RunCounters.EnchantScrolls;
import com.drtheory.companion.core.domain.RunCounters.Experience;
import com.drtheory.companion.core.domain.RunCounters.FishByName;
import com.drtheory.companion.core.domain.RunCounters.FishCounts;
import com.drtheory.companion.core.domain.RunCounters.Fishing;
import com.drtheory.companion.core.domain.RunCounters.Flags;
import com.drtheory.companion.core.domain.RunCounters.GatewayDrops;
import com.drtheory.companion.core.domain.RunCounters.Gateways;
import com.drtheory.companion.core.domain.RunCounters.GatherSource;
import com.drtheory.companion.core.domain.RunCounters.GearByOrigin;
import com.drtheory.companion.core.domain.RunCounters.GearDropsByTier;
import com.drtheory.companion.core.domain.RunCounters.GearDropsByTierRarity;
import com.drtheory.companion.core.domain.RunCounters.GearDropsByType;
import com.drtheory.companion.core.domain.RunCounters.GemPouches;
import com.drtheory.companion.core.domain.RunCounters.Gems;
import com.drtheory.companion.core.domain.RunCounters.HotZoneElitesCounts;
import com.drtheory.companion.core.domain.RunCounters.ItemsByType;
import com.drtheory.companion.core.domain.RunCounters.KeyFragments;
import com.drtheory.companion.core.domain.RunCounters.Kills;
import com.drtheory.companion.core.domain.RunCounters.LootSlimeKills;
import com.drtheory.companion.core.domain.RunCounters.Materials;
import com.drtheory.companion.core.domain.RunCounters.Mining;
import com.drtheory.companion.core.domain.RunCounters.Misc;
import com.drtheory.companion.core.domain.RunCounters.MythicDrops;
import com.drtheory.companion.core.domain.RunCounters.NamedEliteGear;
import com.drtheory.companion.core.domain.RunCounters.NamedEliteKills;
import com.drtheory.companion.core.domain.RunCounters.Orbs;
import com.drtheory.companion.core.domain.RunCounters.OrbsByTier;
import com.drtheory.companion.core.domain.RunCounters.Ores;
import com.drtheory.companion.core.domain.RunCounters.OresByTier;
import com.drtheory.companion.core.domain.RunCounters.OtherItems;
import com.drtheory.companion.core.domain.RunCounters.Parchments;
import com.drtheory.companion.core.domain.RunCounters.ParchmentsByObjective;
import com.drtheory.companion.core.domain.RunCounters.PortalShards;
import com.drtheory.companion.core.domain.RunCounters.Potions;
import com.drtheory.companion.core.domain.RunCounters.PotionsByForm;
import com.drtheory.companion.core.domain.RunCounters.Procs;
import com.drtheory.companion.core.domain.RunCounters.PureDropsByOrigin;
import com.drtheory.companion.core.domain.RunCounters.PureDropsByTier;
import com.drtheory.companion.core.domain.RunCounters.Pvp;
import com.drtheory.companion.core.domain.RunCounters.RiftFragments;
import com.drtheory.companion.core.domain.RunCounters.Rifts;
import com.drtheory.companion.core.domain.RunCounters.Tablets;
import com.drtheory.companion.core.domain.RunCounters.TabletsByType;
import com.drtheory.companion.core.domain.RunCounters.ZonesEntered;
import com.drtheory.companion.core.domain.run.ConquestResult;
import com.drtheory.companion.core.domain.worldevent.Conquest;
import com.drtheory.companion.core.dry.DryFacts;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.io.JsonlWriter;
import com.drtheory.companion.core.text.Stamp;
import com.drtheory.companion.feature.capture.conquest.api.ConquestEvents;
import com.drtheory.companion.feature.capture.conquest.api.ConquestRunState;
import com.drtheory.companion.feature.capture.drops.api.DropFacts;
import com.drtheory.companion.feature.capture.dungeon.api.DungeonFeature;
import com.drtheory.companion.feature.capture.dungeon.api.DungeonRunNames;
import com.drtheory.companion.feature.capture.dungeon.api.DungeonRunState;
import com.drtheory.companion.feature.capture.model.RunBadges;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.item.DrHints;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.session.Session;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;

/**
 * Farming runs. AUTOMATIC by default (autoRuns): DR prints a zone banner on every zone change
 *   "*** SAFE ZONE (COMBAT OFF) ***" / "*** WILDERNESS ZONE (LAWFUL+) ***" / "*** CHAOTIC ZONE (NEUTRAL+) ***"
 * Leaving a safe zone (any non-safe banner) starts a run; entering a safe zone ends it. Disconnecting /
 * changing shard ends it too. A run with no activity at all (no kill, item, gem or shard) is discarded,
 * so walking along a zone border does not create empty runs. P / Shift+P still start / end manually.
 * Every capture subsystem reports what it saw here; the run keeps counters and is written as one
 * summary row to runs.jsonl when it ends. The in-progress run is mirrored to run_current.json on
 * every autosave, and recovered into runs.jsonl as "unclean_shutdown" if the game dies mid-run.
 *
 * Counted only while a run is active. All raw rows (items/kills/events) still carry the run id, so
 * every count can be recomputed from the raw logs.
 */
public final class RunTracker {

    public static final class Run {
        public final String id;
        public final int number;
        public final long startedAt;
        public final Counters c = new Counters();
        final double startX, startY, startZ;
        public String startReason = "manual";
        public String zone = null;
        /** The modifier lines DR printed when the dungeon was entered ("Dungeon Modifiers:"), those of the latest dungeon entered during this run. */
        public final List<String> dungeonModifiers = new ArrayList<>();
        /** The {@code conquest} object (see {@link ConquestResult}) of a run a conquest started, set when it ends; null for any other run. */
        public String conquest;
        /** The rarest epic-or-better gear dropped in this run ({@link RunBadges#dropOf}), or null. */
        public String rarestDrop;

        Run(String id, int number, long startedAt, double x, double y, double z) {
            this.id = id;
            this.number = number;
            this.startedAt = startedAt;
            this.startX = x;
            this.startY = y;
            this.startZ = z;
            seed(c);
        }

        boolean isEmpty() {
            return conquest == null
                    && c.get(Kills.CAT, Kills.TOTAL) == 0
                    && c.get(Kills.CAT, Kills.SOLO_INFERRED) == 0
                    && c.total(ItemsByType.CAT) == 0
                    && c.get(Gems.CAT, Gems.RECEIVED) == 0
                    && c.get(PortalShards.CAT, PortalShards.TOTAL) == 0;
        }
    }

    // Reference lists (from the DB: profession_exp_resources + food_items) so every type shows,
    // even at 0. fishType NBT values are upper-case species names (HERRING, SHARK seen in capture).
    private static final String[] FISH = {"HERRING", "COD", "SALMON", "TUNA", "SHARK"};
    // fishBuff values: ITEM_FIND, GEM_FIND, SPEED (capture 2: "Raw Herring of Light Agility" = raw + SPEED,
    // so buffs exist on raw fish too).
    private static final String[] FISH_FORMS = {
        "raw",
        "raw/ITEM_FIND",
        "raw/GEM_FIND",
        "raw/SPEED",
        "cooked",
        "cooked/ITEM_FIND",
        "cooked/GEM_FIND",
        "cooked/SPEED"
    };
    // Every fish by in-game name (dungeonrealmstheory.com auxiliary?tab=food&foodCat=Fish == DB food_items).
    // Caught fish are "Raw <name>", cooked ones "Grilled <name>".
    private static final String[] FISH_NAMES = {
        "Herring",
        "Cod",
        "Salmon",
        "Tuna",
        "Shark",
        "Herring of Light Agility",
        "Cod of Normal Agility",
        "Salmon of Lasting Agility",
        "Tuna of Bursting Agility",
        "Shark of Amplifying Agility",
        "Herring of Small Wealth",
        "Cod of Minor Wealth",
        "Salmon of Moderate Wealth",
        "Tuna of Large Wealth",
        "Shark of Tremendous Wealth",
        "Herring of Bad Luck",
        "Cod of Good Luck",
        "Salmon of Great Luck",
        "Tuna of Great Luck",
        "Shark of Insane Luck"
    };
    // Ore names as given by the user; tier comes from each item's NBT (oresByTier), never assumed.
    private static final String[] ORES = {"Coal Ore", "Emerald Ore", "Iron Ore", "Diamond Ore", "Gold Ore"};
    // One tracker per orb type, keyed by the in-game name (an unseen *_ORB type is added under its own name).
    private static final String[] ORBS = {
        "Orb of Alteration", "Orb of Augmentation", "Orb of Chaos", "Orb of Nullification", "Orb of Wisdom", "Relic Orb"
    };

    private static void seed(Counters c) {
        c.seed(Gems.CAT, Gems.RECEIVED);
        c.seed(Gems.CAT, Gems.TAXED_TO_GUILD);
        c.seed(Gems.CAT, Gems.TERRITORY_BONUS);
        c.seed(Gems.CAT, Gems.GEM_FIND_PROCS);
        c.seed(Gems.CAT, Gems.SPENT);
        c.seed(Gems.CAT, Gems.INVENTORY_GAIN);
        for (int t = 1; t <= 5; t++) {
            c.seed(GearDropsByTier.CAT, "T" + t);
            c.seed(PureDropsByTier.CAT, "T" + t);
        }
        for (String f : FISH) for (String form : FISH_FORMS) c.seed(FishCounts.CAT, f + " " + form);
        for (String n : FISH_NAMES) {
            c.seed(FishByName.CAT, "Raw " + n);
            c.seed(FishByName.CAT, "Grilled " + n);
        }
        for (String o : ORES) c.seed(Ores.CAT, o);
        c.seed(Procs.CAT, Procs.MYTHIC);
        c.seed(Dungeons.CAT, Dungeons.UCOMPLETED);
        c.seed(Rifts.CAT, Rifts.JOINED);
        c.seed(Rifts.CAT, Rifts.COMPLETED);
        c.seed(Rifts.CAT, Rifts.EXPIRED);
        c.seed(Gateways.CAT, Gateways.JOINED);
        c.seed(Gateways.CAT, Gateways.COMPLETED);
        c.seed(Gateways.CAT, Gateways.EXPIRED);
        c.seed(Altars.CAT, Altars.STARTED);
        c.seed(Altars.CAT, Altars.SUCCESS);
        c.seed(Altars.CAT, Altars.FAILED);
        c.seed(Altars.CAT, Altars.CANCELLED);
        for (String o : ORBS) c.seed(Orbs.CAT, o);
        c.seed(PortalShards.CAT, PortalShards.TOTAL);
        c.seed(HotZoneElitesCounts.CAT, HotZoneElitesCounts.KILLS);
        c.seed(HotZoneElitesCounts.CAT, HotZoneElitesCounts.SHARDS);
        c.seed(KeyFragments.CAT, KeyFragments.UTOTAL);
        c.seed(RiftFragments.CAT, RiftFragments.UTOTAL);
        c.seed(EliteKills.CAT, EliteKills.UTOTAL);
        c.seed(LootSlimeKills.CAT, LootSlimeKills.UTOTAL);
        // Every named elite gets its own kill counter (0 until killed); normal elites are added as seen.
        for (String name : CompanionConfig.namedElites().keySet()) c.seed(NamedEliteKills.CAT, name);
        c.seed(Mining.CAT, Mining.ORE_MINED);
        c.seed(Mining.CAT, Mining.ORE_SAVED);
        c.seed(Mining.CAT, Mining.FAILED);
        c.seed(Mining.CAT, Mining.XP);
        c.seed(Mining.CAT, Mining.LEVEL_UPS);
        c.seed(Fishing.CAT, Fishing.CATCHES_EXAMINED);
        c.seed(Fishing.CAT, Fishing.CAUGHT_MESSAGES);
        c.seed(Fishing.CAT, Fishing.FISH_CAUGHT);
        c.seed(Fishing.CAT, Fishing.XP);
        c.seed(Fishing.CAT, Fishing.LEVEL_UPS);
        c.seed(Experience.CAT, Experience.TOTAL);
        c.seed(Experience.CAT, Experience.GAINS);
        c.seed(Drops.CAT, Drops.GEAR);
        c.seed(Drops.CAT, Drops.ORBS);
        c.seed(Drops.CAT, Drops.TABLETS);
        c.seed(Drops.CAT, Drops.ENCHANT_SCROLLS);
        c.seed(Drops.CAT, Drops.POTIONS);
        c.seed(Drops.CAT, Drops.KEY_FRAGMENTS);
        c.seed(Kills.CAT, Kills.TOTAL);
        c.seed(Kills.CAT, Kills.ATTRIBUTED);
        c.seed(Kills.CAT, Kills.SOLO_INFERRED);
    }

    private static Run current = null;

    /** The active run, or null. */
    public static Run current() {
        return current;
    }

    /** Replaces the active run (null = none); the run files are not touched. */
    public static void setCurrent(Run run) {
        current = run;
    }

    /** The id of the fact published when a kept run ends; its data are the keys of {@link #runEnded}. */
    public static final Id RUN_ENDED = Id.of("capture", "run_ended");

    private static ModuleContext.Facts facts;

    /** The module's fact publisher (set once when the module registers); null in tests that do not publish. */
    static void facts(ModuleContext.Facts publisher) {
        facts = publisher;
    }

    /** The {@code drtcompanion:capture/run_ended} fact: {@code runId}, {@code dungeon} (the dungeon's name, empty when the run was not a dungeon's), {@code durationMs} and {@code outcome} (the end reason). */
    static NamedFact runEnded(Run r, String reason, long endedAt) {
        String start = r.startReason == null ? "" : r.startReason;
        String dungeon = start.startsWith(DungeonRunState.REASON_PREFIX)
                ? start.substring(DungeonRunState.REASON_PREFIX.length())
                : "";
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("runId", r.id);
        data.put("dungeon", dungeon);
        data.put("durationMs", Math.max(0L, endedAt - r.startedAt));
        data.put("outcome", reason);
        return new NamedFact(RUN_ENDED, 1, data);
    }

    private static int counter = 0;
    private static JsonlWriter runsWriter;
    private static File currentFile;

    public static void init(File baseDir) {
        runsWriter = new JsonlWriter(new File(baseDir, "runs.jsonl"));
        currentFile = new File(baseDir, "run_current.json");
        // A run that was still open when the game died: resume it if you are back within runResumeMinutes
        // (crash / force-close / relog = same run), otherwise close it as unclean_shutdown.
        if (currentFile.exists()) {
            try {
                String row = new String(Files.readAllBytes(currentFile.toPath()), StandardCharsets.UTF_8).trim();
                if (!row.isEmpty()) {
                    JsonObject o = JsonParser.parseString(row).getAsJsonObject();
                    long savedAt = o.get("endedAt").getAsLong();
                    if (System.currentTimeMillis() - savedAt <= RunSettings.RUN_RESUME_MINUTES.get() * 60000L) {
                        pendingResume = o;
                    } else {
                        runsWriter.write(
                                row.replace("\"endReason\":\"in_progress\"", "\"endReason\":\"unclean_shutdown\""));
                        runsWriter.flush();
                        currentFile.delete();
                    }
                }
            } catch (Exception e) {
                AtomicFiles.quarantine(currentFile, e); // kept as run_current.json.bad-<epoch>, not deleted
            }
        }
    }

    private static JsonObject pendingResume = null;

    /** Called on world join: picks the interrupted run back up (same id, number, start and counters). */
    public static void resumePending() {
        JsonObject o = pendingResume;
        pendingResume = null;
        if (o == null || current != null) return;
        try {
            JsonObject start = o.getAsJsonObject("start");
            Run r = new Run(
                    o.get("runId").getAsString(),
                    o.get("runNumber").getAsInt(),
                    o.get("startedAt").getAsLong(),
                    start.get("x").getAsDouble(),
                    start.get("y").getAsDouble(),
                    start.get("z").getAsDouble());
            if (o.has("startReason") && !o.get("startReason").isJsonNull())
                r.startReason = o.get("startReason").getAsString();
            if (o.has("dungeonModifiers") && o.get("dungeonModifiers").isJsonArray())
                for (JsonElement m : o.getAsJsonArray("dungeonModifiers")) r.dungeonModifiers.add(m.getAsString());
            JsonObject cs = o.getAsJsonObject("counters");
            for (Map.Entry<String, JsonElement> cat : cs.entrySet()) {
                for (Map.Entry<String, JsonElement> e :
                        cat.getValue().getAsJsonObject().entrySet()) {
                    r.c.add(cat.getKey(), e.getKey(), e.getValue().getAsLong());
                }
            }
            RunBadges kept = RunBadges.read(o);
            if (kept != null) r.rarestDrop = kept.drop();
            r.c.inc(Misc.CAT, Misc.RESUMED_AFTER_RESTART);
            current = r;
            DUNGEON.resume(
                    r.id, r.startReason, System.currentTimeMillis()); // a dungeon run still ends with its dungeon
            Conquest.Finished lastEnd = Conquest.live().finished();
            CONQUEST.resume(r.id, r.startReason, lastEnd == null ? 0 : lastEnd.seq(), System.currentTimeMillis());
            counter = Math.max(counter, r.number);
            Session.chat("§bRun #" + r.number + " resumed §7(" + r.id + ")");
        } catch (Exception e) {
            if (currentFile != null) currentFile.delete();
        }
    }

    public static void startNew() {
        startNew("manual", null);
    }

    public static void startNew(String reason, String zone) {
        if (current != null) end("new_run");
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        String id = "run-" + Stamp.runId(now);
        boolean hasPlayer = mc != null && mc.player != null;
        double x = hasPlayer ? mc.player.getX() : 0,
                y = hasPlayer ? mc.player.getY() : 0,
                z = hasPlayer ? mc.player.getZ() : 0;
        current = new Run(id, ++counter, now, x, y, z);
        current.startReason = reason;
        current.zone = zone;
        if (zone != null) current.c.inc(ZonesEntered.CAT, zone);
        // Always sent (not affected by the pickup-chat setting).
        Session.chat("§bRun #" + counter + " started §7(" + (reason.startsWith("left_safe_zone") ? "automatic" : reason)
                + ")");
        saveCurrent();
    }

    public static void end(String reason) {
        Run r = current;
        if (r == null) {
            Session.chat("§7No active run. Press P to start one.");
            return;
        }
        current = null;
        boolean save = Session.saving();
        if (r.isEmpty() && !"manual".equals(reason)) {
            if (currentFile != null && save) currentFile.delete();
            counter--;
            if (save) RunStore.rename(r.id, null); // release the number for a discarded automatic run
            Session.chat("§7Run #" + r.number + " discarded (" + reason + ", nothing happened).");
            return;
        }
        String named = activityName(r);
        if (save) {
            if (named != null) RunStore.rename(r.id, named);
            runsWriter.write(summary(r, reason));
            runsWriter.flush();
            if (currentFile != null) currentFile.delete();
        }
        if (facts != null) facts.publish(runEnded(r, reason, System.currentTimeMillis()));
        Session.chat(
                "§bRun #" + r.number + " ended §7(" + formatDuration(System.currentTimeMillis() - r.startedAt) + ", "
                        + r.c.get(Kills.CAT, Kills.TOTAL) + " kills, " + r.c.get(Gems.CAT, Gems.RECEIVED) + " gems, "
                        + r.c.total(GearDropsByTier.CAT) + " gear drops)." + (save ? " Saved to runs.jsonl." : ""));
    }

    /**
     * The name a run the mod started by itself (leaving a safe zone) gets by what it was about ({@link RunActivityNames}), or null when it keeps
     * "Run #n": the setting is off, the run is the player's, a dungeon's or a conquest's, or already has a name.
     */
    static String activityName(Run r) {
        if (!RunSettings.NAME_RUNS.get()
                || r.startReason == null
                || !r.startReason.startsWith(DungeonRunState.REASON_AUTO_PREFIX)) return null;
        if (RunStore.customName(r.id) != null) return null;
        return RunActivityNames.name(
                r.c.get(Kills.CAT, Kills.TOTAL),
                r.c.get(Mining.CAT, Mining.ORE_MINED),
                r.c.get(Fishing.CAT, Fishing.FISH_CAUGHT),
                RunStore.runNames());
    }

    public static String summary(Run r, String reason) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        long ms = now - r.startedAt;
        Json j = Session.baseRow("run_summary")
                .put("runId", r.id)
                .put("runNumber", r.number)
                .put("startedAt", r.startedAt)
                .put("endedAt", now)
                .put("durationMs", ms)
                .put("endReason", reason)
                .put("startReason", r.startReason)
                .put("start", Json.obj().put("x", r.startX).put("y", r.startY).put("z", r.startZ));
        if (mc != null && mc.player != null)
            j.put(
                    "end",
                    Json.obj()
                            .put("x", mc.player.getX())
                            .put("y", mc.player.getY())
                            .put("z", mc.player.getZ()));
        double hours = Math.max(ms, 1) / 3600000.0;
        j.put(
                "perHour",
                Json.obj()
                        .put("kills", round(r.c.get(Kills.CAT, Kills.TOTAL) / hours))
                        .put("gemsReceived", round(r.c.get(Gems.CAT, Gems.RECEIVED) / hours))
                        .put("gearDrops", round(r.c.total(GearDropsByTier.CAT) / hours))
                        .put("portalShards", round(r.c.get(PortalShards.CAT, PortalShards.TOTAL) / hours)));
        if (!r.dungeonModifiers.isEmpty()) j.putStrings("dungeonModifiers", r.dungeonModifiers);
        if (r.conquest != null) j.raw("conquest", r.conquest);
        j.raw(
                "badges",
                RunBadges.from(
                                r.c.get(Misc.CAT, Misc.PLAYER_DEATHS),
                                r.c.get(Pvp.CAT, Pvp.DEATHS),
                                r.c.get(Pvp.CAT, Pvp.KILLS),
                                r.rarestDrop,
                                r.c.get(ItemsByType.CAT, "DUPE_ORB") > 0,
                                r.c.map(GearDropsByTierRarity.CAT).entrySet().stream()
                                        .anyMatch(e ->
                                                e.getValue() > 0 && e.getKey().endsWith(" RARE")))
                        .toJson());
        return j.raw("counters", r.c.toJson()).toString();
    }

    public static void saveCurrent() {
        Run r = current;
        if (r == null || currentFile == null || !Session.saving()) return;
        AtomicFiles.tryWrite(currentFile, summary(r, "in_progress"));
    }

    private static long lastDeath = 0;

    /** Your death (chat death-penalty line; deduped with the health check over 10 s). */
    public static void playerDied(String via) {
        long now = System.currentTimeMillis();
        if (now - lastDeath < 10000L) return;
        lastDeath = now;
        count(Misc.CAT, Misc.PLAYER_DEATHS, 1);
        Minecraft here = Minecraft.getInstance();
        if (here != null && here.player != null && here.level != null)
            Inputs.dispatcher()
                    .publish(new PlayerDied(
                            here.player.getX(),
                            here.player.getY(),
                            here.player.getZ(),
                            here.level.dimension().identifier().toString()));
        if (Session.capturing()) {
            Minecraft mc = Minecraft.getInstance();
            Json j = Session.baseRow("player_death").put("via", via);
            if (mc != null && mc.player != null)
                j.put("x", mc.player.getX()).put("y", mc.player.getY()).put("z", mc.player.getZ());
            Session.eventsWriter().write(j.toString());
        }
    }

    private static String pendingRegion = null;
    private static long lastSafeT = 0;
    private static long pendingRegionT = 0;

    /** A region-change line; it means "left safety" unless a SAFE banner follows within 1.5 s (see tick()). */
    public static void onRegionLine(String text) {
        if (System.currentTimeMillis() - lastSafeT < 1500L) return; // banner came first: this line is the town
        pendingRegion = text;
        pendingRegionT = System.currentTimeMillis();
    }

    /** The run the mod started on entering a dungeon (see {@link DungeonRunState}). */
    private static final DungeonRunState DUNGEON = new DungeonRunState();

    /**
     * "[Dungeon] You have entered X.": starts a run named "X #n" (n continues from the names on disk) unless the setting is off or the player
     * started the active run (that one is kept and is never ended by the dungeon). A run the mod started itself (automatic zone run) that is
     * active is ended first (discarded when empty) so the dungeon always gets its run. Returns whether the entry continues the dungeon's own run.
     */
    public static boolean dungeonEntered(String dungeon) {
        DungeonRunState.Entry e = DUNGEON.entered(
                dungeon, RunSettings.DUNGEON_RUNS.get(), id(), current == null ? null : current.startReason);
        if (e == DungeonRunState.Entry.IGNORE
                && RunSettings.DUNGEON_RUNS.get()
                && current != null
                && dungeon != null
                && !dungeon.isBlank())
            Session.chat("§7Entered " + dungeon + ": keeping your run #" + current.number + " (started by you).");
        if (e == DungeonRunState.Entry.START) {
            startNew(DungeonRunState.REASON_PREFIX + dungeon, null); // (ends an active automatic run as "new_run")
            DUNGEON.started(current.id, dungeon, System.currentTimeMillis());
            if (Session.saving()) RunStore.rename(current.id, DungeonRunNames.next(dungeon, RunStore.runNames()));
        }
        return e == DungeonRunState.Entry.SAME;
    }

    /** The dungeon ended (completed and teleported out, left, or its dimension was left): ends the run the dungeon started, nothing else. */
    public static void dungeonEnded() {
        if (DUNGEON.ended(id())) end("dungeon_ended");
    }

    /** A dungeon was entered: the active run forgets the modifiers of the one before (DR prints the new ones after the entry line). */
    public static void dungeonModifiersCleared() {
        if (current != null) current.dungeonModifiers.clear();
    }

    /** A "Dungeon Modifiers:" line of the dungeon entered: kept in the active run. */
    public static void dungeonModifier(String text) {
        if (current != null) current.dungeonModifiers.add(text);
    }

    /** Whether the run active now was started by the dungeon being tracked. */
    public static boolean dungeonRunActive() {
        return DUNGEON.linked() && DUNGEON.runId().equals(id());
    }

    /** The run the mod started on entering a conquest's world (see {@link ConquestRunState}). */
    private static final ConquestRunState CONQUEST = new ConquestRunState();

    /** Whether the run active now was started by the conquest being followed. */
    public static boolean conquestRunActive() {
        return CONQUEST.linked() && CONQUEST.runId().equals(id());
    }

    /**
     * You are in a conquest's world: starts a run named "<conquest> #n" (n continues from the names on disk) unless the setting is off or a run
     * you started yourself is active (that one is kept). An automatic run active is ended first, as a dungeon's entry does.
     */
    public static void conquestEntered(String conquest) {
        ConquestRunState.Entry e =
                CONQUEST.entered(RunSettings.CONQUEST_RUNS.get(), id(), current == null ? null : current.startReason);
        if (e == ConquestRunState.Entry.IGNORE && RunSettings.CONQUEST_RUNS.get() && current != null)
            Session.chat("§7Entered the " + conquest + " conquest: keeping your run #" + current.number
                    + " (started by you).");
        if (e == ConquestRunState.Entry.START) {
            startNew(ConquestRunState.REASON_PREFIX + conquest, null);
            Conquest.Finished lastEnd = Conquest.live().finished();
            CONQUEST.started(current.id, conquest, lastEnd == null ? 0 : lastEnd.seq(), System.currentTimeMillis());
            if (Session.saving()) RunStore.rename(current.id, DungeonRunNames.next(conquest, RunStore.runNames()));
        } else if (e == ConquestRunState.Entry.IGNORE) {
            CONQUEST.declined();
        }
    }

    /** The conquest ended: the run it started gets the guild board (the final one when DR printed it) and ends. */
    public static void conquestFinished(Conquest.Finished f) {
        boolean mine = CONQUEST.ended(id());
        if (mine)
            current.conquest = ConquestResult.toJson(
                    f.name(), f.near(), f.location(), ConquestEvents.myGuild(), f.finalBoard(), f.board());
        if (mine) end("conquest_ended");
    }

    /** The player has been out of the conquest's world for good: the run ends with the last board seen. */
    public static void conquestLeft() {
        Conquest.State st = Conquest.live().state(System.currentTimeMillis());
        String name = CONQUEST.name();
        boolean mine = CONQUEST.ended(id());
        if (!mine) return;
        if (st != null && st.name() != null && st.name().equalsIgnoreCase(name))
            current.conquest = ConquestResult.toJson(
                    st.name(), st.near(), Conquest.live().location(), ConquestEvents.myGuild(), false, st.board());
        end("left_conquest");
    }

    /** Called every client tick (from InventoryWatcher). */
    public static void tick() {
        if (DUNGEON.linked()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null
                    && mc.level != null
                    && DUNGEON.dimension(
                            DrWorlds.isDungeonDimension(
                                    mc.level.dimension().identifier().toString()),
                            System.currentTimeMillis()))
                DungeonFeature
                        .leftDimension(); // (chat may name the dungeon before the dimension changes, hence "seen" / the
            // timeout)
        }
        ConquestEvents.tick(CONQUEST);
        if (pendingRegion != null && System.currentTimeMillis() - pendingRegionT > 1500L) {
            String r = pendingRegion;
            pendingRegion = null;
            if (currentZone == null || "SAFE".equals(currentZone)) currentZone = "WILD";
            if (RunSettings.AUTO_RUNS.get() && current == null) startNew("left_safe_zone:" + r, null);
        }
    }

    /** A DR zone banner was seen. SAFE ends the run; any other zone starts one (or is recorded in it). */
    /** Last known zone for the HUD (SAFE / WILDERNESS / CHAOTIC / region name). */
    private static String currentZone = null;
    /** Last area title shown on screen ("Harrison's Field", "Cyrene", "Stronghold of Cyrene", "Dead Peaks"...). */
    private static String currentArea = null;

    /** The last area title shown on screen, or null. */
    public static String currentArea() {
        return currentArea;
    }

    /** An area-name title popup (plain white TITLE). */
    public static void onArea(String area) {
        if (area.equals(currentArea)) return;
        currentArea = area;
        count(AreasVisited.CAT, area, 1);
    }

    public static void onZone(String zone) {
        if (zone.equals("WAR")) zone = "WARZONE"; // "*** WAR ZONE (CHAOTIC+) ***"
        currentZone = zone;
        if (!RunSettings.AUTO_RUNS.get()) {
            if (current != null) current.c.inc(ZonesEntered.CAT, zone);
            return;
        }
        if (zone.equals("SAFE") && conquestRunActive()) return; // DR prints it as you enter the conquest's world
        if (zone.equals("SAFE")) {
            pendingRegion = null; // the region line that came with this banner was a town
            lastSafeT = System.currentTimeMillis();
            if (current != null) end("entered_safe_zone");
        } else if (current == null) {
            startNew("left_safe_zone:" + zone, zone);
        } else {
            current.c.inc(ZonesEntered.CAT, zone);
            current.zone = zone;
        }
    }

    public static String id() {
        return current == null ? null : current.id;
    }

    // ------------------------------------------------------------------ feeds

    private static Counters c() {
        return current == null ? null : current.c;
    }

    /** The player kills of the current run so far (0 when no run is active). */
    public static int runKills() {
        Counters c = c();
        return c == null ? 0 : (int) c.get(Pvp.CAT, Pvp.KILLS);
    }

    /** Tells the dry tally about a gear item that reached your inventory: whether its origin names you, and what the item is. */
    private static void announceGear(ItemRecord r) {
        String[] origin = DrHints.originCategoryAndPlayer(r.str(DrTags.ORIGIN));
        Minecraft mc = Minecraft.getInstance();
        String me = mc != null && mc.player != null ? mc.player.getName().getString() : null;
        Inputs.dispatcher()
                .publish(new DryFacts.GearDrop(
                        System.currentTimeMillis(),
                        me != null && me.equals(origin[1]),
                        origin[0],
                        r.tier,
                        r.effectiveRarity(),
                        r.str(DrTags.CUSTOM_SET),
                        r.cleanName()));
    }

    public static void count(String category, String key, long n) {
        Counters c = c();
        if (c != null) c.add(category, key, n);
    }

    /**
     * An item was gathered (dupe item acquired, or `amount` more of a stackable).
     * Classified by DR's root NBT "type" key.
     */
    public static void gathered(ItemRecord r, int amount, String source) {
        Counters c = c();
        if (c == null || r.drType == null) return;
        String t = r.drType;
        // Not loot: re-given / bought / account items (capture 6: King's Mule counted 4x on re-summon).
        if (CompanionConfig.isNonLoot(t)) return;
        ItemKind itemKind = ItemRules.kind(t);
        // Gem notes are bank paper, not loot.
        if (itemKind == ItemKind.GEM_NOTE) return;
        String tier = "T" + r.tier;
        c.add(ItemsByType.CAT, t, amount);
        String kind = dropKind(itemKind, t);
        if (kind != null) c.add(Drops.CAT, kind, amount);
        if (itemKind == ItemKind.GEAR) {
            DropFacts.writeDrop(r);
            announceGear(r);
            current.rarestDrop = RunBadges.rarer(current.rarestDrop, RunBadges.dropOf(r.effectiveRarity()));
            c.add(GearDropsByTier.CAT, tier, amount);
            String rarity = r.effectiveRarity();
            c.add(GearDropsByTierRarity.CAT, tier + " " + rarity, amount);
            if (ItemRules.isMythic(rarity)) c.add(MythicDrops.CAT, tier + " " + rarity, amount);
            c.add(GearDropsByType.CAT, t + " " + tier, amount);
            String[] origin = DrHints.originCategoryAndPlayer(r.str(DrTags.ORIGIN));
            c.add(GearByOrigin.CAT, origin[0], amount);
            String me = playerName();
            // "Pure" drop: generated for YOU by a mob — "Monster Drop" (normal mobs) or "Reward" (elite /
            // special mobs: capture 2 showed Adra's Cloak from a bold special mob as "Reward (Player1) (ts)").
            boolean mine = me != null && me.equals(origin[1]);
            if (mine && ItemRules.isMobDrop(origin[0])) {
                c.add(PureDropsByTier.CAT, tier, amount);
                c.add(PureDropsByOrigin.CAT, origin[0] + " " + tier, amount);
            }
            if (r.str("itemId") != null) c.add(NamedEliteGear.CAT, r.str("itemId") + " " + tier, amount);
            if (r.num("duplicated", 0) > 0) c.add(Flags.CAT, Flags.DUPLICATED, amount);
        } else if (itemKind == ItemKind.ORB) {
            c.add(Orbs.CAT, r.cleanName(), amount);
            c.add(OrbsByTier.CAT, r.cleanName() + " " + tier, amount);
        } else if (itemKind == ItemKind.GEM) {
            c.add(Gems.CAT, Gems.INVENTORY_GAIN, amount);
        } else if (itemKind == ItemKind.ORE) {
            c.add(Ores.CAT, r.cleanName(), amount);
            c.add(Mining.CAT, Mining.ORE_MINED, amount);
            c.add(OresByTier.CAT, tier + " " + r.cleanName(), amount);
        } else if (itemKind == ItemKind.FISH) {
            String species = r.str("fishType");
            String form = r.num("cooked", 0) > 0 ? "cooked" : "raw";
            String buff = r.str("fishBuff");
            c.add(FishCounts.CAT, species + " " + form + (buff != null ? "/" + buff : ""), amount);
            c.add(FishByName.CAT, r.cleanName(), amount);
            c.add(Fishing.CAT, Fishing.FISH_CAUGHT, amount);
        } else if (itemKind == ItemKind.TABLET) {
            // Keyed by the in-game name ("Fated Tablet: Height of Mediocrity" -> "Height of Mediocrity"); the internal
            // tabletType (UNCOMMON_ENCHANTED_GEAR) is kept separately.
            c.add(Tablets.CAT, r.cleanName().replaceFirst("^Fated Tablet: ", "") + " " + tier, amount);
            c.add(TabletsByType.CAT, r.str("tabletType") + " " + tier, amount);
        } else if (itemKind == ItemKind.ENCHANT_SCROLL) {
            // Enchant scrolls (SCROLL_ARMOR / SCROLL_WEAPON): "Scroll: Enchant Stone Weapon" etc.
            c.add(EnchantScrolls.CAT, r.cleanName() + " " + tier, amount);
        } else if (itemKind == ItemKind.POTION) {
            String form = ItemRules.potionForm(r.itemId);
            c.add(Potions.CAT, tier + " " + r.cleanName() + " (" + form + ")", amount);
            c.add(PotionsByForm.CAT, form, amount);
        } else if (itemKind == ItemKind.GEM_POUCH) {
            c.add(
                    GemPouches.CAT,
                    r.cleanName().replaceAll("\\s*\\d+g$", ""),
                    amount); // "Small Gem Pouch 0g" -> fill level stripped
        } else if (itemKind == ItemKind.KEY_FRAGMENT) {
            c.add(KeyFragments.CAT, r.str("keyType"), amount);
            c.add(KeyFragments.CAT, KeyFragments.UTOTAL, amount);
        } else if (itemKind == ItemKind.RIFT_FRAGMENT) {
            c.add(RiftFragments.CAT, tier, amount);
            c.add(RiftFragments.CAT, RiftFragments.UTOTAL, amount);
        } else if (itemKind == ItemKind.CLUE_SCROLL) {
            // "Tattered Parchment": mob drop ("Monster Drop", translated by Isaam the trainer) or spear catch
            // ("Fishing", translated by the fisherman); its task is dr:objective (SALVAGE, KILL_ELITE_MONSTER,
            // FISHING_DOUBLE_FIND …) with dr:goal steps.
            String origin = r.str(DrTags.ORIGIN);
            String from = ItemRules.originIsFishing(origin) ? Parchments.FISHING : Parchments.PVE;
            c.add(Parchments.CAT, from, amount);
            c.add(Parchments.CAT, Parchments.UTOTAL, amount);
            c.add(
                    ParchmentsByObjective.CAT,
                    pretty(r.str(DrTags.OBJECTIVE)) + " x" + r.num(DrTags.GOAL, 0) + " " + tier + " (" + from + ")",
                    amount);
        } else if (itemKind == ItemKind.SCRAP) {
            c.add(Materials.CAT, tier + " " + r.cleanName(), amount);
        } else {
            c.add(OtherItems.CAT, t + " " + r.cleanName(), amount);
        }
        c.add(GatherSource.CAT, source, amount);
        // Given server-side right after a gateway you were in ended: the gateway's end drops (not mob drops inside).
        if ("server".equals(source) && ConquestEvents.gatewayRewardWindow())
            c.add(GatewayDrops.CAT, tier + " " + r.cleanName(), amount);
    }

    private static String playerName() {
        Minecraft mc = Minecraft.getInstance();
        return (mc != null && mc.player != null) ? mc.player.getName().getString() : null;
    }

    /** "KILL_ELITE_MONSTER" → "Kill Elite Monster". */
    private static String pretty(String s) {
        if (s == null) return "?";
        StringBuilder b = new StringBuilder();
        for (String w : s.toLowerCase(Locale.ROOT).split("_")) {
            if (w.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return b.toString();
    }

    /**
     * Coarse drop kind for the "drops" summary (null = not a drop, e.g. gems which have their own counter).
     *
     * @param t the {@code dr:type}, the kind of an item with no kind of its own
     */
    static String dropKind(ItemKind kind, String t) {
        return switch (kind) {
            case GEAR -> Drops.GEAR;
            case ORB -> Drops.ORBS;
            case TABLET -> Drops.TABLETS;
            case ENCHANT_SCROLL -> Drops.ENCHANT_SCROLLS;
            case POTION -> Drops.POTIONS;
            case GEM_POUCH -> Drops.GEM_POUCHES;
            case KEY_FRAGMENT -> Drops.KEY_FRAGMENTS;
            case RIFT_FRAGMENT -> Drops.RIFT_FRAGMENTS;
            case ORE -> Drops.ORE;
            case FISH -> Drops.FISH;
            case CLUE_SCROLL -> Drops.PARCHMENTS;
            case GEM, GEM_NOTE -> null;
            default -> t.toLowerCase(Locale.ROOT);
        };
    }

    private static double round(double v) {
        return Math.round(v * 10) / 10.0;
    }

    public static String formatDuration(long ms) {
        long s = ms / 1000;
        return String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
    }

    private RunTracker() {}
}
