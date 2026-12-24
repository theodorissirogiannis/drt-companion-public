package com.drtheory.companion.feature.augment;

import com.drtheory.companion.core.config.GameState;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

/**
 * What one augment roll costs depends on the item: DR's dialog says "Augment for 40 gems" for a tier 3 item, 100 for tier 4, 150 for tier 5
 * (and a mythic item more: 60, 120, 300). The price read from a dialog is kept per tier and mythic level in the config
 * ({@code augment["cost.<tier>.<mythic>"]}, runtime state like the learned cooldowns), so an item of the same kind has its price before
 * its first roll. A price typed in the cost box is an override for that one item (by its dupe id), kept for the session only.
 */
final class AugmentCosts {

    private static final Map<String, Integer> OVERRIDES = new HashMap<>();

    /** The kind of price an item has: {@code "<tier>.<mythic level>"}; "0.0" for an empty stack. */
    static String key(ItemStack st) {
        if (st.isEmpty()) return "";
        return DrItem.num(st, DrTags.TIER, 0) + "." + DrItem.num(st, DrTags.MYTHIC, 0);
    }

    /** The price of the item: its override, else the learned price of its kind, else {@code fallback}. */
    static long cost(String costKey, String dupe, long fallback) {
        Integer o = OVERRIDES.get(dupe);
        if (o != null) return o;
        if (costKey.isEmpty()) return fallback;
        int learned = GameState.augmentCosts().getInt(costKey, 0);
        return learned > 0 ? learned : fallback;
    }

    /** DR showed {@code price} for an item of this kind: learned for the kind, and the item's typed override is dropped. */
    static void learn(String costKey, String dupe, int price) {
        OVERRIDES.remove(dupe);
        if (!costKey.isEmpty() && GameState.augmentCosts().getInt(costKey, 0) != price)
            GameState.augmentCosts().setInt(costKey, price);
    }

    /** The player typed {@code price} for this item. */
    static void override(String dupe, int price) {
        if (!dupe.isEmpty()) OVERRIDES.put(dupe, price);
    }

    /** On disconnect. */
    static void reset() {
        OVERRIDES.clear();
    }

    private AugmentCosts() {}
}
