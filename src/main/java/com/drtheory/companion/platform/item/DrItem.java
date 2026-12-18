package com.drtheory.companion.platform.item;

import com.drtheory.companion.core.domain.Rarity;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/** Cheap per-frame reads of DR's custom data (no hashing / JSON like ItemRecord): "dr:tier" etc. */
public final class DrItem {

    private static final Pattern HOLDS = Pattern.compile("holds ([\\d,]+) ?g");

    public static Tag get(ItemStack stack, String key) {
        return get(raw(stack), key);
    }

    /** The item's custom_data as received (a copy), or null when it has none. */
    public static CompoundTag raw(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        return cd == null || cd.isEmpty() ? null : cd.copyTag();
    }

    /** The key's value in the custom data ({@link DrTags.Order#DR_ITEM}); null when absent or {@code raw} is null. */
    public static Tag get(CompoundTag raw, String key) {
        return DrTags.get(raw, key, DrTags.Order.DR_ITEM);
    }

    public static int num(ItemStack stack, String key, int def) {
        return num(raw(stack), key, def);
    }

    public static int num(CompoundTag raw, String key, int def) {
        return DrTags.num(raw, key, def, DrTags.Order.DR_ITEM);
    }

    public static String str(ItemStack stack, String key) {
        return str(raw(stack), key);
    }

    public static String str(CompoundTag raw, String key) {
        return DrTags.str(raw, key, DrTags.Order.DR_ITEM);
    }

    /** RARITY with mythic=1/2 mapped to MYTHIC / RED_MYTHIC. */
    public static String rarity(ItemStack stack) {
        return rarity(raw(stack));
    }

    public static String rarity(CompoundTag raw) {
        return Rarity.effective(num(raw, "mythic", 0), str(raw, "rarity"));
    }

    /** 0..1 remaining durability: DR's dr:durability / dr:max_durability, else vanilla damage; -1 when none. */
    public static float durability(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return -1;
        int cur = num(stack, "durability", -1), max = num(stack, "max_durability", -1);
        if (cur >= 0 && max > 0) return Math.max(0, Math.min(1, cur / (float) max));
        if (stack.isDamageableItem() && stack.getMaxDamage() > 0)
            return 1F - stack.getDamageValue() / (float) stack.getMaxDamage();
        return -1;
    }

    /** Gem pouch capacity from the lore ("A small wool pouch that holds 198g"). */
    public static int pouchCapacity(ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) return 0;
        for (Component l : lore.lines()) {
            Matcher m = HOLDS.matcher(l.getString());
            if (m.find()) return Integer.parseInt(m.group(1).replace(",", ""));
        }
        return 0;
    }

    /**
     * Tier from the vanilla material, for items that carry no DR data (chat SHOW hovers, altar rewards).
     * T1 is copper since the 2026-11 update (leather / wooden kept for items from before it); stone / chainmail T2,
     * iron T3, diamond T4, golden T5. Matches "copper_chestplate" or "minecraft:copper_hoe"; 0 when unknown.
     */
    public static int materialTier(String id) {
        if (id == null) return 0;
        String s = id.substring(id.indexOf(':') + 1);
        if (s.startsWith("copper_") || s.startsWith("leather_") || s.startsWith("wooden_")) return 1;
        if (s.startsWith("chainmail_") || s.startsWith("stone_")) return 2;
        if (s.startsWith("iron_")) return 3;
        if (s.startsWith("diamond_")) return 4;
        if (s.startsWith("golden_")) return 5;
        return 0;
    }

    private DrItem() {}
}
