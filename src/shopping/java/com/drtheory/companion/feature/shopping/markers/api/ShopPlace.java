package com.drtheory.companion.feature.shopping.markers.api;

import com.google.gson.JsonObject;

/**
 * Where a player shop is (pure): its owner, the dimension, the shop's own name (a renamed shop's nameplate reads that name, not
 * "&lt;owner&gt;'s Shop"), the top centre of its chest and when it was last seen there. One place per owner and dimension.
 */
public record ShopPlace(String owner, String world, String name, double x, double y, double z, long seen) {

    public boolean sameShop(String o, String w) {
        return owner.equals(o) && world.equals(w);
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("owner", owner);
        o.addProperty("world", world);
        if (name != null && !name.isEmpty()) o.addProperty("name", name);
        o.addProperty("x", x);
        o.addProperty("y", y);
        o.addProperty("z", z);
        o.addProperty("seen", seen);
        return o;
    }

    /** Null when the object is not a place. */
    public static ShopPlace fromJson(JsonObject o) {
        try {
            return new ShopPlace(
                    o.get("owner").getAsString(),
                    o.get("world").getAsString(),
                    o.has("name") ? o.get("name").getAsString() : null,
                    o.get("x").getAsDouble(),
                    o.get("y").getAsDouble(),
                    o.get("z").getAsDouble(),
                    o.has("seen") ? o.get("seen").getAsLong() : 0L);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
