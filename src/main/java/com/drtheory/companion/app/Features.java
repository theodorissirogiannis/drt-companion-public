package com.drtheory.companion.app;

import com.drtheory.companion.app.menu.GuiWelcome;
import com.drtheory.companion.feature.augment.AugmentModule;
import com.drtheory.companion.feature.death.DeathWatch;
import com.drtheory.companion.feature.debug.DebugLogger;
import com.drtheory.companion.feature.hud.AbilityTimers;
import com.drtheory.companion.feature.hud.BossBars;
import com.drtheory.companion.feature.hud.ChatFeed;
import com.drtheory.companion.feature.hud.CombatLive;
import com.drtheory.companion.feature.hud.CrossbowHud;
import com.drtheory.companion.feature.hud.DpsMeter;
import com.drtheory.companion.feature.hud.DrHudText;
import com.drtheory.companion.feature.hud.DurabilityPop;
import com.drtheory.companion.feature.hud.EffectLog;
import com.drtheory.companion.feature.hud.EnergyHud;
import com.drtheory.companion.feature.hud.EventWatch;
import com.drtheory.companion.feature.hud.GearHud;
import com.drtheory.companion.feature.hud.Hearthstone;
import com.drtheory.companion.feature.hud.MiniQuests;
import com.drtheory.companion.feature.hud.MobHealthHud;
import com.drtheory.companion.feature.hud.PotionHud;
import com.drtheory.companion.feature.map.AdvancedMapSettings;
import com.drtheory.companion.feature.map.EventWaypoints;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapPerf;
import com.drtheory.companion.feature.map.MapPerfLog;
import com.drtheory.companion.feature.map.Waypoints;
import com.drtheory.companion.feature.map.obs.ChestObserver;
import com.drtheory.companion.feature.map.obs.NpcObserver;
import com.drtheory.companion.feature.map.obs.PondObserver;
import com.drtheory.companion.feature.map.obs.RegionLog;
import com.drtheory.companion.feature.map.obs.SpawnObserver;
import com.drtheory.companion.feature.map.obs.VaultKeyObserver;
import com.drtheory.companion.feature.map.view.MoveMap;
import com.drtheory.companion.feature.orbing.OrbingModule;
import com.drtheory.companion.feature.protection.ProtectionModule;
import com.drtheory.companion.feature.refinery.Refinery;
import com.drtheory.companion.feature.run.ChestTracker;
import com.drtheory.companion.feature.run.DryLive;
import com.drtheory.companion.feature.run.InventoryWatcher;
import com.drtheory.companion.feature.run.KillTracker;
import com.drtheory.companion.feature.run.PickupTracker;
import com.drtheory.companion.feature.run.ProcFeedback;
import com.drtheory.companion.feature.run.WorldEvents;
import com.drtheory.companion.feature.shopping.ShopLog;
import com.drtheory.companion.feature.shopping.ShoppingModule;
import com.drtheory.companion.platform.input.EntitySnapshot;
import com.drtheory.companion.platform.input.Inputs;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;

/**
 * The composition root's ordered lists: what starts, in which order ({@link #INIT}) and what runs each client tick
 * ({@link #TICKS}). Plain lists, no registry: the order is the behaviour (several callbacks share Fabric events and
 * state), so a test pins it.
 */
public final class Features {

    /** When a tick entry runs. */
    public enum Gate {
        /** Every tick. */
        NONE,
        /** Unless "Pause world sampling" is on; the switch is read once per tick, before the first gated entry. */
        SAMPLING,
        /** Once every 200 game ticks, while a world is loaded. */
        EVERY_200
    }

    /**
     * One entry of the tick sequence.
     *
     * @param id name shown in the pinned sequence
     * @param gate when it runs
     * @param perf the MapPerf timer it is measured in, or null; consecutive entries with the same timer share one
     *     measurement (the gate is evaluated inside it, so a skipped entry still counts a call)
     */
    public record Tick(String id, Gate gate, MapPerf.Sub perf, Feature feature) {}

    /**
     * One startup entry.
     *
     * @param id name shown in the pinned sequence
     */
    record Init(String id, Runnable run) {}

