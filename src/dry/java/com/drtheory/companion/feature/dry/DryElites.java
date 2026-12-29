package com.drtheory.companion.feature.dry;

import com.drtheory.companion.core.domain.world.EliteDrops;
import java.util.List;

/** Named elite drop sources for the Dry view. */
public final class DryElites {
    private DryElites() {}

    public static String of(String set, String itemName) {
        return EliteDrops.of(set, itemName);
    }

    public static List<String> all() {
        return EliteDrops.all();
    }
}
