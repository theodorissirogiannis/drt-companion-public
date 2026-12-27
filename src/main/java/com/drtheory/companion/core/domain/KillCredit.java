package com.drtheory.companion.core.domain;

/**
 * Which deaths count as the player's kill for a spawn area. A death the tracker could attribute (a melee hit or an arrow of yours within
 * the attribution window) counts. So does a death with nobody else around and close to the player ("solo inferred", the rule the run
 * counters already use): DR's skills and spells deal damage the client never reports as a hit, so without it a mob killed with a skill
 * left its area's Kills at 0. Pure.
 */
public final class KillCredit {

    /** Players within this many blocks of the dead mob make an unattributed death theirs, not yours. */
    public static final double OTHERS_RADIUS = 32;

    /** The dead mob must be within this many blocks of the player for a solo inference. */
    public static final double SOLO_RANGE = 24;

    /** Whether an unattributed death is almost certainly the player's: no other player near it and it is close to the player. */
    public static boolean soloInferred(int othersNearby, double distanceToPlayerSq) {
        return othersNearby == 0 && distanceToPlayerSq <= SOLO_RANGE * SOLO_RANGE;
    }

    /** Whether the death is credited to the mob's spawn area. */
    public static boolean creditsArea(boolean attributed, int othersNearby, double distanceToPlayerSq) {
        return attributed || soloInferred(othersNearby, distanceToPlayerSq);
    }

    private KillCredit() {}
}
