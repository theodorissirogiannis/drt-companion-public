package com.drtheory.companion.feature.shopping.prices.api;

import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.core.domain.market.PriceBook;
import com.drtheory.companion.feature.shopping.ShopHistory;
import com.drtheory.companion.feature.shopping.ShopRow;
import com.drtheory.companion.feature.shopping.ShopTrade;
import com.drtheory.companion.feature.shopping.prices.PriceGraph;
import com.drtheory.companion.feature.shopping.prices.PriceHelp;
import com.drtheory.companion.feature.shopping.prices.PriceLabel;
import com.drtheory.companion.feature.shopping.prices.ShopPrices;
import java.util.Collection;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * What the rest of the shopping module uses of the price history feature (the price help beside a trade, the price graph, the price
 * label on a shop slot, and the feed of the shared price book). The series of the graph is {@link ShopPriceSeries}.
 */
public final class Prices {

    private Prices() {}

    /** The price help panel beside a trade or shop dialog. */
    public static UiContribution help() {
        return PriceHelp.contribution();
    }

    /** The item a "Buy ..." trade title names, or null for titles that are not an item. */
    public static @Nullable String buyItemOf(String title) {
        return PriceHelp.buyItemOf(title);
    }

    /** Matches the trades of {@code ref}'s kind. */
    public static Predicate<ShopTrade> tradeMatcher(ShopRow ref) {
        return PriceHelp.tradeMatcher(ref);
    }

    /** The graph of a price series as a canvas node {@code width} px wide. */
    public static UiNode graph(String key, ShopPriceSeries.Series series, int width) {
        return PriceGraph.node(key, series, width);
    }

    /** The box {@code x, y, w, h} of the price label on the slot whose outline starts at ({@code sx}, {@code sy}). */
    public static int[] labelRect(int sx, int sy, int textW) {
        return PriceLabel.rect(sx, sy, textW);
    }

    /** Publishes the shop prices to the shared price book. */
    public static void publish() {
        ShopPrices.publish();
    }

    /** Feeds the price book with the items seen again in a scan. */
    public static void seen(PriceBook book, ShopHistory history, Collection<String> keys, long now) {
        ShopPrices.seen(book, history, keys, now);
    }

    /** The per-tick refresh of the published prices. */
    public static void tick() {
        ShopPrices.tick();
    }

    /** Forgets the published prices (disconnect, wipe). */
    public static void forget() {
        ShopPrices.forget();
    }
}
