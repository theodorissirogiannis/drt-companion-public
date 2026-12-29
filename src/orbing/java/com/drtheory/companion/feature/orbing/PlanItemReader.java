package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.ItemTypes;
import com.drtheory.companion.core.domain.orbing.PlanAction;
import com.drtheory.companion.core.domain.world.WikiRanges;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

/**
 * What the orbing planner reads from items (Minecraft glue): an item's kind, rarity, tier, every bonus modifier
 * ({@code dr:temp_modifiers}, fixed ones included) and its imprinted one ({@code dr:imprints}); and the Alteration,
 * Augmentation and Nullification orbs and affixes of one tier in the inventory.
 */
public final class PlanItemReader {

    /** The orb stacks' {@code dr:type} per planner action; Greater Nullification is an affix. */
    static final String ALTERATION = ItemTypes.ALTERATION_ORB,
            AUGMENTATION = ItemTypes.AUGMENT_ORB,
            NULLIFICATION = ItemTypes.NULLIFY_ORB;

    static final String AFFIX = ItemTypes.AFFIX, GREATER_NULL = ItemTypes.GREATER_NULLIFICATION;

    /** A gear item as the planner sees it; {@code imprinted} is null without an imprint. */
    public record Gear(String kind, String rarity, int tier, List<String> lines, String imprinted, String dupe) {}

    /** The gear facts of a stack; null for anything that is not a weapon or armour piece with DR data. */
    public static Gear read(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        String kind =
                WikiRanges.kindOf(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        CompoundTag raw = DrItem.raw(stack);
        if (kind == null || raw == null) return null;
        return new Gear(
                kind,
                DrItem.rarity(stack),
                DrItem.num(stack, DrTags.TIER, 0),
                bonusTypes(raw),
                imprinted(raw),
                DrItem.str(stack, DrTags.DUPE));
    }

    /** The bonus modifier types of an item's custom data, without the {@code dr:} prefix, in tag order. */
    static List<String> bonusTypes(CompoundTag raw) {
        List<String> out = new ArrayList<>();
        if (DrTags.get(raw, DrTags.TEMP_MODIFIERS, DrTags.Order.ORB_ITEM) instanceof CompoundTag sec)
            for (String k : sec.keySet()) out.add(strip(k));
        return out;
    }

    /** The imprinted bonus type, null for none. */
    static String imprinted(CompoundTag raw) {
        if (DrTags.get(raw, DrTags.IMPRINTS, DrTags.Order.ORB_ITEM) instanceof CompoundTag c)
            for (String k : c.keySet()) return strip(k);
        return null;
    }

    private static String strip(String k) {
        return k.indexOf(':') >= 0 ? k.substring(k.indexOf(':') + 1) : k;
    }

    /**
     * The planner action a stack is (an orb or a Greater Nullification of {@code tier}), null for anything else: the stack's
     * {@code dr:type} (and {@code dr:affix_type}) and {@code dr:tier}.
     */
    public static PlanAction actionOf(String type, String affixType, int stackTier, int tier) {
        if (type == null || stackTier != tier) return null;
        return switch (type) {
            case ALTERATION -> PlanAction.ALTERATION;
            case AUGMENTATION -> PlanAction.AUGMENTATION;
            case NULLIFICATION -> PlanAction.NULLIFICATION;
            case AFFIX -> GREATER_NULL.equals(affixType) ? PlanAction.GREATER_NULLIFICATION : null;
            default -> null;
        };
    }

    /**
     * Whether a stack is one the planner moves with the cursor: an Alteration, Augmentation or Nullification orb, a Greater
     * Nullification or an end-step affix, of any tier.
     */
    public static boolean isPlannerOrb(ItemStack st) {
        if (st == null || st.isEmpty()) return false;
        int tier = DrItem.num(st, DrTags.TIER, 0);
        return actionOf(st, tier) != null || endAffixOf(st, tier) != null;
    }

    /** The {@code dr:affix_type} of an end-step affix stack of {@code tier} (Polaric, Unwavering, Alluring, Prismatic or a class affix), else null. */
    public static String endAffixOf(ItemStack st, int tier) {
        if (st == null || st.isEmpty() || !AFFIX.equals(DrItem.str(st, DrTags.TYPE))) return null;
        if (DrItem.num(st, DrTags.TIER, 0) != tier) return null;
        String t = DrItem.str(st, DrTags.AFFIX_TYPE);
        return t != null && ItemTypes.END_STEP_AFFIXES.contains(t) ? t : null;
    }

    /** The inventory slot holding the end-step affix {@code affixType} of {@code tier}, -1 when there is none. */
    public static int affixSlot(InventoryMenu m, String affixType, int tier) {
        if (m == null) return -1;
        for (int i : OrbInventory.invSlots())
            if (affixType.equals(endAffixOf(m.getSlot(i).getItem(), tier))) return i;
        return -1;
    }

    public static PlanAction actionOf(ItemStack st, int tier) {
        if (st == null || st.isEmpty()) return null;
        return actionOf(
                DrItem.str(st, DrTags.TYPE), DrItem.str(st, DrTags.AFFIX_TYPE), DrItem.num(st, DrTags.TIER, 0), tier);
    }

    /** The held orbs and Greater Nullifications of a tier, by {@link PlanAction} ordinal (imprint clicks are not held). */
    public static int[] held(InventoryMenu m, int tier) {
        int[] out = new int[PlanAction.values().length];
        if (m == null) return out;
        for (int i : OrbInventory.invSlots()) {
            ItemStack st = m.getSlot(i).getItem();
            PlanAction a = actionOf(st, tier);
            if (a != null) out[a.ordinal()] += st.getCount();
        }
        return out;
    }

    /** The inventory slot holding an orb or affix for {@code a} at {@code tier}, -1 when there is none. */
    public static int slotOf(InventoryMenu m, PlanAction a, int tier) {
        if (m == null) return -1;
        for (int i : OrbInventory.invSlots()) if (actionOf(m.getSlot(i).getItem(), tier) == a) return i;
        return -1;
    }

    /** The end-step affixes of a tier in the inventory: {@code dr:affix_type} → count. */
    public static Map<String, Integer> affixes(InventoryMenu m, int tier) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (m == null) return out;
        for (int i : OrbInventory.invSlots()) {
            ItemStack st = m.getSlot(i).getItem();
            if (st.isEmpty() || !AFFIX.equals(DrItem.str(st, DrTags.TYPE)) || DrItem.num(st, DrTags.TIER, 0) != tier)
                continue;
            String t = DrItem.str(st, DrTags.AFFIX_TYPE);
            if (t != null) out.merge(t, st.getCount(), Integer::sum);
        }
        return out;
    }

    private PlanItemReader() {}
}
