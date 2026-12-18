package com.drtheory.companion.core.domain.event;

/** Mob kills, drop announcements, procs and elites. */
public sealed interface DropEvent extends ChatEvent {

    /** "15 portal shards fall from Hoarding Loot Slime." ({@code bold}: the source name is bold, an elite). */
    record PortalShards(long amount, String from, boolean bold) implements DropEvent {}

    /** "X has been killed." (broadcast to everyone nearby). */
    record KilledAnnounce(String name, boolean bold) implements DropEvent {}

    /** "Clumsy Bandit dropped: SHOW" (the item is the line's hover). */
    record DropAnnounced(String mob, boolean mobBold, String label) implements DropEvent {}

    /** A drop deposited in the collection bin because the inventory was full. */
    record CollectionBin(String item) implements DropEvent {}

    /** "Your Item Find resulted in a mythic drop."; {@code booster} is set for a player's Global Loot Buff. */
    record Proc(String source, String result, String booster) implements DropEvent {}

    /** "Your relic modifier converted a weapon drop."; {@code kind} is the perk (weaponConvert, ...). */
    record RelicProc(String kind, String text) implements DropEvent {}

    /** "Screams of the dead call out for X." */
    record EliteCalled(String name) implements DropEvent {}

    /** "X has spawned from Player1 at [x, y, z]." */
    record EliteSpawn(String name, String by, int x, int y, int z) implements DropEvent {}

    /** "You've been ambushed by a loot slime!" */
    record LootSlimeAmbush() implements DropEvent {}

    /** "A Rift Tear has been summoned!" */
    record Summoned(String what) implements DropEvent {}
}
