package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.domain.Chaos;
import com.drtheory.companion.core.domain.ItemFlags;
import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.upgrade.UpgradeStats;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * One shop item as the shopping module sees it, read from DR's custom data and lore. Pure: {@link #parse} takes the custom_data
 * compound (or the flattened ItemRecord view: both key styles work) and clean lore lines.
 *
 * @param drType   {@code dr:type}
 * @param subtype  the kind within the category (ore, fish, ability, tablet, trinket effect, affix, food, potion, orb or scroll type,
 *                 the elite's {@code dr:custom_set} for named elite drops, the equipment type for gear); null when the category has one type
 * @param tier     {@code dr:tier}, or derived from the lore for ores (⛏ T5) and fish (🔱 T5); 0 when the item has none
 * @param rarity   COMMON..LEGENDARY, MYTHIC / RED_MYTHIC for mythic 1 / 2; tablets and trinkets read it from the lore; null when none
 * @param elite    {@code dr:custom_set} of a named elite drop (mythic >= 1); null otherwise (outpost and starter sets have mythic 0)
 * @param price    {@code dr:price} per unit, or -1 when absent (not a player-shop item)
 * @param uniqueId {@code dr:dupe}, or null for stackables
 * @param name     display name without colour codes
 * @param kindKey  stable key of the item's kind (type, subtype, tier, plus fish cooked/buff and trinket rarity): equal for stackables
 *                 of the same kind whatever their count, price or shop
 * @param duplicated {@code dr:item_flags} bit 8
 * @param level    {@code dr:level} of gear and ability artifacts, 0 when the item has none
 * @param gearKind sword, axe, scythe, polearm, helmet... of gear and elite drops (see {@link ShopKinds}), null otherwise
 */
public record ShopItem(
        ShopCategory category,
        String drType,
        String subtype,
        int tier,
        String rarity,
        String elite,
        boolean chaotic,
        boolean transcended,
        boolean transmuted,
        boolean cooked,
        String buff,
        int price,
        int count,
        String uniqueId,
        String name,
        String kindKey,
        boolean duplicated,
        int level,
        String gearKind) {

    /** An item without the duplicated mark, a level and a gear kind. */
    public ShopItem(
            ShopCategory category,
            String drType,
            String subtype,
            int tier,
            String rarity,
            String elite,
            boolean chaotic,
            boolean transcended,
            boolean transmuted,
            boolean cooked,
            String buff,
            int price,
            int count,
            String uniqueId,
            String name,
            String kindKey) {
        this(
                category,
                drType,
                subtype,
                tier,
                rarity,
                elite,
                chaotic,
                transcended,
                transmuted,
                cooked,
                buff,
                price,
                count,
                uniqueId,
                name,
                kindKey,
                false,
                0,
                null);
    }

    private static final Pattern ORE_TIER = Pattern.compile("⛏\\s*T(\\d)");
    private static final Pattern FISH_TIER = Pattern.compile("🔱\\s*T(\\d)");
    private static final Set<String> RARITIES = Set.copyOf(Rarity.names(Rarity.LISTED));
    /** The {@code dr:item_flags} chaos bit. */
    public static final int FLAG_CHAOTIC = ItemFlags.CHAOS;

    public boolean hasPrice() {
        return price >= 0;
    }

    /** Normal = carries none of the marks (chaosed, duplicated, transmuted, transcended). */
    public boolean normal() {
        return !chaotic && !transcended && !transmuted && !duplicated;
    }

    /**
     * Parses an item; null for a menu preview or anything that is not a DR item ({@code dr:type} absent, or
     * {@code dr:menu_item} / {@code dr:custom_item_id} present) or of a type the module does not know.
     */
    public static ShopItem parse(CompoundTag raw, List<String> lore, String name, int count) {
        return parse(raw, lore, name, count, null);
    }

    /** {@link #parse(CompoundTag, List, String, int)} with the stack's item id ("minecraft:iron_sword"), which names the gear kind. */
    public static ShopItem parse(CompoundTag raw, List<String> lore, String name, int count, String itemId) {
        if (raw == null) return null;
        String type = DrItem.str(raw, DrTags.TYPE);
        if (type == null || DrItem.get(raw, DrTags.MENU_ITEM) != null || DrItem.get(raw, DrTags.CUSTOM_ITEM_ID) != null)
            return null;
        ShopCategory cat = ShopCategory.of(type);
        if (cat == null) return null;
        List<String> l = lore == null ? List.of() : lore;
        int mythic = DrItem.num(raw, DrTags.MYTHIC, 0);
        String set = DrItem.str(raw, DrTags.CUSTOM_SET);
        String elite = ShopCategory.isGearType(type) && mythic >= 1 && set != null && !set.isEmpty() ? set : null;
        if (elite != null) cat = ShopCategory.ELITE_DROPS;

        String sub = subtype(type, cat, raw, elite);
        int tier = DrItem.num(raw, DrTags.TIER, 0);
        if (tier == 0 && "ORE".equals(type)) tier = loreTier(l, ORE_TIER, ShopCatalog.oreTier(sub));
        if (tier == 0 && "FISH".equals(type)) tier = loreTier(l, FISH_TIER, ShopCatalog.fishTier(sub));
        String rarity = DrItem.rarity(raw);
        if ("TABLET".equals(type)) rarity = tabletRarity(l, sub);
        else if ("TRINKET".equals(type)) rarity = trinketRarity(l, sub);

        int flags = DrItem.num(raw, DrTags.ITEM_FLAGS, 0);
        boolean chaotic = Chaos.chaosed(flags, lore);
        String gearKind = ShopKinds.hasGearKind(cat) ? ShopKinds.gearKind(itemId) : null;
        int level = ShopKinds.hasLevel(cat) ? DrItem.num(raw, DrTags.LEVEL, 0) : 0;
        boolean cooked = DrItem.num(raw, DrTags.FISH_COOKED, 0) != 0;
        String buff = DrItem.str(raw, DrTags.FISH_BUFF);
        Tag p = DrItem.get(raw, DrTags.PRICE);
        int price = p instanceof NumericTag n ? n.intValue() : -1;
        String clean = Strip.strip(name == null ? "" : name);
        String key = type + "|" + (sub == null ? "" : sub) + "|" + tier
                + ("FISH".equals(type) ? "|" + (cooked ? "cooked" : "raw") + "|" + (buff == null ? "" : buff) : "")
                + ("TRINKET".equals(type) ? "|" + rarity : "");
        return new ShopItem(
                cat,
                type,
                sub,
                tier,
                rarity,
                elite,
                chaotic,
                UpgradeStats.Group.of(mythic) == UpgradeStats.Group.RED_MYTHIC,
                DrItem.num(raw, DrTags.TRANSMUTED, 0) != 0,
                cooked,
                buff,
                price,
                count,
                DrItem.str(raw, DrTags.DUPE),
                clean,
                key,
                ItemFlags.has(flags, ItemFlags.DUPLICATED),
                level,
                gearKind);
    }

    private static String subtype(String type, ShopCategory cat, CompoundTag raw, String elite) {
        return switch (type) {
            case "ORE" -> DrItem.str(raw, DrTags.ORE_TYPE);
            case "FISH" -> DrItem.str(raw, DrTags.FISH_TYPE);
            case "WEAPON_ARTIFACT" -> DrItem.str(raw, DrTags.ABILITY_TYPE);
            case "TABLET" -> DrItem.str(raw, DrTags.TABLET_TYPE);
            case "TRINKET" -> DrItem.str(raw, DrTags.TRINKET_EFFECT_TYPE);
            case "AFFIX" -> DrItem.str(raw, DrTags.AFFIX_TYPE);
            case "FOOD" -> DrItem.str(raw, DrTags.FOOD_TYPE);
            case "LINGERING_POTION" -> DrItem.str(raw, DrTags.POTION_TYPE);
            case "CLUE_SCROLL", "GEM_POUCH", "SCRAP" -> null;
            default -> cat == ShopCategory.ELITE_DROPS ? elite : type;
        };
    }

    private static int loreTier(List<String> lore, Pattern p, int fallback) {
        for (String s : lore) {
            Matcher m = p.matcher(s);
            if (m.find()) return Integer.parseInt(m.group(1));
        }
        return fallback;
    }

    /** The reward rarity: lore line 2 ("Legendary"), else the tablet type's prefix (LEGENDARY_AUGMENTED_GEAR). */
    private static String tabletRarity(List<String> lore, String type) {
        if (lore.size() > 1 && RARITIES.contains(lore.get(1).trim().toUpperCase(Locale.ROOT)))
            return lore.get(1).trim().toUpperCase(Locale.ROOT);
        return prefixRarity(type);
    }

    /** The trinket's rarity: a lore line that is just a rarity word ("Epic"), else the effect type's suffix (SHATTER_EPIC). */
    private static String trinketRarity(List<String> lore, String effect) {
        for (String s : lore)
            if (RARITIES.contains(s.trim().toUpperCase(Locale.ROOT)))
                return s.trim().toUpperCase(Locale.ROOT);
        if (effect != null) {
            int i = effect.lastIndexOf('_');
            if (i > 0 && RARITIES.contains(effect.substring(i + 1))) return effect.substring(i + 1);
        }
        return null;
    }

    private static String prefixRarity(String type) {
        if (type == null) return null;
        int i = type.indexOf('_');
        String first = i > 0 ? type.substring(0, i) : type;
        return RARITIES.contains(first) ? first : null;
    }

    /** From a real stack (custom data, lore and hover name); null when it is not a DR item. */
    public static ShopItem of(ItemStack stack) {
        CompoundTag raw = DrItem.raw(stack);
        if (raw == null) return null;
        List<String> lore = new ArrayList<>();
        ItemLore il = stack.get(DataComponents.LORE);
        if (il != null) for (Component c : il.lines()) lore.add(c.getString());
        return parse(
                raw,
                lore,
                stack.getHoverName().getString(),
                stack.getCount(),
                BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }
}
