package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.domain.ItemTypes;
import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.Recipes;
import java.util.List;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * The crafting recipes the "made from" sections price (pure): what a T5 Reforge orb, a T5 Divinity orb and an Uncommon / Rare / Epic piece
 * of equipment are made from. A recipe change is an edit here. Rows are told apart by their stored category and subtype (the item's
 * {@code dr:type}): see {@link ShopItem}.
 */
public final class ShopRecipes {

    /** The tier of the orbs that have a refinery recipe. */
    static final int ORB_TIER = Recipes.ORB_TIER;
    /** Alteration orbs per Reforge orb, and per Divinity orb. */
    static final int REFORGE_ALTERATIONS = Recipes.REFORGE_ALTERATIONS,
            DIVINITY_ALTERATIONS = Recipes.DIVINITY_ALTERATIONS;
    /** Pieces of the rarity below that an altar turns into one piece. */
    static final int ALTAR_PIECES = Recipes.ALTAR_PIECES;

    /** The altar groups: only pieces of one group go into the same altar. */
    enum Group {
        ARMOUR("armour"),
        WEAPONS("weapons"),
        ABILITIES("abilities");

        final String label;

        Group(String label) {
            this.label = label;
        }
    }

    /** {@code count} of the items {@code match} accepts, named {@code label}. */
    record Part(int count, String label, Predicate<ShopRow> match) {}

    /** What a craft is made from: where it is made, the parts, and the name of the result. */
    record Recipe(String where, List<Part> parts, String result) {}

    /** The recipe of the item {@code r} is, or null when it has none (any other type, Legendary, a T4 orb, an offhand...). */
    static @Nullable Recipe of(@Nullable ShopRow r) {
        if (r == null) return null;
        if (r.uniqueId() == null) return orbRecipe(r);
        Group g = groupOf(r);
        String below = below(r.rarity());
        if (g == null || below == null || r.tier() <= 0) return null;
        int tier = r.tier();
        return new Recipe(
                "altar",
                List.of(new Part(
                        ALTAR_PIECES,
                        ShopCatalog.prettify(below) + " T" + tier + " " + g.label,
                        x -> x.tier() == tier && below.equals(x.rarity()) && groupOf(x) == g)),
                "This item");
    }

    private static @Nullable Recipe orbRecipe(ShopRow r) {
        if (!"ORBS".equals(r.category())) return null;
        boolean tierless = r.tier() == 0;
        if (!tierless && r.tier() != ORB_TIER) return null;
        if (ItemTypes.DIVINE_ORB.equals(r.subtype()))
            return new Recipe("refinery", List.of(alteration(DIVINITY_ALTERATIONS)), "Divinity orb");
        if (ItemTypes.REFORGING_ORB.equals(r.subtype()))
            return new Recipe(
                    "refinery",
                    List.of(
                            alteration(REFORGE_ALTERATIONS),
                            new Part(
                                    1,
                                    "Uncommon T" + ORB_TIER + " piece",
                                    x -> x.uniqueId() != null
                                            && x.tier() == ORB_TIER
                                            && "UNCOMMON".equals(x.rarity())
                                            && groupOf(x) != null)),
                    "Reforge orb");
        return null;
    }

    private static Part alteration(int count) {
        return new Part(
                count,
                "Alteration T" + ORB_TIER,
                x -> x.uniqueId() == null
                        && "ORBS".equals(x.category())
                        && ItemTypes.ALTERATION_ORB.equals(x.subtype())
                        && x.tier() == ORB_TIER);
    }

    /** The altar group of a piece of equipment, or null (offhands, trinkets, elite drops and every other type have none). */
    static @Nullable Group groupOf(@Nullable ShopRow r) {
        if (r == null || r.uniqueId() == null) return null;
        if ("ARTIFACTS".equals(r.category())) return Group.ABILITIES;
        if (!"GEAR".equals(r.category()) || r.subtype() == null) return null;
        return switch (r.subtype()) {
            case "ARMOR" -> Group.ARMOUR;
            case "WEAPON", "CROSSBOW" -> Group.WEAPONS;
            default -> null;
        };
    }

    /** The rarity an altar takes four of to make {@code rarity}: Uncommon, Rare and Epic have one; Common and Legendary do not. */
    static @Nullable String below(@Nullable String rarity) {
        Rarity r = Rarity.parse(rarity);
        Rarity b = r == null ? null : r.below();
        return b == null ? null : b.name();
    }

    private ShopRecipes() {}
}
