package com.drtheory.companion.core.domain.event;

/** The lines of a dungeon run, from "You have entered" to "has left the dungeon". */
public sealed interface DungeonEvent extends DomainEvent {

    record DungeonEntered(String name) implements DungeonEvent {}

    /** ">> 'Boss' has been slain by ...": whose it was is known once the Group line follows. */
    record BossAnnounced(String boss) implements DungeonEvent {}

    record GroupLine(String group) implements DungeonEvent {}

    /** The mount became portal shards (the player already had it). */
    record MountShards(long shards) implements DungeonEvent {}

    /** "Their party found X, a rare dungeon mount!" */
    record MountFound(String mount) implements DungeonEvent {}

    /** "Dungeon Modifiers:" opens the modifier list. */
    record ModifiersStarted() implements DungeonEvent {}

    /** Any other line closes the modifier list. */
    record ModifiersEnded() implements DungeonEvent {}

    record Modifier(String text) implements DungeonEvent {}

    record BaseMultiplier(Double value) implements DungeonEvent {}

    record CompletionMultiplier(Double value) implements DungeonEvent {}

    record MobScaling(Double health, Integer players) implements DungeonEvent {}

    record TranscendenceChance(Double percent) implements DungeonEvent {}

    record LootMultiplier(Double value) implements DungeonEvent {}

    /** The server's own completion time. */
    record CompletionTime(long seconds) implements DungeonEvent {}

    /** The "Dungeon Complete!" title. */
    record DungeonCompleted() implements DungeonEvent {}

    record ScoresStarted() implements DungeonEvent {}

    record ScoresEnded() implements DungeonEvent {}

    /** One "1) Player1: 218" line of the kill score leaderboard. */
    record KillScore(Integer rank, String player, Integer score) implements DungeonEvent {}

    record RewardsStarted() implements DungeonEvent {}

    record RewardGems(long amount) implements DungeonEvent {}

    /** "Player1 has received: SHOW" (the item is the line's hover). */
    record RewardReceived(String player) implements DungeonEvent {}

    /** "You will be teleported out in 30 seconds." */
    record TeleportOut() implements DungeonEvent {}

    record DungeonLeft(String player) implements DungeonEvent {}
}
