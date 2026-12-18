package com.drtheory.companion.platform.input;

import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.text.Legacy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

/**
 * The contents of an open container screen: every non-empty slot of the container side (not the player's inventory),
 * with its full item data. Read per poll, a few ticks after the screen opened (the contents arrive after it).
 *
 * @param title the screen's title as legacy {@code §}-coded text
 * @param screen the screen's class name
 * @param slotCount the number of slots of the menu, empty ones included
 * @param items the filled container slots, in slot order
 */
public record ContainerSnapshot(String title, String screen, int slotCount, List<SlotItem> items) {

    /**
     * One filled slot.
     *
     * @param index the slot's index in the menu
     * @param item the item in it
     */
    public record SlotItem(int index, ItemRecord item) {}

    public static ContainerSnapshot take(
            Screen s, AbstractContainerScreen<?> cs, net.minecraft.world.Container playerInventory) {
        List<SlotItem> items = new ArrayList<>();
        for (Slot slot : cs.getMenu().slots) {
            if (slot.container == playerInventory || !slot.hasItem()) continue;
            items.add(new SlotItem(slot.index, new ItemRecord(slot.getItem())));
        }
        return new ContainerSnapshot(
                Legacy.of(s.getTitle()),
                s.getClass().getName(),
                cs.getMenu().slots.size(),
                items);
    }
}
