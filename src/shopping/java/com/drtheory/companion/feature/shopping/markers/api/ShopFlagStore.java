package com.drtheory.companion.feature.shopping.markers.api;

import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.ListStore;
import com.drtheory.companion.core.io.Schema;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** The player's flags, kept in {@code drt-companion/shop_flags.json}. {@link #read} / {@link #write} are pure file helpers (tested). */
public final class ShopFlagStore {

    /** {@code shop_flags.json}: {@code {"version":1,"flags":[...]}}. */
    public static final Schema SCHEMA = Schema.of(1);

    private static final ListStore<ShopFlag> STORE = new ListStore<>(
            "flags",
            SCHEMA,
            ShopFlag::toJson,
            e -> e.isJsonObject() ? ShopFlag.fromJson(e.getAsJsonObject()) : null,
            true,
            ShopFlagStore::file);

    public static List<ShopFlag> read(File f) {
        return STORE.read(f);
    }

    public static void write(File f, List<ShopFlag> flags) {
        STORE.write(f, flags);
    }

    private static File file() {
        return DataDirs.of(DataLayout.SHOPPING) == null
                ? null
                : new File(DataDirs.of(DataLayout.SHOPPING), "shop_flags.json");
    }

    public static List<ShopFlag> flags() {
        return STORE.items();
    }

    /** Changes with every edit; lets the shop scan know to match again. */
    public static int version() {
        return STORE.version();
    }

    /** Appends a flag, or replaces the one at {@code index} (when in range). */
    public static synchronized void put(int index, ShopFlag flag) {
        List<ShopFlag> l = new ArrayList<>(flags());
        if (index >= 0 && index < l.size()) l.set(index, flag);
        else l.add(flag);
        STORE.commit(l);
    }

    public static synchronized void remove(int index) {
        List<ShopFlag> l = new ArrayList<>(flags());
        if (index < 0 || index >= l.size()) return;
        l.remove(index);
        STORE.commit(l);
    }

    private ShopFlagStore() {}
}
