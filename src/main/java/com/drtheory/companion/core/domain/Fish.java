package com.drtheory.companion.core.domain;

import java.util.List;
import java.util.Locale;

/** The five fish of Dungeon Realms by tier (Sardine T1 to Swordfish T5): the one table the map, the shop and the HUD read. Pure. */
public final class Fish {

    /** The fish names, tier 1 first. */
    public static final List<String> NAMES = List.of("Sardine", "Herring", "Cod", "Tuna", "Swordfish");

    /** The name of the tier's fish ("Cod" for 3), or null outside 1 to 5. */
    public static String name(int tier) {
        return tier >= 1 && tier <= NAMES.size() ? NAMES.get(tier - 1) : null;
    }

    /** The tier of a fish by name ("Tuna" is 4), 0 when unknown. */
    public static int tier(String name) {
        return name == null ? 0 : NAMES.indexOf(name) + 1;
    }

    /** The tier of a fish by its shop catalog id ("SWORDFISH" is 5), 0 when unknown. */
    public static int tierOfShopKey(String key) {
        if (key == null) return 0;
        for (int i = 0; i < NAMES.size(); i++)
            if (NAMES.get(i).toUpperCase(Locale.ROOT).equals(key)) return i + 1;
        return 0;
    }

    private Fish() {}
}
