package com.drtheory.companion.feature.hud.tierlock;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.domain.DropRule;
import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.feature.hud.GearHud;
import com.drtheory.companion.feature.hud.HudSettings;
import com.drtheory.companion.feature.hud.HudTokens;
import com.drtheory.companion.feature.hud.HudView;
import com.drtheory.companion.feature.hud.SupplyRule;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.session.SharedDry;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ScaledText;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import org.jspecify.annotations.Nullable;

/**
 * The ore and drop counters beside the gem pouch and hearthstone. Ores: every ore item in the inventory, all tiers
 * summed. Drops: every weapon, crossbow and armour piece in the inventory (worn pieces live in the equipment slots,
 * not in the inventory list) except the one in hotbar slot 1, which is the weapon in use. The ore icon is an ore of the tier the
 * player holds most of ({@link TierTally#predominant()}); the drop icon is always the sword of that tier, whatever the drops are.
 * Potions: every potion (singular and splash), the icon one of the tier held most of. Fish: only the raw ones ({@link SupplyRule}),
 * plain, of Luck and of Agility alike, with one fish icon.
 */
public final class OreDropHud {

    private static final float ICON = 0.75F;
    private static final int SCAN_TICKS = 10;
    private static long scanAt = -1;
    private static int ores, drops, potions, fish;
    private static ItemStack oreIcon = ItemStack.EMPTY, dropIcon = ItemStack.EMPTY, potionIcon = ItemStack.EMPTY;
    private static ItemStack placeholderOre, placeholderDrop, placeholderPotion, fishIcon;

    /** On disconnect: the sums are forgotten and the next frame rescans. */
    public static void reset() {
        scanAt = -1;
        ores = 0;
        drops = 0;
        potions = 0;
        fish = 0;
        oreIcon = ItemStack.EMPTY;
        dropIcon = ItemStack.EMPTY;
        potionIcon = ItemStack.EMPTY;
    }

    /** Draws the switched-on counters from {@code x}; returns the x after them. */
    public static int render(Painter g, Minecraft mc, Player p, int x, int y) {
        boolean showOres = HudSettings.ORE_HUD.get(), showDrops = HudSettings.DROP_HUD.get();
        boolean showPotions = HudSettings.POTION_COUNT_HUD.get(), showFish = HudSettings.FISH_HUD.get();
        if (!showOres && !showDrops && !showPotions && !showFish) return x;
        scan(p, mc.level != null ? mc.level.getGameTime() : 0);
        if (showOres && (ores > 0 || HudView.editing())) {
            if (placeholderOre == null) placeholderOre = new ItemStack(Items.COAL_ORE);
            x = one(g, mc, x, y, oreIcon.isEmpty() ? placeholderOre : oreIcon, "Ore", ores, null);
        }
        String[] dry = showDrops ? tierDry() : null;
        if (showDrops && (drops > 0 || dry != null || HudView.editing())) {
            if (placeholderDrop == null) placeholderDrop = new ItemStack(sword(3));
            x = one(g, mc, x, y, dropIcon.isEmpty() ? placeholderDrop : dropIcon, "Drops", drops, dry);
        }
        if (showPotions && (potions > 0 || HudView.editing())) {
            if (placeholderPotion == null) placeholderPotion = new ItemStack(Items.POTION);
            x = one(g, mc, x, y, potionIcon.isEmpty() ? placeholderPotion : potionIcon, "Potions", potions, null);
        }
        if (showFish && (fish > 0 || HudView.editing())) {
            if (fishIcon == null) fishIcon = new ItemStack(Items.COD);
            x = one(g, mc, x, y, fishIcon, "Fish", fish, null);
        }
        return x;
    }

    /** The tier-dry part of the drops counter: {@code {tier label, dry count}} or null when the tier or the count is unknown. */
    private static String @Nullable [] tierDry() {
        if (!HudSettings.DROP_TIER_DRY.get()) return null;
        int tier = TierLockLive.topTier();
        long dry = tier > 0 ? SharedDry.tierDry(tier) : -1;
        return dry < 0 ? null : new String[] {"T" + tier, String.format(java.util.Locale.ROOT, "%,d", dry)};
    }

