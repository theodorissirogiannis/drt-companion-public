package com.drtheory.companion.core.domain.event;

/** Where the player is and what happened to them: zones, regions, shard, alignment, deaths, PvP. */
public sealed interface SessionEvent extends ChatEvent {

    /** "*** SAFE ZONE (COMBAT OFF) ***". */
    record ZoneBanner(String zone, String rule) implements SessionEvent {}

    /** A region-change line; {@code safe} when it names a safe place. */
    record RegionLine(String text, boolean safe) implements SessionEvent {}

    /** "You are on the US-2 shard." */
    record ShardLine(String shard) implements SessionEvent {}

    /** "Al Sahra is an active Hot Zone for 35mins 12s." */
    record HotZone(String zone, String remaining) implements SessionEvent {}

    /** "You approach the stonehenge of X." */
    record EliteArea(String elite) implements SessionEvent {}

    /** "* YOU ARE NOW CHAOTIC *" / "PvP Alignment: Chaotic", upper case. */
    record AlignmentChange(String alignment) implements SessionEvent {}

    /** "You have received the LAWFUL death penalty for dying." */
    record DeathPenalty(String kind) implements SessionEvent {}

    /**
     * "X was slain by Y with W"; whether it concerns the player is decided by the tracker. {@code raw} is the line with its colour codes
     * (the killer's tag, rank and tier colour tell a player from a mob) and {@code weaponLore} the lore of the weapon in the line's hover
     * (without colour codes, empty when the line has none).
     */
    record PvpSlain(String victim, String killer, String weapon, String raw, java.util.List<String> weaponLore)
            implements SessionEvent {

        public PvpSlain(String victim, String killer, String weapon) {
            this(victim, killer, weapon, "", java.util.List.of());
        }
    }

    /** "[Dungeon] X has left the dungeon." as the chat log wants it. */
    record DungeonLeftLine(String player) implements SessionEvent {}
}
