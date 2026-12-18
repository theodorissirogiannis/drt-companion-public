package com.drtheory.companion.feature.protection;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.smith.DrDialogs;
import net.minecraft.world.inventory.ContainerInput;

/**
 * The item lock (Settings, Protection): while it is on, nothing may change or destroy any item, marked or not. The pure decisions
 * are here (everything is passed in); {@link ProtectionHook} reads the game and cancels what they refuse, before any packet is built:
 * <ul>
 *   <li>an orb, affix or enchant scroll (not a protection scroll, not a repair scrap) put onto an item, by any click, drag or number key;</li>
 *   <li>the old chest smiths' and the Enchanter's action slot 22;</li>
 *   <li>the button (slot 7) of "Merchant - Scrap Gear" and "Merchant - Exchange Trinkets";</li>
 *   <li>the smiths' and Enchanter's dialog answers Augment, Imprint and Remove Imprint, whatever item is picked;</li>
 *   <li>the confirm of the "Destroy Item" dialog.</li>
 * </ul>
 */
public final class ItemLock {

    /** The button slot of the scrap and trinket merchants' screens. */
    public static final int MERCHANT_BUTTON = 7;

    public static final String DESTROY_DIALOG = "Destroy Item";

    /** The action-bar line for a refused click. */
    public static final String MESSAGE = "Item lock is on — turn it off in Protection";

    /** Whether the lock is on (the Protection module must be on too). */
    public static boolean on() {
        return Settings.ITEM_LOCK.get();
    }

    /** Whether a dr:type is applied by dropping it on an item and changes it: orbs, affixes and enchant scrolls (a protection scroll protects). */
    public static boolean changesItems(String type) {
        return ProtectionGuard.isModifier(type) && !"PROTECTION_SCROLL".equals(type);
    }

    /**
     * Whether a container click is refused. {@code clickedItem} says the clicked slot holds an item and {@code clickedModifier} that this
     * item is itself an orb, affix or scroll (stacks of them may be merged and moved). {@code hotbarType} is the dr:type of the stack a
     * number key swaps in (null for any other click).
     */
    public static boolean blocksClick(
            ProtectionGuard.Kind screen,
            int slot,
            boolean playerSlot,
            ContainerInput input,
            String carriedType,
            String hotbarType,
            boolean clickedItem,
            boolean clickedModifier) {
        if (slot < 0) return false;
        if (!playerSlot) {
            if ((screen == ProtectionGuard.Kind.SCRAP_MERCHANT || screen == ProtectionGuard.Kind.TRINKET_MERCHANT)
                    && slot == MERCHANT_BUTTON) return true;
            if (screen.guarded() && slot == ProtectionGuard.ACTION_SLOT) return true;
        }
        if (!clickedItem || clickedModifier) return false;
        return changesItems(carriedType) || (input == ContainerInput.SWAP && changesItems(hotbarType));
    }

    /**
     * Whether a dialog answer is refused: Augment, Imprint or Remove Imprint of the smiths and the Enchanter (any picked item), and the
     * confirm of the Destroy Item dialog. {@code key} is the answer's {@code dr_click}, {@code yesKey} the dialog's confirm button's.
     */
    public static boolean blocksDialog(DrDialogs.Kind kind, String title, String key, String yesKey) {
        if (kind != null && kind.modifiesItem()) return true;
        return title != null && DESTROY_DIALOG.equals(title.trim()) && key != null && key.equals(yesKey);
    }

    private ItemLock() {}
}
