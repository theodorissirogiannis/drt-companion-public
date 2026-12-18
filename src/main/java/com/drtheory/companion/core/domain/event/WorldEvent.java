package com.drtheory.companion.core.domain.event;

import com.drtheory.companion.core.domain.Tier;
import java.util.List;

/** Rifts, Infernal Gateways, rift titans and altars. */
public sealed interface WorldEvent extends DomainEvent {

    /**
     * A rift tear or gateway announced ("... is active for 25m." with {@code minutes}, "has appeared near X." with 0).
     * {@code kind} is "Rift Tear" or "Infernal Gateway".
     */
    record RiftSighted(int level, String grade, String kind, String near, long minutes) implements WorldEvent {}

    /** "... - you joined!"; {@code rift} when it names a rift tear, else a gateway. */
    record Joined(boolean rift) implements WorldEvent {}

    record RiftClosed(int level, String grade, String kind, String near) implements WorldEvent {}

    /** The grade ("Monstrous") of the rift titan instance. */
    record TitanNamed(String grade) implements WorldEvent {}

    /** The "Titan Defeated!" title. */
    record TitanDefeated() implements WorldEvent {}

    /** ">> A T1 Rift Titan has been slain by ..." (the digit as the server wrote it: 0 and 6-9 are not a {@link Tier}). */
    record TitanSlain(int tier) implements WorldEvent {}

    /** "Rewards:" after your titan (the items are the line's hovers). */
    record TitanRewards() implements WorldEvent {}

    /** One player of a gateway score message; the score is the digits (and commas) as written, read only for your own line. */
    record PlayerScore(String player, String score) {}

    /** "Infernal Gateway Score:" with a line per player. */
    record GatewayScore(List<PlayerScore> scores) implements WorldEvent {}

    /** "An Infernal Gateway has been summoned!" */
    record GatewaySummoned() implements WorldEvent {}

    /** "The ritual was a success!" (the reward is the line's hover). */
    record RitualSucceeded() implements WorldEvent {}

    record RitualFailed() implements WorldEvent {}

    record RitualCancelled() implements WorldEvent {}

    /** "You need N more T# portal shards to complete this ritual." */
    record RitualNeedsShards(long shards, long tier) implements WorldEvent {}
}
