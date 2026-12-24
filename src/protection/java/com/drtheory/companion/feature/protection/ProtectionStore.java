package com.drtheory.companion.feature.protection;

import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.ListStore;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.google.gson.JsonObject;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.item.ItemStack;

/**
 * The protected items, by their {@code dr:dupe} id, kept in {@code drt-companion/protected.json}. Each entry also keeps the item's name
 * and its SNBT so the panel can list it (with its icon) while the item is not at hand. {@link #read} / {@link #write} are pure file
 * helpers (tested); a file that does not parse is read as empty and kept as {@code .bad-<epoch>} before anything overwrites it ({@link ListStore}).
 */
public final class ProtectionStore {

    /** A protected item: its dupe id, the name shown in the list and the item's SNBT (null when it could not be encoded). */
    public record Entry(String dupe, String name, String snbt) {}

    /** {@code protected.json}: {@code {"version":1,"items":[...]}}. */
    public static final Schema SCHEMA = Schema.of(1);

    private static final ListStore<Entry> STORE = new ListStore<>(
            "items",
            SCHEMA,
            e -> {
                JsonObject i = new JsonObject();
                i.addProperty("dupe", e.dupe());
                i.addProperty("name", e.name());
                if (e.snbt() != null) i.addProperty("snbt", e.snbt());
                return i;
            },
            e -> {
                JsonObject i = e.getAsJsonObject();
                return new Entry(
                        i.get("dupe").getAsString(),
                        i.has("name") ? i.get("name").getAsString() : "",
                        i.has("snbt") && !i.get("snbt").isJsonNull()
                                ? i.get("snbt").getAsString()
                                : null);
            },
            false,
            ProtectionStore::file);

    /** dupe -> entry in list order (a dupe listed twice in a file counts once), rebuilt when the list changes. */
    private static Map<String, Entry> index;

    private static int indexVersion;
    /** stack -> protected, for the slot outlines drawn every frame; weak so dropped stacks are forgotten, cleared on every edit. */
    private static final Map<ItemStack, Boolean> MEMO = new WeakHashMap<>();

    public static List<Entry> read(File f) {
        return STORE.read(f);
    }

    public static void write(File f, List<Entry> items) {
        STORE.write(f, items);
    }

    private static File file() {
        return DataDirs.of(DataLayout.PROTECTION) == null
                ? null
                : new File(DataDirs.of(DataLayout.PROTECTION), "protected.json");
    }

    private static synchronized Map<String, Entry> map() {
        if (index == null || indexVersion != STORE.version()) {
            index = new LinkedHashMap<>();
            for (Entry e : STORE.items()) index.put(e.dupe(), e);
            indexVersion = STORE.version();
        }
        return index;
    }

    /** The stack's dr:dupe, or null when it has none. */
    public static String dupe(ItemStack st) {
        return st == null || st.isEmpty() ? null : DrItem.str(st, DrTags.DUPE);
    }

    public static synchronized boolean isProtected(String dupe) {
        return dupe != null && map().containsKey(dupe);
    }

    /** Whether the stack is a protected item (memoised per stack object: cheap enough for every slot every frame). */
    public static synchronized boolean isProtected(ItemStack st) {
        if (st == null || st.isEmpty()) return false;
        Boolean b = MEMO.get(st);
        if (b == null) {
            b = isProtected(dupe(st));
            MEMO.put(st, b);
        }
        return b;
    }

    /** Protects the stack's item; false when it has no dupe id. Already protected is fine. */
    public static synchronized boolean add(ItemStack st) {
        String d = dupe(st);
        if (d == null) return false;
        if (!map().containsKey(d)) {
            Map<String, Entry> m = new LinkedHashMap<>(map());
            m.put(d, new Entry(d, st.getHoverName().getString(), ItemSnbt.encode(st.copyWithCount(1))));
            commit(m);
        }
        return true;
    }

    public static synchronized void remove(String dupe) {
        if (dupe == null || !map().containsKey(dupe)) return;
        Map<String, Entry> m = new LinkedHashMap<>(map());
        m.remove(dupe);
        commit(m);
    }

    public static synchronized List<Entry> entries() {
        return List.copyOf(map().values());
    }

    /** Changes with every edit. */
    public static int version() {
        return STORE.version();
    }

    private static void commit(Map<String, Entry> m) {
        MEMO.clear();
        STORE.commit(new ArrayList<>(m.values()));
    }

    private ProtectionStore() {}
}
