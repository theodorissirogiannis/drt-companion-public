package com.drtheory.companion.platform.item;

import com.drtheory.companion.core.text.Parse;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/**
 * The one reader of the server's second vocabulary: the {@code dr:*} keys of an item's {@code minecraft:custom_data}.
 *
 * <p>It lives in {@code nbt} for now: in {@code platform.item} it would add {@code nbt -> platform} and
 * {@code ui -> platform} to the dependency cycle the frozen ArchUnit store lists, and the store may only shrink. It moves
 * to {@code platform.item} with the {@code nbt} package (Phase 6).
 *
 * <p>The server writes every key as {@code PublicBukkitValues -> "dr:<key>"}; the keys are constants below (the ones seen in
 * the 2026-12-04 capture of 69,435 items; item stats such as {@code dr:vs_elites} only appear inside {@link #MODIFIERS} and
 * {@link #TEMP_MODIFIERS}). Older captures and tests also put a key at the root of the custom data ({@code tier}, or
 * {@code dr:tier}). Three readers read these layouts in three different orders before this class existed, and each keeps
 * its own, exactly, as an {@link Order} (they differ only for layouts that are not in the captured data):
 * <ul>
 *   <li>{@link Order#ITEM_RECORD} (items.jsonl, the shop rows, the run tracker): the root's {@code <key>}, else the first
 *       {@code PublicBukkitValues} entry, in the order the server wrote them, whose name with everything up to the first
 *       {@code ':'} removed is {@code <key>} (any namespace; a name without a {@code ':'} counts too). This is the old
 *       flattened view.</li>
 *   <li>{@link Order#DR_ITEM} (the HUD and the other in-game readers): {@code PublicBukkitValues -> dr:<key>}, else the
 *       root's {@code <key>}.</li>
 *   <li>{@link Order#ORB_ITEM} (the orb overlay): {@code PublicBukkitValues -> dr:<key>}, the root's {@code dr:<key>},
 *       the root's {@code <key>}.</li>
 * </ul>
 * {@code DrTagsTest} pins each order against a copy of the old reader, and that on the fixtures they all agree.
 */
public final class DrTags {

    private static final String BUKKIT = "PublicBukkitValues";
    private static final String NAMESPACE = "dr:";

    public static final String ABILITY_TYPE = "ability_type";
    public static final String AFFIX_TYPE = "affix_type";
    public static final String AUGMENTATIONS = "augmentations";
    public static final String BROKEN = "broken";
    public static final String CUSTOM_ITEM_ID = "custom_item_id";
    public static final String CUSTOM_LORE = "custom_lore";
    public static final String CUSTOM_NAME = "custom_name";
    public static final String CUSTOM_SET = "custom_set";
    public static final String DUNGEON_MODIFIERS = "dungeon_modifiers";
    public static final String DUNGEON_TYPE = "dungeon_type";
    public static final String DUPE = "dupe";
    public static final String DURABILITY = "durability";
    public static final String ENCHANT_LEVEL = "enchant_level";
    public static final String ENCHANT_PROTECTED = "enchant_protected";
    public static final String ENCHANTED = "enchanted";
    public static final String FISH_BUFF = "fish_buff";
    public static final String FISH_COOKED = "fish_cooked";
    public static final String FISH_TYPE = "fish_type";
    public static final String FOOD_TYPE = "food_type";
    public static final String GEM_VALUE = "gem_value";
    public static final String GOAL = "goal";
    public static final String GUILD = "guild";
    public static final String GUILD_NAME = "guild_name";
    public static final String GUILD_TAG = "guild_tag";
    public static final String IMPRINTS = "imprints";
    public static final String ITEM_FLAGS = "item_flags";
    public static final String KEY_TYPE = "key_type";
    public static final String LEVEL = "level";
    public static final String MAX_DURABILITY = "max_durability";
    public static final String MENU_ITEM = "menu_item";
    public static final String MIN_LEVEL_BUILD = "min_level_build";
    public static final String MOB_KILLS = "mob_kills";
    public static final String MODIFIER_TYPE = "modifier_type";
    public static final String MODIFIERS = "modifiers";
    public static final String MYTHIC = "mythic";
    public static final String OBJECTIVE = "objective";
    public static final String ORBS_USED = "orbs_used";
    public static final String ORE_TYPE = "ore_type";
    public static final String ORIGIN = "origin";
    public static final String PAUSED_TIMER = "paused_timer";
    public static final String PLAYER_KILLS = "player_kills";
    public static final String POTION_TYPE = "potion_type";
    public static final String PRICE = "price";
    public static final String PROGRESS = "progress";
    public static final String PROPERTY = "property";
    public static final String RARITY = "rarity";
    public static final String RARITY_BLEND = "rarity_blend";
    public static final String SHARD = "shard";
    public static final String STRUCTURE = "structure";
    public static final String TABLET_TYPE = "tablet_type";
    public static final String TEMP_MODIFIERS = "temp_modifiers";
    public static final String TIER = "tier";
    public static final String TRANSLATED = "translated";
    public static final String TRANSMUTED = "transmuted";
    public static final String TRINKET_EFFECT_TYPE = "trinket_effect_type";
    public static final String TYPE = "type";
    public static final String UPGRADE = "upgrade";
    public static final String VALUE = "value";
    public static final String XP = "xp";

    private DrTags() {}

    /** The three read orders (see the class doc). */
    public enum Order {
        ITEM_RECORD,
        DR_ITEM,
        ORB_ITEM
    }

    /** The value of a key in {@code custom} (see {@link Order}), or null when absent or {@code custom} is null. */
    public static Tag get(CompoundTag custom, String key, Order order) {
        if (custom == null) return null;
        CompoundTag bukkit = custom.getCompoundOrEmpty(BUKKIT);
        return switch (order) {
            case ITEM_RECORD -> {
                Tag t = custom.get(key);
                yield t != null ? t : bukkitByName(bukkit, key);
            }
            case DR_ITEM -> {
                Tag t = bukkit.get(NAMESPACE + key);
                yield t != null ? t : custom.get(key);
            }
            case ORB_ITEM -> {
                Tag t = bukkit.get(NAMESPACE + key);
                if (t == null) t = custom.get(NAMESPACE + key);
                yield t != null ? t : custom.get(key);
            }
        };
    }

    /** The first entry (in written order) whose name, without everything up to its first ':', is {@code key}. */
    private static Tag bukkitByName(CompoundTag bukkit, String key) {
        for (String k : bukkit.keySet()) {
            int i = k.indexOf(':');
            if ((i >= 0 ? k.substring(i + 1) : k).equals(key)) return bukkit.get(k);
        }
        return null;
    }

    /** A string value, or null when absent or not a string. */
    public static String str(CompoundTag custom, String key, Order order) {
        return get(custom, key, order) instanceof StringTag s ? s.value() : null;
    }

    /** An int value (any numeric type; numeric strings accepted), or the fallback. */
    public static int num(CompoundTag custom, String key, int fallback, Order order) {
        Tag t = get(custom, key, order);
        if (t instanceof NumericTag n) return n.intValue();
        if (t instanceof StringTag s) return Parse.intOf(s.value().trim()).orElse(fallback);
        return fallback;
    }
}
