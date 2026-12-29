package com.drtheory.companion.core.domain.profile;

/** What a line of a stat's breakdown in the Profile menu comes from. */
public enum SourceKind {
    /** {@code [+N] <item>}: an equipped item. */
    GEAR,
    /** {@code Guild Village <Building>}. */
    GUILD,
    /** {@code Base Value}. */
    BASE,
    /** A timed or situational addition (fish buff, beacon, hot zone, loot buff): never part of a permanent total. */
    BUFF,
    /** Strength, Dexterity, Intelligence or Vitality. */
    ATTRIBUTE,
    /** A skill-tree node. */
    PASSIVE,
    /** A ring, amulet, glove, lure or relic. */
    TRINKET,
    OTHER
}
