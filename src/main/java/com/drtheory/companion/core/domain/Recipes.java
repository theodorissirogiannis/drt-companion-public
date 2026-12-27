package com.drtheory.companion.core.domain;

/** The crafting and merchant recipes as numbers (pure): what the shops' "made from" sections and the orbing planner price. */
public final class Recipes {

    /** The tier of the orbs that have a refinery recipe. */
    public static final int ORB_TIER = 5;
    /** Alteration orbs per Reforge orb (with one Uncommon T5 piece), and per Divinity orb. */
    public static final int REFORGE_ALTERATIONS = 8, DIVINITY_ALTERATIONS = 4;
    /** Pieces of the rarity below ({@link Rarity#below()}) that an altar turns into one piece. */
    public static final int ALTAR_PIECES = 4;
    /** Ores per affix and per Greater Nullification at the merchant. */
    public static final int AFFIX_ORES = 40, GREATER_NULL_ORES = 160;

    private Recipes() {}
}
