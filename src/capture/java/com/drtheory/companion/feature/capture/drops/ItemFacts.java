package com.drtheory.companion.feature.capture.drops;

import com.drtheory.companion.core.domain.Fish;
import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.core.domain.Ores;
import com.drtheory.companion.core.domain.stats.ChestLoot;
import com.drtheory.companion.core.domain.stats.LootCategory;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.domain.stats.LootFacts.Category;
import com.drtheory.companion.feature.capture.ChestTracker;
import com.drtheory.companion.feature.capture.StatsFacts;
import net.minecraft.client.Minecraft;

/** Announces what a gathered item is to the Statistics module: ore mined, fish caught, chest loot or an item from a kill. */
final class ItemFacts {

    /** Where a picked-up item lay, and for how many ticks. */
    record Ground(double x, double y, double z, int ageTicks) {}

    private static final int MAX_ORES = 64;

    private ItemFacts() {}

    /** An item gathered now; {@code ground} is where it lay when picked up, null when it came into the inventory another way. */
    static void gathered(
            ItemKind kind,
            String drType,
            int tier,
            String name,
            boolean mythic,
            int amount,
            long now,
            Ground ground,
            ChestTracker.Opened chest) {
        switch (kind) {
            case ORE -> {
                for (int i = 0; i < Math.min(amount, MAX_ORES); i++)
                    StatsFacts.publish(new LootFacts.OreMined(now, Ores.tierOfName(tier, name), name));
            }
            case FISH -> StatsFacts.publish(new LootFacts.FishCaught(now, fishTier(tier, name), name, amount));
            default -> {
                Category category = LootCategory.of(drType);
                if (ground == null) {
                    unclaimed(category, tier, name, amount, now, false);
                    return;
                }
                if (chest != null
                        && ChestLoot.isChestLoot(drType, chest.distanceTo(ground.x(), ground.y(), ground.z()))) {
                    chest.confirmPickup();
                    StatsFacts.publish(
                            new LootFacts.ChestLootItem(now, chest.openedAt(), LootCategory.of(drType), name, amount));
                    return;
                }
                if (!StatsFacts.itemPickedUp(
                        now, ground.ageTicks(), ground.x(), ground.z(), category, tier, name, mythic, amount))
                    unclaimed(category, tier, name, amount, now, true);
            }
        }
    }

    private static void unclaimed(Category category, int tier, String name, int amount, long now, boolean pickup) {
        if (category != Category.KEY_FRAGMENT && category != Category.TABLET) return;
        Minecraft mc = Minecraft.getInstance();
        String dim = mc == null || mc.level == null
                ? ""
                : mc.level.dimension().identifier().toString();
        StatsFacts.publish(new LootFacts.MobDropReceipt(now, dim, category, tier, name, amount, pickup));
    }

    private static int fishTier(int tier, String name) {
        if (tier > 0) return tier;
        for (String f : Fish.NAMES) if (name.contains(f)) return Fish.tier(f);
        return 0;
    }
}
