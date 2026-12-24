package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/**
 * One kill counted by the kill tracker: the mob's base name, tier, whether it is bold (elite), where it died and how
 * many other players were near. {@code credited} is {@code KillCredit.creditsArea(...)}: the kill counts for the spawn
 * area and the vault-key rows.
 */
public record MobKilled(
        String uuid,
        String baseName,
        int tier,
        boolean bold,
        double x,
        double y,
        double z,
        int othersNearby,
        boolean credited)
        implements Fact {
    public static final Id ID = Id.of("capture", "mob_killed");
    public static final int VERSION = 1;

    @Override
    public Id id() {
        return ID;
    }

    @Override
    public int version() {
        return VERSION;
    }
}
