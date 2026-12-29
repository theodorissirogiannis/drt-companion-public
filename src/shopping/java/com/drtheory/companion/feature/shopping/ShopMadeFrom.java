package com.drtheory.companion.feature.shopping;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The "made from" lines of the price box and the Shops tab (pure): the medians of a recipe's parts (see {@link ShopRecipes}) against the
 * item's own median, from the same samples as the box (ignored items and placeholder prices left out) over the same period. Medians only.
 */
public final class ShopMadeFrom {

    /** The lines for {@code ref} (colour-coded, short enough for the box); empty when {@code ref} has no recipe. */
    public static List<String> lines(@Nullable ShopRow ref, @Nullable ShopHistory history, long since) {
        ShopRecipes.Recipe recipe = history == null ? null : ShopRecipes.of(ref);
        if (recipe == null) return List.of();
        List<String> out = new ArrayList<>();
        out.add("§eMade at the " + recipe.where());
        long total = 0;
        boolean complete = true;
        for (ShopRecipes.Part p : recipe.parts()) {
            ShopStats st = ShopStats.of(history.pricesWhere(p.match(), since));
            if (st.n() == 0) {
                out.add("§8no listings for " + p.label());
                complete = false;
                continue;
            }
            long each = Math.round(st.median());
            total += each * p.count();
            out.add("§7" + p.count() + " × " + p.label() + " §f" + g(each));
        }
        if (!complete) return out;
        out.add("§7Made: §a" + g(total));
        List<Integer> ownPrices = new ArrayList<>();
        for (ShopHistory.Sample x : history.similarSamples(ref, since)) ownPrices.add(x.price());
        ShopStats own = ShopStats.of(ownPrices);
        if (own.n() == 0) {
            out.add("§8no listings for " + recipe.result());
            return out;
        }
        long ownMedian = Math.round(own.median());
        out.add("§7" + recipe.result() + ": §a" + g(ownMedian));
        long diff = ownMedian - total;
        out.add(
                diff > 0
                        ? "§7Making it saves §a" + g(diff)
                        : diff < 0 ? "§7Buying it saves §a" + g(-diff) : "§7Making or buying costs the same");
        return out;
    }

    private static String g(long v) {
        return String.format(Locale.ROOT, "%,d", v) + "g";
    }

    private ShopMadeFrom() {}
}
