package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.Chaos;
import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.text.Legacy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * What the Orbing module reads from the player's inventory menu (Minecraft glue): the slots of the main inventory and
 * hotbar, where the marked item is, what is on the cursor, how many orbs there are and the marked stack's parsed lines.
 */
public final class OrbInventory {

    private static final int FIRST_INV = 9, LAST_INV = 44; // InventoryMenu: main 9..35, hotbar 36..44

    /** The menu slots of the main inventory and the hotbar. */
    private static final int[] INV_SLOTS = new int[LAST_INV - FIRST_INV + 1];

    /** The inventory slot numbers (a copy). */
    static int[] invSlots() {
        return INV_SLOTS.clone();
    }

    static {
        for (int i = 0; i < INV_SLOTS.length; i++) INV_SLOTS[i] = FIRST_INV + i;
    }

    private static long countAt;
    private static int countCache;
    private static OrbType countType;
    private static ItemStack parsedFor;
    private static OrbType parsedType;
    private static OrbItem parsed;
    private static long parsedAt;

    private OrbInventory() {}

    public static InventoryMenu menu() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? null : mc.player.inventoryMenu;
    }

    static String dupe(ItemStack st) {
        return st.isEmpty() ? null : DrItem.str(st, DrTags.DUPE);
    }

    /** The slot holding the item with dupe id {@code markedDupe}: {@code cached} if it still does, else a search, or -1. */
    static int findMarked(InventoryMenu m, String markedDupe, int cached) {
        if (OrbRun.markable(cached)
                && cached < m.slots.size()
                && markedDupe.equals(dupe(m.getSlot(cached).getItem()))) return cached;
        for (int i : INV_SLOTS) {
            if (markedDupe.equals(dupe(m.getSlot(i).getItem()))) return i;
        }
        return -1;
    }

    /** Whether the item was chaosed: DR refuses every orb on it ({@link Chaos}: the item flag or the "Chaotic" lore line). */
    static boolean chaosed(ItemStack st) {
        if (st.isEmpty()) return false;
        List<String> lore = new ArrayList<>();
        ItemLore l = st.get(DataComponents.LORE);
        if (l != null) for (Component line : l.lines()) lore.add(Strip.strip(Legacy.of(line)));
        return Chaos.chaosed(DrItem.num(st, DrTags.ITEM_FLAGS, 0), lore);
    }

    static boolean isOrb(ItemStack st, OrbType t) {
        return !st.isEmpty() && OrbItem.orbType(st) == t;
    }

    static OrbRun.Cursor cursor(InventoryMenu m, OrbType type) {
        ItemStack c = m.getCarried();
        return c.isEmpty() ? OrbRun.Cursor.EMPTY : isOrb(c, type) ? OrbRun.Cursor.ORB : OrbRun.Cursor.OTHER;
    }

    static int orbSlot(InventoryMenu m, OrbType type) {
        return OrbRun.findOrbSlot(INV_SLOTS, i -> isOrb(m.getSlot(i).getItem(), type));
    }

    /** Orbs of {@code type} in the inventory and on the cursor (re-counted at most every 250 ms). */
    static int orbCount(InventoryMenu m, OrbType type, boolean force) {
        long now = System.currentTimeMillis();
        if (!force && countType == type && now - countAt < 250) return countCache;
        int n = 0;
        for (int i : INV_SLOTS) {
            ItemStack st = m.getSlot(i).getItem();
            if (isOrb(st, type)) n += st.getCount();
        }
        if (isOrb(m.getCarried(), type)) n += m.getCarried().getCount();
        countAt = now;
        countType = type;
        return countCache = n;
    }

    static ItemStack carried() {
        InventoryMenu m = menu();
        return m == null ? ItemStack.EMPTY : m.getCarried();
    }

    static boolean carriedOrb() {
        ItemStack c = carried();
        return !c.isEmpty() && (OrbItem.orbType(c) != null || PlanItemReader.isPlannerOrb(c));
    }

    static String describe(ItemStack st) {
        return st.isEmpty() ? "empty" : st.getCount() + "x " + st.getHoverName().getString();
    }

    /** The marked stack's lines for {@code type}, re-parsed when the stack object changes or every 500 ms. */
    static OrbItem parsed(ItemStack st, OrbType type) {
        long now = System.currentTimeMillis();
        if (st != parsedFor || type != parsedType || now - parsedAt > 500) {
            parsed = OrbItem.of(st, type);
            parsedFor = st;
            parsedType = type;
            parsedAt = now;
        }
        return parsed;
    }
}
