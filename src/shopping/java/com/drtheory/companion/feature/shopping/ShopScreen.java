package com.drtheory.companion.feature.shopping;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;
import net.minecraft.world.item.ItemStack;

/** What a container screen is: a player shop or not, whose, and which slots are stock. Pure apart from the stack adapter. */
public final class ShopScreen {

    private static final String[] SUFFIXES = {"'s Shop", "’s Shop"};
    /** The last container row holds the owner controls (history, title, effect, remove, open/close). */
    public static final int CONTROL_SLOTS = 9;

    /** One stocked item and the container slot it sits in. */
    public record Stock(int slot, ShopItem item, ItemStack stack) {
        public Stock(int slot, ShopItem item) {
            this(slot, item, null);
        }
    }

    private static String suffix(String title) {
        if (title == null) return null;
        String t = title.strip();
        for (String s : SUFFIXES) if (t.endsWith(s)) return s;
        return null;
    }

    /** "<Name>'s Shop" (not "'s Shop History"). */
    public static boolean isShopTitle(String title) {
        return suffix(title) != null;
    }

    /** The owner from the title, or null when it is not a shop title. */
    public static String owner(String title) {
        String s = suffix(title);
        return s == null ? null : title.strip().substring(0, title.strip().length() - s.length());
    }

    /** Slots 0 until this are stock: everything above the last container row. */
    public static int stockSlots(int containerSize) {
        return Math.max(0, containerSize - CONTROL_SLOTS);
    }

    /**
     * Whether the container has synced: the last row holds the owner controls, so any item there means the server's contents arrived. Then an
     * empty stock is a real empty shop, not the empty pre-sync state.
     */
    public static boolean controlsArrived(int containerSize, IntPredicate slotHasItem) {
        for (int i = Math.max(0, containerSize - CONTROL_SLOTS); i < containerSize; i++)
            if (slotHasItem.test(i)) return true;
        return false;
    }

    /** A player shop: a shop title and at least one item with {@code dr:price} (NPC vendors and menus have none). */
    public static boolean isPlayerShop(String title, List<ShopItem> items) {
        if (!isShopTitle(title)) return false;
        for (ShopItem it : items) if (it != null && it.hasPrice()) return true;
        return false;
    }

    /** Parses the container's own slots (not the player inventory): every priced DR item in the stock range, empty slots skipped. */
    public static List<Stock> stock(List<ItemStack> containerSlots) {
        List<Stock> out = new ArrayList<>();
        int n = stockSlots(containerSlots.size());
        for (int i = 0; i < n; i++) {
            ItemStack st = containerSlots.get(i);
            if (st == null || st.isEmpty()) continue;
            ShopItem it = ShopItem.of(st);
            if (it != null && it.hasPrice()) out.add(new Stock(i, it, st.copy()));
        }
        return out;
    }

    private ShopScreen() {}
}
