package com.drtheory.companion.feature.map.obs.live;

/**
 * Where a tracked entity is drawn at a frame's partial tick: interpolated between its last two ticks, the same position
 * the game renders it at (and the minimap's centre uses for you), so an icon glides with the ground instead of jumping
 * every 200 ms snapshot. Pure interface; {@code LiveEntities} backs it with the entity.
 */
public interface LivePos {
    double x(float partialTick);

    double y(float partialTick);

    double z(float partialTick);
}
