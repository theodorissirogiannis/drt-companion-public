package com.drtheory.companion.platform.input;

import net.minecraft.world.entity.Entity;

/**
 * A projectile (arrow, bolt, trident, fireball, snowball …) the server added to the client's world or removed from it. A
 * removed one is still in the world while this is handled, so its last position and the entities around it can be read.
 *
 * @param projectile the entity
 * @param ownerId the shooter's entity id as the spawn packet sent it ({@code -1} when there is none or it is unknown)
 * @param gone {@code false} when it was added, {@code true} when it is being removed
 */
public record ProjectileSeen(Entity projectile, int ownerId, boolean gone) {}