    private static int one(
            Painter g, Minecraft mc, int x, int y, ItemStack icon, String label, int n, String @Nullable [] dry) {
        String shown = dry == null ? label : label + " \u00b7 " + dry[0] + " dry";
        ScaledText.icon(g, icon, x, y, ICON);
        GearHud.text(g, "§7" + shown, x + 15, y, HudTokens.GREY_TEXT);
        String v = String.format(Locale.ROOT, "%,d", n);
        String vShown = dry == null ? v : v + " \u00b7 " + dry[1];
        GearHud.text(g, "§f" + v + (dry == null ? "" : " §8\u00b7 §6" + dry[1]), x + 15, y + 6, CoreTokens.WHITE);
        int w = Math.max(mc.font.width(shown), mc.font.width(vShown));
        return x + 15 + Math.max(16, (int) Math.ceil(w * 0.6F)) + 8;
    }

    /** Twice a second: count the ores and the drops and pick the icons. */
    private static void scan(Player p, long now) {
        if (scanAt >= 0 && now - scanAt < SCAN_TICKS && now >= scanAt) return;
        scanAt = now;
        TierTally oreTally = new TierTally(), dropTally = new TierTally(), potionTally = new TierTally();
        ItemStack[] oreSample = new ItemStack[TierTally.MAX_TIER + 1];
        ItemStack[] potionSample = new ItemStack[TierTally.MAX_TIER + 1];
        int fishCount = 0;
        List<ItemStack> items = new ArrayList<>(Inventory.INVENTORY_SIZE);
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getNonEquipmentItems().size(); i++)
            items.add(inv.getNonEquipmentItems().get(i));
        List<String> types = new ArrayList<>(items.size());
        for (ItemStack st : items) types.add(st.isEmpty() ? null : DrItem.str(st, DrTags.TYPE));
        boolean[] counted = DropRule.counted(types);
        for (int i = 0; i < items.size(); i++) {
            ItemStack st = items.get(i);
            if (st.isEmpty()) continue;
            String type = types.get(i);
            ItemKind kind = ItemKind.of(type);
            if (SupplyRule.potion(type)) {
                int tier = DrItem.num(st, DrTags.TIER, 0);
                potionTally.add(tier, st.getCount());
                if (tier >= 1 && tier <= TierTally.MAX_TIER && potionSample[tier] == null) potionSample[tier] = st;
            } else if (SupplyRule.rawFish(type, st.is(Items.COD))) {
                fishCount += st.getCount();
            } else if (kind == ItemKind.ORE) {
                int tier = OreTier.of(DrItem.str(st, DrTags.ORE_TYPE), lore(st));
                oreTally.add(tier, st.getCount());
                if (tier >= 1 && oreSample[tier] == null) oreSample[tier] = st;
            } else if (counted[i]) {
                int tier = DrItem.num(st, DrTags.TIER, 0);
                dropTally.add(tier, 1);
            }
        }
        potions = potionTally.total();
        potionIcon = sample(potionSample, potionTally.predominant());
        fish = fishCount;
        ores = oreTally.total();
        drops = dropTally.total();
        oreIcon = sample(oreSample, oreTally.predominant());
        int dropTier = dropTally.predominant();
        dropIcon = dropTier >= 1 ? new ItemStack(sword(dropTier)) : ItemStack.EMPTY;
    }

    /** The sword of a tier: copper 1, stone 2, iron 3, diamond 4, golden 5 (the weapon materials DR uses; any other tier counts as 1). */
    static Item sword(int tier) {
        return switch (tier) {
            case 2 -> Items.STONE_SWORD;
            case 3 -> Items.IRON_SWORD;
            case 4 -> Items.DIAMOND_SWORD;
            case 5 -> Items.GOLDEN_SWORD;
            default -> Items.COPPER_SWORD;
        };
    }

    private static ItemStack sample(ItemStack[] byTier, int tier) {
        return tier >= 1 && byTier[tier] != null ? byTier[tier].copyWithCount(1) : ItemStack.EMPTY;
    }

    private static List<String> lore(ItemStack st) {
        ItemLore lore = st.get(DataComponents.LORE);
        if (lore == null) return List.of();
        List<String> out = new ArrayList<>();
        for (Component l : lore.lines()) out.add(l.getString());
        return out;
    }

    private OreDropHud() {}
}
