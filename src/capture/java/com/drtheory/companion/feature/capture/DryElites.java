package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.domain.world.WorldCatalog;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Which named elite an item belongs to, from the bundled drop data ({@code wiki.json} "eliteItems"): DR stamps an elite's items with
 * {@code dr:custom_set} (the elite's short name in lower case with underscores, {@link WorldCatalog.EliteRef#id}) and its mythic's own name.
 * Every elite in the data is listed ({@link #all}); an item of none of them belongs to no elite.
 */
public final class DryElites {

    private static final Object LOCK = new Object();
    private static Map<String, String> bySet, byItem;

    /** The named elite whose item this is ({@code set} is the item's {@code dr:custom_set}, {@code itemName} its clean name), or null. */
    public static String of(String set, String itemName) {
        load();
        String e = set == null || set.isEmpty() ? null : bySet.get(set.toLowerCase(Locale.ROOT));
        if (e == null && itemName != null) e = byItem.get(itemName);
        return e;
    }

    /** Every named elite that has drop data, by level then name. */
    public static java.util.List<String> all() {
        return WorldCatalog.eliteRefs().stream()
                .map(WorldCatalog.EliteRef::name)
                .toList();
    }

    private static void load() {
        synchronized (LOCK) {
            if (bySet != null) return;
            Map<String, String> sets = new HashMap<>(), items = new HashMap<>();
            for (WorldCatalog.EliteRef r : WorldCatalog.eliteRefs()) {
                sets.put(r.id(), r.name());
                for (WorldCatalog.EliteItem it : WorldCatalog.dropsOf(r.name())) items.put(it.name(), r.name());
            }
            byItem = items;
            bySet = sets;
        }
    }

    private DryElites() {}
}
