package com.drtheory.companion.core.domain.orbing;

/** One step the planner can take on an item's bonus modifiers. */
public enum PlanAction {
    /** Orb of Alteration: rerolls every bonus line except the imprinted one (count 1..cap, the imprinted line counted). */
    ALTERATION("Orb of Alteration"),
    /** Orb of Augmentation: adds one weighted type, below the cap only. */
    AUGMENTATION("Orb of Augmentation"),
    /** Orb of Nullification: removes one non-imprinted line at random. */
    NULLIFICATION("Orb of Nullification"),
    /** One imprint click at the Enchanter: locks a random line. */
    IMPRINT("Imprint"),
    /** Affix: Greater Nullification: removes the imprinted line. */
    GREATER_NULLIFICATION("Greater Nullification");

    public final String label;

    PlanAction(String label) {
        this.label = label;
    }
}
