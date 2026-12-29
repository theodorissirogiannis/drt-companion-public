package com.drtheory.companion.feature.map.obs.api;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.api.v0.fact.MobKilled;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.platform.input.ParticleSeen;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

/**
 * One observation category's part of the map's lifecycle: the pack files it owns, what it starts, ticks, saves before an
 * export, flushes and forgets on disconnect, and the chat, kill and particle input it reads. The map holds the ordered
 * list ({@link ObsCategoryList}) and calls every category; a category's stores and observers stay inside its feature.
 * Every method has a no-op default, so a category implements only what it does.
 * <p>
 * The pairing of the drawing half is {@link MapLayer}: a feature that draws and observes has one of each.
 */
public interface ObsCategory {

    /** A client tick entry: {@code body} gets the client every {@code order}-ranked tick the {@code gate} opens. */
    record Tick(String name, int order, TickGate gate, String perfKey, Consumer<Minecraft> body) {}

    /** An input row's id and the key it reports under. */
    record Row(String id, String key) {}

    /** The pack files this category reads ({@code chests.json}), each with the version history it is read through. */
    default Map<String, Schema> packFiles() {
        return Map.of();
    }

    /** Starts the category with the module (stop hooks); called once while the module registers. */
    default void init(ModuleContext ctx) {}

    /** The facts this category subscribes to. */
    default void facts(ModuleContext.Facts facts) {}

    /** The client ticks, in registration order. */
    default List<Tick> ticks() {
        return List.of();
    }

    /** Writes what the session flush hook asks for (the quiet moment before the game closes). */
    default void flush() {}

    /** Makes the files of {@code world} current (before a capture or an export copies the folder). */
    default void saveNow(String world) {}

    /** The id of the disconnect row that calls {@link #onDisconnect()}, or null: none. */
    default String leaveRow() {
        return null;
    }

    /** Saves or forgets the world on disconnect. */
    default void onDisconnect() {}

    /** The chat row that calls {@link #onChat}, or null: none. */
    default Row chatRow() {
        return null;
    }

    /** A chat or system line (not one handed on from the action bar), without formatting. */
    default void onChat(String clean) {}

    /** A kill credited to the player. */
    default void onKill(MobKilled kill) {}

    /** The particle row that calls {@link #onParticle}, or null: none. */
    default Row particleRow() {
        return null;
    }

    /** A particle the client saw. */
    default void onParticle(ParticleSeen p) {}
}
