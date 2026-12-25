package com.drtheory.companion.core.domain.orbing;

/**
 * Gems per step at one tier. {@code imprint} is the Enchanter's price per click for the item's tier and rarity, NaN while the
 * player has not given it: imprint and Greater Nullification are then left out of the plan. An affix costs 40 tier ores and
 * Greater Nullification 160 at the merchant.
 */
public record PlanPrices(
        double alteration,
        double augmentation,
        double nullification,
        double imprint,
        double affix,
        double greaterNull) {

    /** Ores per affix and per Greater Nullification at the merchant. */
    public static final int AFFIX_ORES = 40, GREATER_NULL_ORES = 160;

    /** The bundled median prices of a tier, with the imprint price the player gave (NaN: none). */
    public static PlanPrices defaults(BonusRules r, int tier, double imprint) {
        double ore = r.price("ore", tier);
        return new PlanPrices(
                r.price("alteration", tier),
                r.price("augmentation", tier),
                r.price("nullification", tier),
                imprint,
                ore * AFFIX_ORES,
                ore * GREATER_NULL_ORES);
    }

    /** Whether imprint steps can be priced. */
    public boolean imprintKnown() {
        return !Double.isNaN(imprint) && imprint > 0;
    }

    /** The price of every action by ordinal; NaN for an unknown one. */
    public double[] costs() {
        double[] c = new double[PlanAction.values().length];
        for (PlanAction a : PlanAction.values()) c[a.ordinal()] = of(a);
        return c;
    }

    /** The price of one step; NaN when unknown. */
    public double of(PlanAction a) {
        return switch (a) {
            case ALTERATION -> alteration;
            case AUGMENTATION -> augmentation;
            case NULLIFICATION -> nullification;
            case IMPRINT -> imprint;
            case GREATER_NULLIFICATION -> greaterNull;
        };
    }
}
