package com.drtheory.companion.core.domain.stats;

import com.drtheory.companion.core.domain.stats.LootFacts.Activity;
import com.drtheory.companion.core.text.Strip;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** Source labels on treasure scrolls and tracked profession rewards. */
public final class LootOutcomes {
    private LootOutcomes() {}

    public static @Nullable Activity scrollSource(String name, List<String> lore) {
        return scrollSource(name, lore, null);
    }

    public static @Nullable Activity scrollSource(String name, List<String> lore, String origin) {
        if (name == null || !"Tattered Parchment".equals(Strip.strip(name).trim())) return null;
        Activity source = null;
        for (String line : lore) {
            String clean = Strip.strip(line).toLowerCase(Locale.ROOT);
            Activity found = clean.contains("isaam")
                    ? Activity.COMBAT
                    : clean.contains("fisherman") ? Activity.FISHING : clean.contains("miner") ? Activity.MINING : null;
            if (found == null) continue;
            if (source != null && source != found) return null;
            source = found;
        }
        if (source != null || origin == null) return source;
        if (origin.startsWith("Monster Drop")) return Activity.COMBAT;
        if (origin.startsWith("Mining")) return Activity.MINING;
        if (origin.startsWith("Fishing")) return Activity.FISHING;
        return null;
    }

    public static @Nullable String professionReward(String name, List<String> lore) {
        String fromName = reward(name);
        if (fromName != null) return fromName;
        for (String line : lore) {
            String fromLore = reward(line);
            if (fromLore != null) return fromLore;
        }
        return null;
    }

    private static @Nullable String reward(String text) {
        if (text == null) return null;
        return switch (Strip.strip(text).trim().toLowerCase(Locale.ROOT)) {
            case "orb of chaos" -> "Chaos";
            case "orb of wisdom" -> "Wisdom";
            case "name tag", "item name tag" -> "Name Tag";
            case "lore book", "item lore book" -> "Lore Book";
            default -> null;
        };
    }
}
