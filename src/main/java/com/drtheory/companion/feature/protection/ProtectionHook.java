package com.drtheory.companion.feature.protection;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.smith.DialogState;
import com.drtheory.companion.feature.smith.DrDialogs;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The game side of {@link ProtectionGuard}: reads the click's situation off the open menu, asks the guard and says why on the action bar.
 * Also applies the {@link ItemLock}. Called from {@code MultiPlayerGameMode.handleContainerInput}, the one place every container click passes before its packet is built
 * (mouse, drag, number key, Q, and the clicks of our own modules), see MultiPlayerGameModeMixin.
 */
public final class ProtectionHook {

    private static final long MESSAGE_GAP_MS = 700;
    private static long lastMessage;

    /** Whether the click must be cancelled. */
    public static boolean blocks(int containerId, int slotNum, int buttonNum, ContainerInput input, Player player) {
        if (!Settings.MODULE_PROTECTION.get() || player == null) return false;
        AbstractContainerMenu menu = player.containerMenu;
        if (menu == null || menu.containerId != containerId || slotNum < 0 || slotNum >= menu.slots.size())
            return false;
        Minecraft mc = Minecraft.getInstance();
        boolean inventory = menu instanceof InventoryMenu;
        String title = mc.gui.screen() instanceof AbstractContainerScreen<?> s && s.getMenu() == menu
                ? s.getTitle().getString()
                : "";
        ProtectionGuard.Kind kind = ProtectionGuard.kindOf(inventory, title);
        Slot slot = menu.getSlot(slotNum);
        ItemStack carried = menu.getCarried();
        int hb = ProtectionGuard.swapIndex(input, buttonNum);
        ProtectionGuard.Result r = ProtectionGuard.check(
                kind,
                slotNum,
                ProtectionGuard.isPlayerSlot(slot.container, player.getInventory()),
                input,
                carried.isEmpty() ? null : DrItem.str(carried, DrTags.TYPE),
                seen(carried),
                seen(slot.getItem()),
                hb < 0 ? ProtectionGuard.Seen.NONE : seen(player.getInventory().getItem(hb)),
                kind.guarded() && menu.slots.size() > ProtectionGuard.ITEM_SLOT
                        ? seen(menu.getSlot(ProtectionGuard.ITEM_SLOT).getItem())
                        : ProtectionGuard.Seen.NONE);
        if (r.verdict() == ProtectionGuard.Verdict.ALLOW) {
            if (!ItemLock.on()
                    || !ItemLock.blocksClick(
                            kind,
                            slotNum,
                            ProtectionGuard.isPlayerSlot(slot.container, player.getInventory()),
                            input,
                            carried.isEmpty() ? null : DrItem.str(carried, DrTags.TYPE),
                            hb < 0 ? null : typeOf(player.getInventory().getItem(hb)),
                            !slot.getItem().isEmpty(),
                            ProtectionGuard.isModifier(typeOf(slot.getItem())))) return false;
            warnLock();
            return true;
        }
        warn(r.name());
        return true;
    }

    private static String typeOf(ItemStack st) {
        return st.isEmpty() ? null : DrItem.str(st, DrTags.TYPE);
    }

    /** Whether a dialog click ({@code dr:dialog} payload as printed) must be cancelled: Augment / Imprint on a protected picked item. */
    public static boolean blocksDialogClick(String payload) {
        if (!Settings.MODULE_PROTECTION.get()) return false;
        DialogState.Shown s = DialogState.current();
        if (s == null) return false;
        String key = DrDialogs.clickKey(payload);
        DrDialogs.Kind kind = s.kindOf(key);
        if (ItemLock.on() && ItemLock.blocksDialog(kind, s.title(), key, s.yesKey())) {
            warnLock();
            return true;
        }
        if (s.item().isEmpty()) return false;
        if (!ProtectionGuard.dialogBlocks(kind, ProtectionStore.isProtected(s.item()))) return false;
        warn(s.item().getHoverName().getString());
        return true;
    }

    /** Whether an outgoing packet must be cancelled: a {@code dr:dialog} click that {@link #blocksDialogClick} stops. */
    public static boolean blocksSend(Packet<?> p) {
        return p instanceof ServerboundCustomClickActionPacket c
                && "dr:dialog".equals(c.id().toString())
                && blocksDialogClick(c.payload().map(String::valueOf).orElse(null));
    }

    private static ProtectionGuard.Seen seen(ItemStack st) {
        return st.isEmpty()
                ? ProtectionGuard.Seen.NONE
                : new ProtectionGuard.Seen(st.getHoverName().getString(), ProtectionStore.isProtected(st));
    }

    /** The item lock's refusal on the action bar, with the same gap as {@link #warn}. */
    public static void warnLock() {
        long now = System.currentTimeMillis();
        if (now - lastMessage < MESSAGE_GAP_MS) return;
        lastMessage = now;
        Minecraft.getInstance().gui.hud.setOverlayMessage(Component.literal("§c" + ItemLock.MESSAGE), false);
    }

    /** "Protected: name" on the action bar, at most once per {@link #MESSAGE_GAP_MS} (a drag or a held key repeats clicks). */
    public static void warn(String name) {
        long now = System.currentTimeMillis();
        if (now - lastMessage < MESSAGE_GAP_MS) return;
        lastMessage = now;
        Minecraft.getInstance().gui.hud.setOverlayMessage(Component.literal("§cProtected: " + name), false);
    }

    private ProtectionHook() {}
}
