package com.drtheory.companion.feature.map.obs.chests.api;

import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.feature.map.obs.api.Bounds;
import com.drtheory.companion.feature.map.obs.chests.ChestSet;
import com.drtheory.companion.feature.map.obs.chests.ChestTiers;

/**
 * One Dungeon Realms loot chest of a map world, keyed by its block position. {@code type} is {@code food},
 * {@code normal} or {@code elite} (the particle above it, see {@code ChestTracker}); {@code tier} is derived from the nearby spawn areas ({@link ChestTiers}), 0 when not derivable.
 * {@code timesOpened} / {@code lastOpened}: the block disappeared (a key opened it). Pure (no Minecraft types).
 */
public final class Chest {

    public final int x, y, z;
    public String type;
    public int tier;
    /** The wiki rule's tier (nearest sub-region centre, Andalucia only), the fallback of {@link ChestTiers} where no spawn area is near; 0 when unknown. */
    public int wikiTier;

    public long firstSeen, lastSeen, lastOpened;
    public int timesOpened;
    /** The vault block's state ({@code inactive}, {@code active}, {@code unlocking}, {@code ejecting}) when last read, null when unknown (legacy dispensers). */
    public String state;
    /** The block id found under the particle ({@code minecraft:vault}, {@code minecraft:dispenser} ...), "none" when there was none (the chest is at the particle's floor position), null when unknown. */
    public String block;
    /** Whether the vault is an ominous one (ominous vault block state). */
    public boolean ominous;
    /**
     * An ordinary trial-chamber spawner or vault, not a DR loot chest: its state is not {@code inactive} (a live vanilla spawner), or the
     * player stood within {@link ChestSet#PLAIN_RANGE} blocks of it for {@link ChestSet#PLAIN_MS} ms in all and no typed particle was ever
     * seen. Never drawn and never pending; a typed particle later clears it.
     */
    public boolean plain;
    /** How long (ms, in total) the player has been within range of this untyped chest with its chunk loaded; settles {@link #plain}. */
    public long nearMs;

    public Chest(int x, int y, int z, String type, int tier, long now) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.type = type;
        this.tier = tier;
        this.firstSeen = this.lastSeen = now;
    }

    /** Whether the chest is drawn on that map layer: always on the surface, on a band that holds its height, never on caves. */
    public boolean visibleOn(String layer) {
        return Bounds.showsHeights(layer, y, y);
    }

    /** As {@link #visibleOn(String)}, but a world that {@link MapLayers#showsEverywhere shows everything on every layer} (Avalon City) does. */
    public boolean visibleOn(String world, String layer) {
        return MapLayers.showsEverywhere(world) || visibleOn(layer);
    }
}
