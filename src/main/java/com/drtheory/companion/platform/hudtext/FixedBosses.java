package com.drtheory.companion.platform.hudtext;

/** Which names are fixed bosses of the world the player is in: the map module's boss table, offered as a service (the combat records ask it; absent means none is fixed). */
public interface FixedBosses {

    /** True when {@code name} (colour codes removed, trimmed) is a fixed boss of the current world. */
    boolean isFixed(String name);
}
