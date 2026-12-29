package com.drtheory.companion.feature.shopping.prices;

import com.drtheory.companion.core.domain.ItemTypes;
import com.drtheory.companion.core.domain.market.PriceBook;
import com.drtheory.companion.feature.shopping.ShopCatalog;
import com.drtheory.companion.feature.shopping.ShopHistory;
import com.drtheory.companion.feature.shopping.ShopLog;
import com.drtheory.companion.feature.shopping.ShopRow;
import com.drtheory.companion.platform.session.SharedPrices;
import java.util.Collection;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Feeds the shared {@link PriceBook} from the shop history (pure apart from {@link SharedPrices}): the orbs and ores
 * listed in shops, one observation per listing and price, placeholder prices and ignored items left out. Orbing reads the book,
 * so it never depends on shopping.
 */
public final class ShopPrices {

    private static final Set<String> ORBS =
            Set.of(ItemTypes.ALTERATION_ORB, ItemTypes.AUGMENT_ORB, ItemTypes.NULLIFY_ORB);

    /** The book's type id of a shop row (an orb's subtype, {@code ORE} for any ore), or null when the book does not track it. */
    static @Nullable String typeId(ShopRow r) {
        if (r.uniqueId() != null || r.gone()) return null;
        if ("ORBS".equals(r.category()) && ORBS.contains(r.subtype())) return r.subtype();
        if ("ORES".equals(r.category())) return ItemTypes.ORE;
        return null;
    }

    private static int tierOf(ShopRow r) {
        return r.tier() > 0 ? r.tier() : "ORES".equals(r.category()) ? ShopCatalog.oreTier(r.subtype()) : 0;
    }

    private static void observe(PriceBook book, ShopRow r, long t) {
        String type = typeId(r);
        if (type == null || ShopHistory.placeholder(r.price())) return;
        book.observe(type, tierOf(r), r.key(), r.price(), t);
    }

    /**
     * Replaces the book's contents with {@code h}'s listings. A row lasts until the item's next row; the latest one until the
     * item was last seen.
     */
    static void fill(PriceBook book, ShopHistory h) {
        book.clear();
        synchronized (h) {
            for (ShopHistory.Entry e : h.entries().values()) {
                if (h.isIgnored(e.key)) continue;
                int n = e.rows.size();
                for (int i = 0; i < n; i++) {
                    ShopRow r = e.rows.get(i);
                    observe(book, r, i == n - 1 ? Math.max(e.lastSeen, r.t()) : r.t());
                }
            }
        }
    }

    /** After a scan at {@code now}: every listing seen again is as fresh as the visit, its price as the history has it. */
    public static void seen(PriceBook book, ShopHistory h, Collection<String> keys, long now) {
        synchronized (h) {
            for (String k : keys) {
                ShopHistory.Entry e = h.entries().get(k);
                if (e == null || e.last == null || h.isIgnored(k)) continue;
                observe(book, e.last, now);
            }
        }
    }

    private static volatile boolean filled;

    /** Refills the shared book from the loaded history (nothing while it is still being read). */
    public static void publish() {
        ShopHistory h = ShopLog.history();
        if (h == null) return;
        fill(SharedPrices.book(), h);
        filled = true;
    }

    /** Client tick: fills the book once the history is read, again after a disconnect or a reload cleared it. */
    public static void tick() {
        if (!filled) publish();
    }

    /** The world was left or the history is read again: the book is cleared and the next tick fills it. */
    public static void forget() {
        filled = false;
        SharedPrices.clear();
    }

    private ShopPrices() {}
}
