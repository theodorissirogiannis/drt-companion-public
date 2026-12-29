package com.drtheory.companion.core.domain.stats;

import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.core.domain.stats.LootFacts.Category;
import java.util.Locale;

/** The {@link Category} of an item by its {@code dr:type} (pure). */
public final class LootCategory {

    private LootCategory() {}

    /** The category of an item of {@code drType}; {@link Category#OTHER} when the tables do not tell it apart. */
    public static Category of(String drType) {
        if (drType == null) return Category.OTHER;
        String t = drType.toUpperCase(Locale.ROOT);
        if (t.contains("ARTIFACT")) return Category.ARTIFACT;
        if (t.contains("VAULT") && t.contains("KEY")) return Category.VAULT_KEY;
        return switch (ItemKind.of(drType)) {
            case GEAR -> Category.GEAR;
            case TABLET -> Category.TABLET;
            case KEY_FRAGMENT -> Category.KEY_FRAGMENT;
            case GEM, GEM_NOTE -> Category.GEMS;
            case CLUE_SCROLL -> Category.PARCHMENT;
            case ORB -> Category.ORB;
            case ENCHANT_SCROLL -> Category.SCROLL;
            default -> Category.OTHER;
        };
    }
}