    /**
     * Startup, in order: what needs Fabric (each {@code init} registers the feature's own callbacks). What does not is
     * in {@link Wiring}.
     */
    static final List<Init> INIT = List.of(
            new Init("session", SessionControl::init),
            new Init("key-actions", KeyActions::register),
            new Init("dr-glyph-table", DrHudText::init),
            new Init("map", MapModule::init),
            new Init("pond-observer", PondObserver::init),
            new Init("spawn-observer", SpawnObserver::init),
            new Init("chest-observer", ChestObserver::init),
            new Init("vault-key-observer", VaultKeyObserver::init),
            new Init("augment", AugmentModule::init),
            new Init("orbing", OrbingModule::init),
            new Init("shopping", ShoppingModule::init),
            new Init("protection", ProtectionModule::init),
            new Init("shop-log-preload", ShopLog::preload));

    /** Game exit: close the debug session (end time into session.json). */
    static final List<Feature> STOP = List.of(
            Feature.stopping(DebugLogger::endSession),
            Feature.stopping(CombatLive::reset),
            Feature.stopping(CombatLive::flush),
            Feature.stopping(DryLive::flush));

    /**
     * Disconnect from a server, in order, after the features' own disconnect callbacks (the map saves first): what a
     * feature remembers of the world it left is forgotten, so the next world starts empty and nothing stale is drawn.
     */
    static final List<Feature> RESET = List.of(
            Feature.resetting(BossBars::reset),
            Feature.resetting(MobHealthHud::reset),
            Feature.resetting(EventWatch::reset),
            Feature.resetting(EventWaypoints::reset),
            Feature.resetting(PickupTracker::reset),
            Feature.resetting(WorldEvents::resetAltar),
            Feature.resetting(DpsMeter::reset),
            Feature.resetting(CombatLive::reset),
            Feature.resetting(ChatFeed::reset),
            Feature.resetting(ProcFeedback::reset),
            Feature.resetting(EffectLog::reset),
            Feature.resetting(GearHud::reset),
            Feature.resetting(MiniQuests::reset),
            Feature.resetting(PotionHud::reset),
            Feature.resetting(Hearthstone::reset),
            Feature.resetting(AbilityTimers::reset),
            Feature.resetting(EnergyHud::reset),
            Feature.resetting(CrossbowHud::reset),
            Feature.resetting(DeathWatch::reset),
            Feature.resetting(DryLive::reset),
            Feature.resetting(MoveMap::reset));

    /** The client tick, in order. */
    public static final List<Tick> TICKS = List.of(
            tick("augment", Gate.NONE, null, AugmentModule::tick),
            tick("augment-once", Gate.NONE, null, AugmentModule::tickOnce),
            tick("orbing", Gate.NONE, null, OrbingModule::tick),
            // The level's entity list, taken once for the six readers below (shopping to the pond observer).
            tick("entities", Gate.NONE, null, Features::entities),
            tick("shopping", Gate.NONE, null, ShoppingModule::tick),
            tick("inventory", Gate.NONE, null, InventoryWatcher::tick),
            tick("kills", Gate.NONE, null, KillTracker::tick),
            // Not paused: it finds the chests near you that tag a run's chest loot (map records are gated inside).
            tick("chest-tracker", Gate.NONE, MapPerf.Sub.CHESTS, ChestTracker::tick),
            tick("debug-logger", Gate.NONE, null, DebugLogger::tick),
            tick("region-log", Gate.SAMPLING, MapPerf.Sub.REGION_LOG, RegionLog::tick),
            tick("map", Gate.NONE, null, MapModule::tick),
            tick("move-map", Gate.NONE, null, MoveMap::tick),
            tick("pond-observer", Gate.SAMPLING, MapPerf.Sub.PONDS, PondObserver::tick),
            tick("spawn-observer", Gate.SAMPLING, MapPerf.Sub.SPAWNS, SpawnObserver::tick),
            tick("chest-observer", Gate.SAMPLING, MapPerf.Sub.OBS_SAVE, ChestObserver::tick),
            tick("npc-observer", Gate.SAMPLING, MapPerf.Sub.OBS_SAVE, NpcObserver::tick),
            tick("vault-key-observer", Gate.SAMPLING, MapPerf.Sub.OBS_SAVE, VaultKeyObserver::tick),
            tick("map-perf-log", Gate.NONE, null, mc -> MapPerfLog.tick()),
            tick("combat", Gate.NONE, null, mc -> CombatLive.tick()),
            tick("event-watch", Gate.NONE, null, EventWatch::tick),
            tick("welcome", Gate.NONE, null, GuiWelcome::tick),
            tick("hearthstone", Gate.NONE, null, mc -> Hearthstone.tick()),
            tick("refinery", Gate.NONE, null, Refinery::tick),
            tick("mini-quests", Gate.NONE, null, MiniQuests::tick),
            tick("durability-pop", Gate.NONE, null, DurabilityPop::tick),
            tick("death-messages", Gate.NONE, null, DeathWatch::tick),
            tick("dry", Gate.NONE, null, mc -> DryLive.tick()),
            tick("waypoints", Gate.NONE, null, Waypoints::tick),
            tick("world-events", Gate.EVERY_200, null, mc -> WorldEvents.tick()),
            tick("key-bindings", Gate.NONE, null, KeyActions::tick),
            tick("auto-save", Gate.NONE, null, mc -> AutoSave.tick()));

