package com.drtheory.companion.core.domain;

import java.util.Set;

/** The mobs a rift or an infernal gateway spawns, which the map does not record as spawns. Pure. */
public final class EventMobs {

    /**
     * The full names only a rift or an infernal gateway spawns, which the map does not record: the lurkers and demons (endermen), the Rift
     * Minions and Titans, and the gateway's Infernal Imps and Witches (in recorded scans every one of them sits on an event spot, at
     * the event's level).
     */
    public static final Set<String> EVENT_MOBS =
            Set.of("Rift Lurker", "Infernal Demon", "Rift Minion", "Rift Titan", "Infernal Imp", "Infernal Witch");

    /**
     * The full names a gateway also spawns but a region has too (Infernal Daemons are the Daemon regions' mobs, Infernal Skeletons the
     * Demonic ones'): not recorded while an {@link #EVENT_MOBS} mob stands within {@value #PACK_RADIUS} blocks.
     */
    public static final Set<String> EVENT_PACK = Set.of("Infernal Daemon", "Infernal Skeleton");

    /** How near (blocks, on the ground plane) an event mob must be for an {@link #EVENT_PACK} mob to count as the event's. */
    public static final double PACK_RADIUS = 40;

    private EventMobs() {}
}
