package com.drtheory.companion.feature.shopping.markers.api;

import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.ListStore;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.shopping.ShopVisit;
import com.drtheory.companion.feature.shopping.ShoppingModule;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Where every shop opened so far is and what it is called, kept in {@code drt-companion/shop_places.json}. {@link #read} / {@link #write} / {@link #with} are pure (tested). */
public final class ShopPlaceStore {

    /** {@code shop_places.json}: {@code {"version":1,"places":[...]}}. */
    public static final Schema SCHEMA = Schema.of(1);

    private static final ListStore<ShopPlace> STORE = new ListStore<>(
            "places",
            SCHEMA,
            ShopPlace::toJson,
            e -> e.isJsonObject() ? ShopPlace.fromJson(e.getAsJsonObject()) : null,
            true,
            ShopPlaceStore::file);

    public static List<ShopPlace> read(File f) {
        return STORE.read(f);
    }

    public static void write(File f, List<ShopPlace> places) {
        STORE.write(f, places);
    }

    /** The list with the place of {@code p}'s shop replaced by {@code p}. */
    public static List<ShopPlace> with(List<ShopPlace> list, ShopPlace p) {
        List<ShopPlace> out = new ArrayList<>();
        for (ShopPlace x : list) if (!x.sameShop(p.owner(), p.world())) out.add(x);
        out.add(p);
        return out;
    }

    /** The place after a visit: the earlier name stays when this visit found none. */
    public static ShopPlace merged(ShopPlace old, ShopPlace now) {
        if (old == null || (now.name() != null && !now.name().isEmpty())) return now;
        return new ShopPlace(now.owner(), now.world(), old.name(), now.x(), now.y(), now.z(), now.seen());
    }

    private static File file() {
        return DataDirs.of(DataLayout.SHOPPING) == null
                ? null
                : new File(DataDirs.of(DataLayout.SHOPPING), "shop_places.json");
    }

    public static List<ShopPlace> places() {
        return STORE.items();
    }

    /** The place of a shop in a dimension, or null. */
    public static ShopPlace find(String owner, String world) {
        for (ShopPlace p : places()) if (p.sameShop(owner, world)) return p;
        return null;
    }

    /** The most recently seen place of the owner's shop in any dimension, or null. */
    public static ShopPlace latest(String owner) {
        ShopPlace best = null;
        for (ShopPlace p : places()) if (p.owner().equals(owner) && (best == null || p.seen() > best.seen())) best = p;
        return best;
    }

    /** Shop close listener: files where the shop is and its name. */
    public static synchronized void onClose(ShopVisit v) {
        String world = ShopMarkerStore.world(net.minecraft.client.Minecraft.getInstance());
        if (v == null || v.owner() == null || world == null || v.anchor() == null || !ShoppingModule.enabled()) return;
        var a = v.anchor();
        ShopPlace now = new ShopPlace(v.owner(), world, v.name(), a.x, a.y, a.z, System.currentTimeMillis());
        STORE.commit(with(places(), merged(find(v.owner(), world), now)));
    }

    private ShopPlaceStore() {}
}
