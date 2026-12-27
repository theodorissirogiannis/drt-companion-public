package com.drtheory.companion.platform.session;

import com.drtheory.companion.core.domain.market.PriceBook;
import java.util.Optional;

/**
 * The one {@link PriceBook} of the game: the shopping module fills it from its shop history (at load and on every new
 * observation) and the orbing planner reads it, so orbing does not depend on shopping. Empty until the history is read;
 * cleared on disconnect and when the history is reloaded.
 */
public final class SharedPrices {

    private static final PriceBook BOOK = new PriceBook();

    private SharedPrices() {}

    /** The book to fill. */
    public static PriceBook book() {
        return BOOK;
    }

    /** The fresh quote of {@code typeId} at {@code tier} as of now, empty when no shop listing of it was seen lately. */
    public static Optional<PriceBook.Quote> price(String typeId, int tier) {
        return BOOK.price(typeId, tier, System.currentTimeMillis());
    }

    /** Forgets every price. */
    public static void clear() {
        BOOK.clear();
    }
}
