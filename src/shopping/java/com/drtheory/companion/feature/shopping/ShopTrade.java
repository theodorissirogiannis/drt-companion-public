package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.io.RowUpcasters;
import com.google.gson.JsonObject;
import java.util.List;

/**
 * One purchase or sale, a line of {@code shop_trades.jsonl}: what was traded, how many, the total price in gems and the other side (the
 * shop's owner for a purchase, the buyer for a sale). A purchase also keeps the shop's name; {@code snbt} is the item's stack when it is known (a purchase).
 */
public record ShopTrade(
        long t, boolean sale, String item, int count, long price, String peer, String shop, String snbt) {

    /** The version of a row (key {@code v}, written first). */
    public static final RowUpcasters ROWS = new RowUpcasters("v", 1, 0, 0, List.of(o -> o));

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("v", ROWS.current());
        o.addProperty("e", sale ? "sell" : "buy");
        o.addProperty("t", t);
        o.addProperty("item", item);
        o.addProperty("count", count);
        o.addProperty("price", price);
        if (peer != null) o.addProperty("peer", peer);
        if (shop != null) o.addProperty("shop", shop);
        if (snbt != null) o.addProperty("snbt", snbt);
        return o;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : null;
    }

    /** Null when the object is not a trade. */
    public static ShopTrade fromJson(JsonObject o) {
        try {
            String e = str(o, "e");
            if (!"buy".equals(e) && !"sell".equals(e)) return null;
            if (!o.has("t") || str(o, "item") == null) return null;
            return new ShopTrade(
                    o.get("t").getAsLong(),
                    "sell".equals(e),
                    str(o, "item"),
                    o.has("count") ? o.get("count").getAsInt() : 1,
                    o.has("price") ? o.get("price").getAsLong() : 0L,
                    str(o, "peer"),
                    str(o, "shop"),
                    str(o, "snbt"));
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
