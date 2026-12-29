package com.drtheory.companion.feature.shopping.markers.api;

import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.ListStore;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.shopping.ShopHits;
import com.drtheory.companion.feature.shopping.ShopScreen;
import com.drtheory.companion.feature.shopping.ShopVisit;
import com.drtheory.companion.feature.shopping.ShoppingModule;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

/** The found-item markers, kept in {@code drt-companion/shop_markers.json}. {@link #read} / {@link #write} / {@link #replace} are pure (tested). */
public final class ShopMarkerStore {

    /**
     * {@code shop_markers.json}: {@code {"version":2,"markers":[...]}}; each marker carries its own {@code v} (legacy, written permanently).
     * The step to 2 drops the markers of older builds (no {@code v}, or below 2): they were anchored to the nameplate or to the player's
     * feet and the file does not say which (git: 8e6fe68, ff0cbf9), so they cannot be moved onto the chest; the next visit re-anchors them.
     * The drop is logged once and the old file is kept as {@code .v1.bak}.
     */
    public static final Schema SCHEMA = Schema.of(2, new Schema.Migration(1, 2, ShopMarkerStore::dropOldAnchors));

    private static JsonObject dropOldAnchors(JsonObject o) {
        if (!o.has("markers") || !o.get("markers").isJsonArray()) return o;
        JsonArray kept = new JsonArray();
        int dropped = 0;
        for (JsonElement e : o.getAsJsonArray("markers")) {
            if (ShopMarker.currentVersion(e)) kept.add(e);
            else dropped++;
        }
        o.add("markers", kept);
        if (dropped > 0)
            Failures.note("shop_markers.json: " + dropped
                    + " found-item markers of an older build were dropped (their anchor is not known); the next shop visit sets them again;"
                    + " the old file is kept as shop_markers.json.v1.bak");
        return o;
    }

    private static final ListStore<ShopMarker> STORE = new ListStore<>(
            "markers",
            SCHEMA,
            ShopMarker::toJson,
            e -> e.isJsonObject() ? ShopMarker.fromJson(e.getAsJsonObject()) : null,
            true,
            ShopMarkerStore::file);

    public static List<ShopMarker> read(File f) {
        return STORE.read(f);
    }

    public static void write(File f, List<ShopMarker> markers) {
        STORE.write(f, markers);
    }

    /** The list with the marker of {@code owner} in {@code world} replaced by {@code m}, or just removed when {@code m} is null. */
    public static List<ShopMarker> replace(List<ShopMarker> list, String owner, String world, ShopMarker m) {
        List<ShopMarker> out = new ArrayList<>();
        for (ShopMarker x : list) if (!x.sameShop(owner, world)) out.add(x);
        if (m != null) out.add(m);
        return out;
    }

    private static File file() {
        return DataDirs.of(DataLayout.SHOPPING) == null
                ? null
                : new File(DataDirs.of(DataLayout.SHOPPING), "shop_markers.json");
    }

    public static List<ShopMarker> markers() {
        return STORE.items();
    }

    /** Changes with every edit. */
    public static int version() {
        return STORE.version();
    }

    /** Replaces the shop's marker (null removes it). */
    public static synchronized void put(String owner, String world, ShopMarker m) {
        STORE.commit(replace(markers(), owner, world, m));
    }

    public static synchronized void remove(int index) {
        List<ShopMarker> l = new ArrayList<>(markers());
        if (index < 0 || index >= l.size()) return;
        l.remove(index);
        STORE.commit(l);
    }

    public static synchronized void clear() {
        STORE.commit(new ArrayList<>());
    }

    /** The marker of a shop, or null. */
    public static ShopMarker find(String owner, String world) {
        for (ShopMarker m : markers()) if (m.sameShop(owner, world)) return m;
        return null;
    }

    /** Whether the shop is marked (shown until it is opened). */
    public static boolean isMarked(String owner, String world) {
        ShopMarker m = find(owner, world);
        return m != null && m.marked();
    }

    /** Marks the shop at its place: its frame shows (an empty one when it has no flagged items) until the shop is opened. */
    public static synchronized void mark(ShopPlace p, long time) {
        ShopMarker old = find(p.owner(), p.world());
        put(
                p.owner(),
                p.world(),
                old != null && !old.items().isEmpty() ? old.withMarked(true) : ShopMarker.marking(p, time));
    }

    /** Takes the mark off: an empty marked frame goes, one with flagged items stays without the mark. */
    public static synchronized void unmark(String owner, String world) {
        ShopMarker old = find(owner, world);
        if (old == null || !old.marked()) return;
        put(owner, world, old.items().isEmpty() ? null : old.withMarked(false));
    }

    /** The dimension key markers are filed under (the same one the map module resolves its worlds from). */
    public static String world(Minecraft mc) {
        return mc.level == null ? null : mc.level.dimension().identifier().toString();
    }

    /** Shop close listener: files the marker of a shop that had hits, drops the one of a shop that has none (anything bought or flags changed). */
    public static void onClose(ShopVisit v) {
        Minecraft mc = Minecraft.getInstance();
        String world = world(mc);
        if (v == null || v.owner() == null || world == null || !ShoppingModule.enabled()) return;
        List<String> snbts = new ArrayList<>();
        for (ShopHits.Hit h : v.hits()) {
            for (ShopScreen.Stock s : v.stock())
                if (s.slot() == h.slot() && s.stack() != null) snbts.add(ItemSnbt.encode(s.stack()));
        }
        ShopMarker m = ShopMarker.of(v, world, snbts, System.currentTimeMillis());
        if (m == null && !v.hits().isEmpty() && v.anchor() == null)
            ModInfo.LOGGER.info(
                    "[shopping] no marker for {}'s shop: neither its chest nor its nameplate was found", v.owner());
        put(v.owner(), world, m);
    }

    private ShopMarkerStore() {}
}