    /** For each entry, the exclusive end of the run of consecutive entries that share its timer. */
    private static final int[] GROUP_END = groupEnds();

    private Features() {}

    private static Tick tick(String id, Gate gate, MapPerf.Sub perf, Consumer<Minecraft> body) {
        return new Tick(id, gate, perf, Feature.ticking(body));
    }

    private static void entities(Minecraft mc) {
        Inputs.dispatch(EntitySnapshot.take(mc));
    }

    private static int[] groupEnds() {
        int n = TICKS.size();
        int[] ends = new int[n];
        for (int i = n - 1; i >= 0; i--) {
            MapPerf.Sub perf = TICKS.get(i).perf();
            ends[i] = perf != null && i + 1 < n && TICKS.get(i + 1).perf() == perf ? ends[i + 1] : i + 1;
        }
        return ends;
    }

    /** The exclusive end of the timer group that entry {@code i} belongs to (i + 1 for an untimed entry). */
    static int groupEnd(int i) {
        return GROUP_END[i];
    }

    /** Runs {@link #INIT} in order, then hooks {@link #TICKS} and {@link #STOP} into Fabric. */
    public static void init() {
        for (Init i : INIT) i.run().run();
        ClientLifecycleEvents.CLIENT_STOPPING.register(c -> STOP.forEach(Feature::onStop));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, c) -> RESET.forEach(Feature::reset));
        ClientTickEvents.END_CLIENT_TICK.register(Features::tick);
    }

    /** What the tick loop asks of the outside world; the loop's decisions are tested against a recording one. */
    interface TickEnv {
        /** Whether "Pause world sampling" is off; read at most once per tick, before the first SAMPLING entry. */
        boolean sampling();

        /** Whether the EVERY_200 gate is open (a world is loaded and the game time is a multiple of 200). */
        boolean every200();

        /** Starts a MapPerf measurement. */
        long perfStart();

        /** Ends the measurement of {@code sub} begun at {@code start}. */
        void perfEnd(MapPerf.Sub sub, long start);

        /** Runs one entry. */
        void run(Tick t);
    }

    /** One client tick: every entry in order; an exception ends the tick (as before, nothing catches it here). */
    static void tick(Minecraft mc) {
        run(TICKS, new TickEnv() {
            @Override
            public boolean sampling() {
                return AdvancedMapSettings.sampling();
            }

            @Override
            public boolean every200() {
                return mc.level != null && mc.level.getGameTime() % 200 == 0;
            }

            @Override
            public long perfStart() {
                return MapPerf.start();
            }

            @Override
            public void perfEnd(MapPerf.Sub sub, long start) {
                MapPerf.end(sub, start);
            }

            @Override
            public void run(Tick t) {
                t.feature().tick(mc);
            }
        });
    }

    /** The tick loop: gates, MapPerf start / end around a group of entries sharing a timer, and the entry calls. */
    static void run(List<Tick> ticks, TickEnv env) {
        int sampling = -1; // read on first use: 1 sampling, 0 paused
        long start = 0L;
        for (int i = 0; i < ticks.size(); i++) {
            Tick t = ticks.get(i);
            boolean timed = t.perf() != null && (i == 0 || ticks.get(i - 1).perf() != t.perf());
            if (t.gate() == Gate.SAMPLING && sampling < 0) sampling = env.sampling() ? 1 : 0;
            if (timed) start = env.perfStart();
            boolean open = switch (t.gate()) {
                case NONE -> true;
                case SAMPLING -> sampling == 1;
                case EVERY_200 -> env.every200();
            };
            if (open) env.run(t);
            boolean lastOfGroup = t.perf() != null
                    && (i + 1 == ticks.size() || ticks.get(i + 1).perf() != t.perf());
            if (lastOfGroup) env.perfEnd(t.perf(), start);
        }
    }
}
