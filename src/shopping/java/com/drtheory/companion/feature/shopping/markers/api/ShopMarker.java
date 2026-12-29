package com.drtheory.companion.feature.shopping.markers.api;

import com.drtheory.companion.feature.shopping.ShopVisit;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/**
 * The found-item marker of one player shop (D2): who owns the shop, where the floating HUD hangs (x, y, z already include the
 * offset above the nameplate), in which dimension, when it was left, and the hit items as SNBT stacks (see {@link ItemSnbt}).
 * One marker per owner and world. {@code marked} is a shop the player asked to be shown ("Mark shop" in the Shops tab): its frame holds no items and goes
 * when the shop is opened; {@code shopName} is the shop's own name.
 */
public record ShopMarker(
        String owner,
        String world,
        double x,
        double y,
        double z,
        long time,
        List<String> items,
        boolean marked,
        String shopName) {

    /** A marker without the "marked" flag and the shop's name. */
    public ShopMarker(String owner, String world, double x, double y, double z, long time, List<String> items) {
        this(owner, world, x, y, z, time, items, false, null);
    }

    /** How high the HUD's bottom sits above the chest's top (it reads as "on the chest"), or above the nameplate's position when only that is known. */
    public static final double ABOVE_CHEST = 0.25, ABOVE_PLATE = 0.9;
    /** Markers saved by older builds (anchored to the nameplate or to the player's position) are dropped on load: the next visit re-anchors them. */
    static final int VERSION = 2;

    public ShopMarker {
        items = items == null ? List.of() : List.copyOf(items);
    }

    /** The marker of a closed shop with its hits' stacks; null when there is nothing to show (no hits or no encodable stacks). */
    public static ShopMarker of(ShopVisit v, String world, List<String> itemSnbts, long time) {
        if (v == null || v.owner() == null || world == null) return null;
        List<String> items = new ArrayList<>();
        for (String s : itemSnbts) if (s != null && !s.isEmpty()) items.add(s);
        if (items.isEmpty()) return null;
        var a = v.anchor();
        if (a == null) return null;
        return new ShopMarker(
                v.owner(), world, a.x, a.y + (v.chest() != null ? ABOVE_CHEST : ABOVE_PLATE), a.z, time, items);
    }

    /** The marker of a shop the player marked at its place: an empty frame over its chest. */
    public static ShopMarker marking(ShopPlace p, long time) {
        return new ShopMarker(p.owner(), p.world(), p.x(), p.y() + ABOVE_CHEST, p.z(), time, List.of(), true, p.name());
    }

    /** The marker with the mark switched on or off. */
    public ShopMarker withMarked(boolean on) {
        return new ShopMarker(owner, world, x, y, z, time, items, on, shopName);
    }

    /** What the marker is called: the shop's name, else the owner. */
    public String label() {
        return shopName == null || shopName.isEmpty() ? owner : shopName;
    }

    public boolean sameShop(String o, String w) {
        return owner.equals(o) && world.equals(w);
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("v", VERSION);
        o.addProperty("owner", owner);
        o.addProperty("world", world);
        o.addProperty("x", x);
        o.addProperty("y", y);
        o.addProperty("z", z);
        o.addProperty("time", time);
        JsonArray a = new JsonArray();
        for (String s : items) a.add(s);
        o.add("items", a);
        if (marked) o.addProperty("marked", true);
        if (shopName != null && !shopName.isEmpty()) o.addProperty("shopName", shopName);
        return o;
    }

    /** Whether a stored element is a marker of this version (it has {@code v} and it is not below {@value #VERSION}). */
    static boolean currentVersion(JsonElement e) {
        try {
            return e.isJsonObject()
                    && e.getAsJsonObject().has("v")
                    && e.getAsJsonObject().get("v").getAsInt() >= VERSION;
        } catch (RuntimeException notANumber) {
            return false;
        }
    }

    /** Null when the object is not a marker. */
    public static ShopMarker fromJson(JsonObject o) {
        try {
            if (!currentVersion(o)) return null;
            List<String> items = new ArrayList<>();
            if (o.has("items")) for (JsonElement e : o.getAsJsonArray("items")) items.add(e.getAsString());
            return new ShopMarker(
                    o.get("owner").getAsString(),
                    o.get("world").getAsString(),
                    o.get("x").getAsDouble(),
                    o.get("y").getAsDouble(),
                    o.get("z").getAsDouble(),
                    o.has("time") ? o.get("time").getAsLong() : 0L,
                    items,
                    o.has("marked") && o.get("marked").getAsBoolean(),
                    o.has("shopName") ? o.get("shopName").getAsString() : null);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
