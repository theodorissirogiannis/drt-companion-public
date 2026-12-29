package com.drtheory.companion.feature.droprates;

import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.jspecify.annotations.Nullable;

/**
 * The game side of the sampler: reads the open container into a {@link Snapshot} and clicks the level and rarity items. The only
 * clicks it makes are a left or right PICKUP on slot 47 or 48 of the open container; anything else is refused.
 */
final class GameEnv implements Sampler.Env {

    /** The page's own slots; the player's inventory below them is not read. */
    private static final int PAGE_SLOTS = 54;

    /** The open container as a snapshot, or null when the screen is not a container whose title ends like a page ("(1/1)"). */
    static @Nullable Snapshot read() {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return null;
        String title = Strip.strip(screen.getTitle().getString()).trim();
        if (!title.endsWith(")")) return null;
        AbstractContainerMenu menu = screen.getMenu();
        if (menu.slots.size() < PAGE_SLOTS) return null;
        List<SlotView> slots = new ArrayList<>(PAGE_SLOTS);
        for (int i = 0; i < PAGE_SLOTS; i++) slots.add(view(menu.slots.get(i).getItem()));
        return new Snapshot(title, slots, menu.getCarried().isEmpty());
    }

    private static SlotView view(ItemStack st) {
        if (st.isEmpty()) return SlotView.EMPTY;
        List<String> lore = new ArrayList<>();
        ItemLore l = st.get(DataComponents.LORE);
        if (l != null) for (Component c : l.lines()) lore.add(Strip.strip(c.getString()));
        String dupe = DrTags.str(DrItem.raw(st), DrTags.DUPE, DrTags.Order.DR_ITEM);
        return new SlotView(
                BuiltInRegistries.ITEM.getKey(st.getItem()).getPath(),
                Strip.strip(st.getHoverName().getString()),
                lore,
                dupe == null ? "" : dupe);
    }

    @Override
    public void click(int slot, int button) {
        Minecraft mc = Minecraft.getInstance();
        if (slot != Page.LEVEL_SLOT && slot != Page.RARITY_SLOT || button < 0 || button > 1) return;
        if (mc.gameMode == null || mc.player == null) return;
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
        mc.gameMode.handleContainerInput(screen.getMenu().containerId, slot, button, ContainerInput.PICKUP, mc.player);
    }

    @Override
    public long now() {
        return System.currentTimeMillis();
    }
}
