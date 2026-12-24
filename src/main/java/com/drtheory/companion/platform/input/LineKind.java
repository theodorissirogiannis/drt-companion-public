package com.drtheory.companion.platform.input;

/** What a chat line is, decided once by {@link LineClassifier} when the line arrives. */
public enum LineKind {
    /** "Mob dropped: SHOW". */
    DROP,
    /** An EXP gain, or the EXP / damage penalty warning. */
    EXP,
    /** A guild-channel line. */
    GUILD,
    /** A party-chat line ("<P> name: ..."). */
    PARTY,
    /** A private message, received ("FROM ...") or sent ("TO ..."). */
    MESSAGE,
    /** Damage dealt or taken, a heal, a combat notice. */
    COMBAT,
    /** "Fish Buff: ... (20s)". */
    FISH_BUFF,
    /** "Teleporting... 3s". */
    TELEPORT_COUNTDOWN,
    /** An action-bar line worth parsing: gem, tax or XP. */
    ACTION_BAR_OF_INTEREST,
    /** A SYSTEM line handed on from the action bar (see {@link ChatLine#fromActionBar()}); the map observers skip it. */
    FROM_ACTION_BAR;

    /** This kind's bit in a {@link ChatLine#kinds()} mask. */
    public int bit() {
        return 1 << ordinal();
    }
}
