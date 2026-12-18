package com.drtheory.companion.core.domain.event;

/** Mining and fishing: procs, catches, levels, experience, fish buffs. */
public sealed interface ProfessionEvent extends ChatEvent {

    /** Which proc line a {@link ToolProc} came from. */
    enum Proc {
        MINE_DOUBLE,
        MINE_TRIPLE,
        MINE_GEMS,
        MINE_DURABILITY,
        MINE_FRACTURED,
        FISH_DOUBLE,
        FISH_TRIPLE,
        FISH_SAVED,
        FORTUNE,
        SLIPPED,
        CAUGHT,
        TREASURE,
        JUNK
    }

    /** A pickaxe or spear proc; {@code detail} is the fish / item / treasure named, {@code amount} a gem or fish count. */
    record ToolProc(Proc proc, String detail, long amount, String text) implements ProfessionEvent {}

    /** "You examine your catch..." */
    record FishExamine() implements ProfessionEvent {}

    /** "... you caught some Raw Herring!" */
    record FishCaught(String fish) implements ProfessionEvent {}

    /** "ORE RESPAWNED". */
    record Resurgence() implements ProfessionEvent {}

    /** "Your Lure drew another Sardine into the pond." */
    record Lure(String fish) implements ProfessionEvent {}

    /** The ore was saved ("Your Mining Success saved the ore.") or the gather failed. */
    record OreAttempt(boolean saved) implements ProfessionEvent {}

    /** "Your Pickaxe has increased to level 2". */
    record ProfessionLevel(String tool, int level) implements ProfessionEvent {}

    /**
     * "+ 1069 EXP [114650/618328]"; {@code profession} when it is tool experience, {@code progress} the bracket as
     * the server wrote it.
     */
    record ExpGain(long amount, String bonus, long current, long max, String progress, boolean profession)
            implements ProfessionEvent {}

    /** "Fish Buff: +24% GEM FIND (20s)"; {@code kind} is Luck, Agility or Other. */
    record FishBuff(String kind, String buff, long seconds) implements ProfessionEvent {}
}
