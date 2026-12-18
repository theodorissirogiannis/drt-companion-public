package com.drtheory.companion.platform.input;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

/**
 * The client level's raw entity list ({@code entitiesForRendering()}), taken once per client tick at the position of the
 * first reader in the tick order. The list is the level's live view, not a copy, so every reader of the tick sees what
 * a call of its own would have returned; the record only gives them one source. Readers outside a tick, and any call
 * after the level changed, fall back to the level itself.
 *
 * @param level the level the list belongs to, null when no world is loaded
 * @param entities the level's live entity view
 */
public record EntitySnapshot(ClientLevel level, Iterable<Entity> entities) {

    private static volatile EntitySnapshot latest;

    /** The record for the current level; with no world loaded the level is null and the list empty (nothing is kept). */
    public static EntitySnapshot take(Minecraft mc) {
        ClientLevel level = mc.level;
        return level == null
                ? new EntitySnapshot(null, List.of())
                : new EntitySnapshot(level, level.entitiesForRendering());
    }

    /** The handler that makes this the tick's snapshot. */
    public static void keep(EntitySnapshot snapshot) {
        latest = snapshot;
    }

    /** The entities of {@code mc}'s level: this tick's snapshot when it is for that level, else the level's own list. */
    public static Iterable<Entity> of(Minecraft mc) {
        EntitySnapshot s = latest;
        return s != null && s.level != null && s.level == mc.level ? s.entities : mc.level.entitiesForRendering();
    }
}
