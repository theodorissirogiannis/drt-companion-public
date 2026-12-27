package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.core.domain.dungeon.DungeonModifier;
import com.drtheory.companion.core.text.Glyphs;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Reads the Dungeon items the have / need needs: the modifier items of the bag and of the {@code Dungeons and Realms (n/m)} storage
 * (kept by {@link StorageStore}) and the modifiers applied to a Dungeon Key.
 */
final class ItemScan {

    static final String DUNGEON_MODIFIER = "DUNGEON_MODIFIER";
    static final String DUNGEON_KEY = "DUNGEON_KEY";
    private static final Pattern STORAGE = Pattern.compile("^Dungeons and Realms \\((\\d+)/(\\d+)\\)$");
    private static final String PREFIX = "dr:";
    private static final long STORAGE_MS = 400;

    private static long storageAt;

    private ItemScan() {}

    /** What the bag holds of one dungeon. */
    record Bag(Map<String, Integer> modifiers, List<Map<String, Integer>> keys) {}

    /** The page of a storage title ({@code "1/2"} for {@code Dungeons and Realms (1/2)}, window art ignored); null for any other title. */
    static @Nullable String storagePage(String title) {
        Matcher m = STORAGE.matcher(Glyphs.strip(title).trim());
        return m.matches() ? m.group(1) + "/" + m.group(2) : null;
    }

    /** The modifier type an item stands for: {@code dr:modifier_type}, else the type of its name. */
    static String modifierType(ItemStack st) {
        String t = tag(st, DrTags.MODIFIER_TYPE);
        return t.isEmpty() ? DungeonModifier.typeOf(st.getHoverName().getString()) : t.toUpperCase(Locale.ROOT);
    }

    /**
     * The modifiers a Dungeon Key carries: its {@code dr:dungeon_modifiers} compound ({@code dr:flight_master: 1, dr:basic_modifier: 42})
     * as modifier type to count. {@code dr:basic_modifier} is the summed damage percent, not a modifier; entries that are not a
     * positive number are ignored.
     */
    static Map<String, Integer> applied(@Nullable CompoundTag mods) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (mods == null) return out;
        for (String k : mods.keySet()) {
            String name = k.startsWith(PREFIX) ? k.substring(PREFIX.length()) : k;
            if (name.equals("basic_modifier")) continue;
            int n = mods.getIntOr(k, 0);
            if (n > 0) out.put(name.toUpperCase(Locale.ROOT), n);
        }
        return out;
    }

    /** The applied modifiers of a Dungeon Key item. */
    static Map<String, Integer> applied(ItemStack key) {
        Tag t = DrItem.get(key, DrTags.DUNGEON_MODIFIERS);
        return applied(t instanceof CompoundTag c ? c : null);
    }

    /** The modifier items of {@code stacks}, per dungeon tier: type to total count. */
    static Map<Integer, Map<String, Integer>> modifiersByTier(Iterable<ItemStack> stacks) {
        Map<Integer, Map<String, Integer>> out = new TreeMap<>();
        for (ItemStack st : stacks) {
            if (st.isEmpty() || !DUNGEON_MODIFIER.equals(tag(st, DrTags.TYPE))) continue;
            int tier = PastRuns.tierOf(tag(st, DrTags.DUNGEON_TYPE).replace('_', ' '));
            if (tier > 0)
                out.computeIfAbsent(tier, t -> new LinkedHashMap<>())
                        .merge(modifierType(st), st.getCount(), Integer::sum);
        }
        return out;
    }

    /** The bag's modifiers and Dungeon Keys of dungeon {@code tier}. */
    static Bag bag(Minecraft mc, int tier) {
        if (mc.player == null) return new Bag(Map.of(), List.of());
        Inventory inv = mc.player.getInventory();
        List<ItemStack> stacks = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize(); i++) stacks.add(inv.getItem(i));
        List<Map<String, Integer>> keys = new ArrayList<>();
        for (ItemStack st : stacks)
            if (!st.isEmpty()
                    && DUNGEON_KEY.equals(tag(st, DrTags.TYPE))
                    && PastRuns.tierOf(tag(st, DrTags.DUNGEON_TYPE).replace('_', ' ')) == tier) keys.add(applied(st));
        return new Bag(modifiersByTier(stacks).getOrDefault(tier, Map.of()), keys);
    }

    /** Reads the open {@code Dungeons and Realms (n/m)} container into the {@link StorageStore}, a few times a second. */
    static void tickStorage() {
        Minecraft mc = Minecraft.getInstance();
        Screen s = mc.gui.screen();
        if (!(s instanceof AbstractContainerScreen<?> cs) || mc.player == null) return;
        String page = storagePage(s.getTitle().getString());
        if (page == null) return;
        long now = System.currentTimeMillis();
        if (now - storageAt < STORAGE_MS) return;
        storageAt = now;
        List<ItemStack> items = new ArrayList<>();
        boolean any = false;
        for (Slot slot : cs.getMenu().slots) {
            if (slot.container == mc.player.getInventory() || !slot.hasItem()) continue;
            any = true;
            items.add(slot.getItem());
        }
        // The items arrive after the window: an empty page is not read as "nothing stored".
        if (any) StorageStore.replacePage(page, modifiersByTier(items));
    }

    /** A DR tag of {@code st} as text, empty when the item does not carry it. */
    static String tag(ItemStack st, String key) {
        String v = DrItem.str(st, key);
        return v == null ? "" : v;
    }
}
