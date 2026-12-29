package com.drtheory.companion.feature.map.obs.live.api;

import com.drtheory.companion.core.domain.worldevent.HotZone;
import com.drtheory.companion.feature.map.obs.live.LivePos;

/**
 * A mob the client tracks right now, as the map sees it. {@code uuid} is the identity (stable while the mob lives,
 * including across leaving range and relogs; the entity id is not). {@code level} is 0 when no "[Lv n]" was readable;
 * {@code hp} is -1 when the nameplate shows none, {@code hpFrac} the share of the bar's cells that are filled.
 * {@code x, y, z} are the position at the scan; {@code pos}
 * (null in tests) gives the interpolated position for a frame ({@link #xAt}); {@code type} is the entity type id ("minecraft:zombie") for its icon, null when unknown. Pure (no Minecraft types).
 */
public record LiveMob(
        String uuid,
        String name,
        String base,
        int level,
        int tier,
        boolean elite,
        int hp,
        float hpFrac,
        double x,
        double y,
        double z,
        LivePos pos,
        String type) {

    public LiveMob(
            String uuid,
            String name,
            String base,
            int level,
            int tier,
            boolean elite,
            int hp,
            float hpFrac,
            double x,
            double y,
            double z) {
        this(uuid, name, base, level, tier, elite, hp, hpFrac, x, y, z, null, null);
    }

    /** The same mob as an ordinary one: a hot zone's event made it elite ({@link HotZone}). */
    public LiveMob asNormal() {
        return elite ? new LiveMob(uuid, name, base, level, tier, false, hp, hpFrac, x, y, z, pos, type) : this;
    }

    /** The position at a frame's partial tick (the scan's when there is no live source). */
    public double xAt(float pt) {
        return pos == null ? x : pos.x(pt);
    }

    public double yAt(float pt) {
        return pos == null ? y : pos.y(pt);
    }

    public double zAt(float pt) {
        return pos == null ? z : pos.z(pt);
    }
}
