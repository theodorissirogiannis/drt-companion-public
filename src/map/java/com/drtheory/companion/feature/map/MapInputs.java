package com.drtheory.companion.feature.map;

import com.drtheory.companion.api.v0.InputFailure;
import com.drtheory.companion.api.v0.InputPhase;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.fact.MobKilled;
import com.drtheory.companion.api.v0.fact.PlayerDied;
import com.drtheory.companion.feature.map.obs.api.ObsCategory;
import com.drtheory.companion.feature.map.obs.api.ObsCategoryList;
import com.drtheory.companion.feature.map.waypoints.api.Waypoints;
import com.drtheory.companion.platform.input.BlockChanged;
import com.drtheory.companion.platform.input.ChatLine;
import com.drtheory.companion.platform.input.ChunkLoaded;
import com.drtheory.companion.platform.input.ParticleSeen;
import com.drtheory.companion.platform.input.SessionLeft;
import java.util.List;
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
        for (ObsCategory c : ObsCategoryList.all()) {
            ObsCategory.Row row = c.chatRow();
            if (row != null)
                in.row(ChatLine.class, InputPhase.MODIFY, row.id(), row.key(), InputFailure.PASS, observer(c::onChat));
        }
        in.row(ChatLine.class, InputPhase.MODIFY, "conquest", "chat:conquest", InputFailure.PASS, MapInputs::conquest);
        for (ObsCategory c : ObsCategoryList.all()) {
            ObsCategory.Row row = c.particleRow();
            if (row != null)
                in.row(ParticleSeen.class, InputPhase.MONITOR, row.id(), row.key(), InputFailure.PASS, p -> {
                    c.onParticle(p);
                    return false;
                });
        }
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
        for (ObsCategory c : ObsCategoryList.all()) if (c.leaveRow() != null) leave(in, c.leaveRow(), c::onDisconnect);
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
            Waypoints.conquestChat(line.clean(), line.hovers());
        }
        return false;
    }

    /** The fact subscribers; the death waypoint is set before the death module's snapshot (this module registers first). */
    static void facts(ModuleContext.Facts facts) {
        facts.subscribe(MobKilled.class, "kill-areas", f -> kill(f, ObsCategoryList.all()));
        for (ObsCategory c : ObsCategoryList.all()) c.facts(facts);
        facts.subscribe(
                PlayerDied.class, "death-waypoint", f -> Waypoints.setDeath(f.x(), f.y(), f.z(), f.dimension()));
    }

    /** A credited kill reaches the categories in list order (the spawn area, then the vault-key rows); others are ignored. */
    static void kill(MobKilled f, List<ObsCategory> categories) {
        if (!f.credited()) return;
        for (ObsCategory c : categories) c.onKill(f);
    }
}
