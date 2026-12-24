package com.drtheory.companion.platform.hudtext;

/** Where the player is, as a service the host provides (the event module's hot-zone debug row asks for it). */
@FunctionalInterface
public interface PlayerArea {

    /** The boss-bar area the player stands in, "" when unknown. */
    String current();
}
