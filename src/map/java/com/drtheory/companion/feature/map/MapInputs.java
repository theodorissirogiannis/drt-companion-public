package com.drtheory.companion.feature.map;

import com.drtheory.companion.api.v0.InputFailure;
import com.drtheory.companion.api.v0.InputPhase;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.fact.ChestDiscovered;
import com.drtheory.companion.api.v0.fact.ChestOpened;
import com.drtheory.companion.api.v0.fact.ChestRewarded;
import com.drtheory.companion.api.v0.fact.ChestSeen;
import com.drtheory.companion.api.v0.fact.ChestStateChanged;
import com.drtheory.companion.api.v0.fact.MobKilled;
import com.drtheory.companion.api.v0.fact.PlayerDied;
import com.drtheory.companion.core.config.AdvancedMapSettings;
import com.drtheory.companion.core.domain.ChestFinder;
import com.drtheory.companion.feature.map.obs.ChestObserver;
import com.drtheory.companion.feature.map.obs.HotPromotions;
import com.drtheory.companion.feature.map.obs.PondObserver;
import com.drtheory.companion.feature.map.obs.SpawnObserver;
import com.drtheory.companion.feature.map.obs.VaultKeyObserver;
import com.drtheory.companion.platform.input.BlockChanged;
import com.drtheory.companion.platform.input.ChatLine;
import com.drtheory.companion.platform.input.ChunkLoaded;
import com.drtheory.companion.platform.input.ParticleSeen;
import com.drtheory.companion.platform.input.SessionLeft;
import java.util.function.Consumer;

/**
 * The map module's input rows and fact subscribers: the chat observers (ponds, vault keys, conquest waypoints), the hot-zone
 * promotions, the chunk scanner's block and chunk rows, the disconnect saves, and the kill, chest and death facts.
 */
final class MapInputs {

    private MapInputs() {}

    /** The input rows, in the order they ran when the core listed them. */
    static void rows(ModuleContext.Inputs in) {
        // Chat and system lines: the observers look in every state, a conquest line is tracked with capture off.
        in.row(
                ChatLine.class,
                InputPhase.MODIFY,
                "pond",
                "chat:pond",
                InputFailure.PASS,
                observer(PondObserver::onChat));
        in.row(
                ChatLine.class,
                InputPhase.MODIFY,
                "vault-key",
                "chat:vaultKey",
                InputFailure.PASS,
                observer(VaultKeyObserver::onChat));
        in.row(ChatLine.class, InputPhase.MODIFY, "conquest", "chat:conquest", InputFailure.PASS, MapInputs::conquest);
        in.row(ParticleSeen.class, InputPhase.MONITOR, "hot-promotions", "hot-promotions", InputFailure.PASS, p -> {
            HotPromotions.SHARED.onParticle(p.type(), p.x(), p.y(), p.z(), p.count(), p.atMillis());
            return false;
        });
        // A block of the client level changed: the map's chunk queue (the run module's chest tracker follows).
        in.row(
                BlockChanged.class,
                InputPhase.MONITOR,
                "chunk-scanner",
                "ClientLevelMixin.drt$mapBlockChanged",
                InputFailure.PASS,
                b -> {
                    ChunkScanner.onBlockChanged(b.level(), b.pos(), b.oldState(), b.newState());
                    return false;
                });
        // A chunk finished loading: the map scans it and its southern and eastern neighbours.
        in.row(ChunkLoaded.class, InputPhase.MONITOR, "map", "map-chunk", InputFailure.PASS, c -> {
            MapModule.onChunkLoaded(c.level(), c.x(), c.z());
            return false;
        });
        // Leaving the world: the map saves first, then its observers.
        leave(in, "map", MapModule::onDisconnect);
        leave(in, "pond-observer", PondObserver::onDisconnect);
        leave(in, "spawn-observer", SpawnObserver::onDisconnect);
        leave(in, "chest-observer", ChestObserver::saveAll);
        leave(in, "vault-key-observer", VaultKeyObserver::flushAll);
    }

    private static void leave(ModuleContext.Inputs in, String id, Runnable save) {
        in.row(SessionLeft.class, InputPhase.MONITOR, id, "session-left:" + id, InputFailure.PASS, l -> {
            save.run();
            return false;
        });
    }

    /** A map observer: only a chat or system message reaches it, and not one handed on from the action bar. */
    private static java.util.function.Predicate<ChatLine> observer(Consumer<String> observe) {
        return line -> {
            if (("CHAT".equals(line.type()) || "SYSTEM".equals(line.type())) && !line.fromActionBar())
                observe.accept(line.clean());
            return false;
        };
    }

    /** Conquest lines: rift and gateway waypoints, tracked even with capture off. */
    private static boolean conquest(ChatLine line) {
        if (!line.actionBar()) {
            EventWaypoints.onChat(
                    line.clean(),
                    line.hovers(),
                    MapSettings.RIFT_WAYPOINTS.get(),
                    MapSettings.GATEWAY_WAYPOINTS.get(),
                    Waypoints.eventWorld(),
                    System.currentTimeMillis());
        }
        return false;
    }

    /** The fact subscribers; the death waypoint is set before the death module's snapshot (this module registers first). */
    static void facts(ModuleContext.Facts facts) {
        facts.subscribe(
                MobKilled.class,
                "kill-areas",
                f -> kill(
                        f,
                        k -> SpawnObserver.onKill(k.uuid(), k.x(), k.y(), k.z()),
                        k -> VaultKeyObserver.onKill(
                                k.uuid(), k.baseName(), k.tier(), k.bold(), k.x(), k.y(), k.z(), k.othersNearby())));
        facts.subscribe(
                ChestDiscovered.class,
                "chest-discovered",
                f -> ChestObserver.discovered(new ChestFinder.Found(f.x(), f.y(), f.z(), f.block()), f.type()));
        facts.subscribe(ChestOpened.class, "chest-opened", f -> ChestObserver.openedNear(f.x(), f.y(), f.z()));
        facts.subscribe(ChestRewarded.class, "chest-rewarded", f -> ChestObserver.rewardMisc(f.x(), f.y(), f.z()));
        facts.subscribe(ChestSeen.class, "chest-seen", MapInputs::chestSeen);
        facts.subscribe(
                ChestStateChanged.class,
                "chest-state",
                f -> ChestObserver.chestState(f.x(), f.y(), f.z(), f.block(), f.state(), f.ominous()));
        facts.subscribe(
                PlayerDied.class, "death-waypoint", f -> Waypoints.setDeath(f.x(), f.y(), f.z(), f.dimension()));
    }

    /** A scanned chest block is a world sample: "Pause world sampling" keeps it out of the map's chest records. */
    private static void chestSeen(ChestSeen f) {
        if (AdvancedMapSettings.sampling())
            ChestObserver.chestSeen(f.x(), f.y(), f.z(), f.block(), f.state(), f.ominous());
    }

    /** A credited kill counts for the spawn area, then for the vault-key rows; others are ignored. */
    static void kill(MobKilled f, Consumer<MobKilled> spawnArea, Consumer<MobKilled> vaultKeys) {
        if (!f.credited()) return;
        spawnArea.accept(f);
        vaultKeys.accept(f);
    }
}
