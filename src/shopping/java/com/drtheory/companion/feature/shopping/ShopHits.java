package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.feature.shopping.markers.api.ShopFlag;
import java.util.ArrayList;
import java.util.List;

/** Which stocked items match which flag (pure). */
public final class ShopHits {

    /** A stocked item that matched {@code flag} (the first flag, in list order, that matches it). */
    public record Hit(int slot, ShopItem item, ShopFlag flag) {}

    /** The hits of a stock against the flags: one per stocked slot at most, in slot order. */
    public static List<Hit> compute(List<ShopScreen.Stock> stock, List<ShopFlag> flags) {
        List<Hit> out = new ArrayList<>();
        if (stock == null || flags == null || flags.isEmpty()) return out;
        for (ShopScreen.Stock s : stock) {
            for (ShopFlag f : flags) {
                if (f.matches(s.item())) {
                    out.add(new Hit(s.slot(), s.item(), f));
                    break;
                }
            }
        }
        return out;
    }

    private ShopHits() {}
}
