package com.drtheory.companion.feature.orbing.planner;

import com.drtheory.companion.core.config.GameState;
import com.drtheory.companion.core.config.OrbSettings;
import com.drtheory.companion.core.config.StateFile;
import com.drtheory.companion.core.domain.orbing.BonusRules;
import com.drtheory.companion.core.domain.orbing.PlanPrices;
import com.drtheory.companion.core.domain.orbing.PlanWeights;
import com.drtheory.companion.platform.session.SharedPrices;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The orbing planner's remembered data, in the orbing state file ({@code state/orbing.json}, flat keys):
 * <ul>
 *   <li>{@code planner.rolls.<KIND>} and {@code planner.seen.<KIND>.<type>}: the Alteration rolls the planner watched on an
 *       item kind (without an imprint, so a whole new set) and how often each type was in them; they refine the bundled
 *       weights ({@link PlanWeights}).
 *   <li>{@code planner.imprint.<tier>.<RARITY>}: the imprint price per click the player gave or the Enchanter showed.
 *   <li>{@code planner.price.<what>.<tier>}: the player's own price for an orb or ore ({@code alteration},
 *       {@code augmentation}, {@code nullification}, {@code ore}), replacing the bundled median.
 * </ul>
 */
public final class PlannerState {

    private static final String ROLLS = "planner.rolls.",
            SEEN = "planner.seen.",
            IMPRINT = "planner.imprint.",
            PRICE = "planner.price.";

    /** The kinds' weights: the baseline blended with the watched rolls. */
    public static Map<String, Double> weights(BonusRules rules, String kind) {
        StateFile f = GameState.orbing();
        int rolls = f.getInt(ROLLS + kind, 0);
        Map<String, Integer> seen = new HashMap<>();
        for (String t : rules.types(kind).keySet()) seen.put(t, f.getInt(SEEN + kind + "." + t, 0));
        return PlanWeights.learned(rules.types(kind), seen, rolls, PlanWeights.PRIOR);
    }

    /** Records one watched Alteration roll without an imprint: the types it gave. */
    public static void recordRoll(String kind, List<String> types) {
        StateFile f = GameState.orbing();
        f.setInt(ROLLS + kind, f.getInt(ROLLS + kind, 0) + 1);
        for (String t : types) f.setInt(SEEN + kind + "." + t, f.getInt(SEEN + kind + "." + t, 0) + 1);
    }

    /** The rolls watched on a kind. */
    public static int rolls(String kind) {
        return GameState.orbing().getInt(ROLLS + kind, 0);
    }

    /** The imprint price per click for a tier and rarity; NaN until the player gives it. */
    public static double imprintPrice(int tier, String rarity) {
        int v = GameState.orbing().getInt(imprintKey(tier, rarity), -1);
        return v <= 0 ? Double.NaN : v;
    }

    public static void setImprintPrice(int tier, String rarity, int gems) {
        if (gems > 0) GameState.orbing().setInt(imprintKey(tier, rarity), gems);
        else GameState.orbing().remove(imprintKey(tier, rarity));
    }

    private static String imprintKey(int tier, String rarity) {
        return IMPRINT + tier + "." + (rarity == null ? "" : rarity.toUpperCase(Locale.ROOT));
    }

    /** Where a default price came from. */
    public enum Source {
        YOURS("yours"),
        SHOPS("shop history"),
        BUNDLED("bundled"),
        NONE("unknown");

        final String label;

        Source(String label) {
            this.label = label;
        }
    }

    /** A price in gems (NaN when unknown) and where it came from. */
    public record Priced(double gems, Source source) {}

    /**
     * The price of an orb or ore at a tier and where it came from: the player's own, else (unless
     * {@code orbing.priceFromShops} is off) the median of the shop listings seen lately ({@code SharedPrices}), else the
     * bundled median; NaN when none is known.
     */
    public static Priced pricedBy(BonusRules rules, String what, int tier) {
        int v = GameState.orbing().getInt(PRICE + what + "." + tier, -1);
        if (v > 0) return new Priced(v, Source.YOURS);
        if (OrbSettings.priceFromShops()) {
            var q = SharedPrices.price(PlanPrices.typeIdOf(what), tier);
            if (q.isPresent()) return new Priced(q.get().median(), Source.SHOPS);
        }
        double b = rules.price(what, tier);
        return Double.isNaN(b) ? new Priced(b, Source.NONE) : new Priced(b, Source.BUNDLED);
    }

    /** The price of an orb or ore at a tier (see {@link #pricedBy}); NaN when none is known. */
    public static double price(BonusRules rules, String what, int tier) {
        return pricedBy(rules, what, tier).gems();
    }

    /** "shop history", "yours + bundled" ...: the sources of the tier's alteration, augmentation, nullification and ore prices. */
    public static String priceSources(BonusRules rules, int tier) {
        java.util.EnumSet<Source> seen = java.util.EnumSet.noneOf(Source.class);
        for (String what : List.of("alteration", "augmentation", "nullification", "ore"))
            seen.add(pricedBy(rules, what, tier).source());
        seen.remove(Source.NONE);
        return seen.isEmpty()
                ? ""
                : String.join(" + ", seen.stream().map(x -> x.label).toList());
    }

    /** Sets (gems > 0) or clears the player's price of an orb or ore at a tier. */
    public static void setPrice(String what, int tier, int gems) {
        if (gems > 0) GameState.orbing().setInt(PRICE + what + "." + tier, gems);
        else GameState.orbing().remove(PRICE + what + "." + tier);
    }

    /** The prices of a tier with the player's own values and imprint price. */
    public static PlanPrices prices(BonusRules rules, int tier, String rarity) {
        double ore = price(rules, "ore", tier);
        return new PlanPrices(
                price(rules, "alteration", tier),
                price(rules, "augmentation", tier),
                price(rules, "nullification", tier),
                imprintPrice(tier, rarity),
                ore * PlanPrices.AFFIX_ORES,
                ore * PlanPrices.GREATER_NULL_ORES);
    }

    private PlannerState() {}
}
