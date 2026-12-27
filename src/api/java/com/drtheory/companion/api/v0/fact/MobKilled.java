package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/**
 * One kill seen by the kill watch: the mob's base name, tier, whether it is bold (elite), where it died, how many
 * other players were near and whose kill it is. Published whenever kills are watched, with the run module off too.
 * {@code attribution} says how the kill was credited; {@code credited} is the same answer as a flag (the kill counts for
 * the spawn area and the vault-key rows) and equals {@link #mine()}.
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
        boolean credited,
        Attribution attribution)
        implements Fact {
    public static final Id ID = Id.of("capture", "mob_killed");
    public static final int VERSION = 2;

    /** How a kill was credited. */
    public enum Attribution {
        /** You hit it (melee, or a crossbow shot) within the kill window. */
        HIT,
        /** Nobody hit it that the client saw, but no other player was near it and it died close to you. */
        SOLO_INFERRED,
        /** It died near you without your hit while other players were near it: most likely a party member's kill. */
        NEARBY
    }

    /** A kill whose attribution is not known: a credited one counts as a hit. */
    public MobKilled(
            String uuid,
            String baseName,
            int tier,
            boolean bold,
            double x,
            double y,
            double z,
            int othersNearby,
            boolean credited) {
        this(
                uuid,
                baseName,
                tier,
                bold,
                x,
                y,
                z,
                othersNearby,
                credited,
                credited ? Attribution.HIT : Attribution.NEARBY);
    }

    /** Whether the kill is yours: you hit it, or it is inferred to be yours. */
    public boolean mine() {
        return attribution == Attribution.HIT || attribution == Attribution.SOLO_INFERRED;
    }

    @Override
    public Id id() {
        return ID;
    }

    @Override
    public int version() {
        return VERSION;
    }
}
