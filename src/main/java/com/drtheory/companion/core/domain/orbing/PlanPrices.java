package com.drtheory.companion.core.domain.orbing;

import com.drtheory.companion.core.domain.ItemTypes;
import com.drtheory.companion.core.domain.Recipes;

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
    public static final int AFFIX_ORES = Recipes.AFFIX_ORES, GREATER_NULL_ORES = Recipes.GREATER_NULL_ORES;

    /** The item type id ({@code dr:type}) the price of {@code what} ("alteration", "augmentation", "nullification", "ore") is for. */
    public static String typeIdOf(String what) {
        return switch (what) {
            case "alteration" -> ItemTypes.ALTERATION_ORB;
            case "augmentation" -> ItemTypes.AUGMENT_ORB;
            case "nullification" -> ItemTypes.NULLIFY_ORB;
            case "ore" -> ItemTypes.ORE;
            default -> what;
        };
    }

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
