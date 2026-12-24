package com.drtheory.companion.feature.protection;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.platform.Screens;
import com.drtheory.companion.ui.PanelGroup;
import com.drtheory.companion.ui.PanelLayout;
import com.drtheory.companion.ui.PressMask;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Protection module: a collapsible panel (barrier icon) in the survival inventory to mark items as protected and to list / unprotect them.
 * What protection does is {@link ProtectionGuard}, hooked in {@code MultiPlayerGameModeMixin}; this class
 * only edits {@link ProtectionStore}, and outlines protected slots in every container screen ({@link #outline}).
 */
public final class ProtectionModule {

    /** The id in {@link PanelLayout#PANELS}. */
    public static final String ID = "protection";

    private enum Mode {
        NONE,
        PROTECT,
        UNPROTECT
    }

    private static Mode mode = Mode.NONE;
    private static String message = "";
    private static int scroll, swallowedPress;

    public static boolean enabled() {
        return Settings.MODULE_PROTECTION.get();
    }

    public static boolean collapsed() {
        return CompanionConfig.getBool("protection", "collapsed", true);
    }

    public static void setCollapsed(boolean v) {
        CompanionConfig.setBool("protection", "collapsed", v);
    }

    /** Collapses the panel (another one opened in its place). */
    private static void collapse() {
        mode = Mode.NONE;
        setCollapsed(true);
    }

    /** The frame's state for {@link PanelLayout#PANELS}: the host places the panel (or its tab), so there is always room. */
    static PanelGroup.State panelState(PanelLayout.Ctx c) {
        return new PanelGroup.State(enabled() && !c.inShop(), collapsed(), true);
    }

    /** Adds the panel to the shared side-panel group ({@link PanelLayout#PANELS}): only one panel is open. */
    public static void registerPanel() {
        PanelLayout.PANELS.register(ID, 2, ProtectionModule::panelState, ProtectionModule::collapse);
    }

    public static void init(ModuleContext ctx) {
        ctx.ui().contribute(ProtectionSidePanel.contribution());
        ctx.screens().afterInit("protection-panel", (screen, in) -> {
            if (!(screen instanceof InventoryScreen)) return;
            in.allowClick((s, e) -> {
                if (!enabled()) return true;
                boolean ours = click(s, e.x(), e.y(), e.button());
                swallowedPress = PressMask.press(swallowedPress, e.button(), ours);
                return !ours;
            });
            // A swallowed press must have its release swallowed too (a release the game handles with a stack on the
            // cursor is a click). The panel's own presses are swallowed with their release by the UI host.
            in.allowRelease((s, e) -> {
                boolean was = PressMask.swallows(swallowedPress, e.button());
                swallowedPress = PressMask.release(swallowedPress, e.button());
                return !enabled() || !was;
            });
            in.allowKey((s, e) -> {
                if (enabled() && mode != Mode.NONE && e.key() == InputConstants.KEY_ESCAPE) {
                    mode = Mode.NONE;
                    return false;
                } // Esc cancels marking first
                return true;
            });
            in.onRemove(() -> {
                mode = Mode.NONE;
                swallowedPress = 0;
            });
        });
    }

    // ------------------------------------------------------------------ panel

    /** Whether the panel shows on {@code s}: on, and no other panel of the group is open. */
    static boolean visible(Screen s) {
        PanelLayout.Ctx c = PanelLayout.ctx(s);
        return enabled() && PanelLayout.PANELS.visible(ID, c, c.tabsStay());
    }

    /** What the panel shows now. */
    static ProtectionSidePanel.View view() {
        List<ProtectionStore.Entry> items = ProtectionStore.entries();
        String status = mode == Mode.PROTECT
                ? "§eclick an item"
                : mode == Mode.UNPROTECT ? "§eclick a protected item" : "§7" + items.size() + " protected";
        scroll = ProtectionSidePanel.clampScroll(scroll, items.size());
        return new ProtectionSidePanel.View(
                collapsed(),
                status,
                mode == Mode.PROTECT,
                mode == Mode.UNPROTECT,
                ItemLock.on(),
                message,
                items.stream().map(ProtectionStore.Entry::name).toList(),
                items.stream().map(ProtectionStore.Entry::snbt).toList(),
                scroll);
    }

    /** The wheel moved the list by {@code rows} (negative: up). */
    static void scrollBy(int rows) {
        scroll = Math.max(0, scroll + rows);
    }

    // ------------------------------------------------------------------ clicks

    /** Returns true when the click was ours (swallowed). */
    private static boolean click(Screen s, double mx, double my, int button) {
        if (mode == Mode.NONE) return false;
        Mode m = mode;
        mode = Mode.NONE; // one click, then back to normal; a right click only cancels
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return true;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return true;
        AbstractContainerMenu menu = mc.player.containerMenu;
        int left = Screens.left(s), top = Screens.top(s);
        for (Slot sl : menu.slots) {
            if (!sl.isActive()) continue;
            if (mx >= left + sl.x - 1 && mx < left + sl.x + 17 && my >= top + sl.y - 1 && my < top + sl.y + 17) {
                apply(m, sl.getItem());
                break;
            }
        }
        return true; // swallowed: the item is not picked up
    }

    private static void apply(Mode m, ItemStack st) {
        if (st.isEmpty()) {
            message = "§cNo item there";
            return;
        }
        String name = st.getHoverName().getString();
        String d = ProtectionStore.dupe(st);
        if (d == null) {
            message = "§cThat item has no dupe id";
            return;
        }
        if (m == Mode.PROTECT) {
            ProtectionStore.add(st);
            message = "§aProtected " + name;
        } else if (ProtectionStore.isProtected(d)) {
            ProtectionStore.remove(d);
            message = "§eUnprotected " + name;
        } else message = "§7" + name + " was not protected";
    }

    /** A panel button; false for a key the panel does not have. */
    static boolean press(String k) {
        if (k.equals("collapse")) collapse();
        else if (k.equals("expand")) {
            setCollapsed(false);
            PanelLayout.PANELS.collapseOthers(ID); // only one panel is open
        } else if (k.equals("mark")) {
            mode = mode == Mode.PROTECT ? Mode.NONE : Mode.PROTECT;
            message = "";
        } else if (k.equals("lock")) {
            ProtectionSettings.ITEM_LOCK.set(!ItemLock.on());
            message = ItemLock.on() ? "§cLocked: no item can be changed" : "§eItem lock off";
        } else if (k.equals("unprotect")) {
            mode = mode == Mode.UNPROTECT ? Mode.NONE : Mode.UNPROTECT;
            message = "";
        } else if (k.startsWith("del:")) {
            List<ProtectionStore.Entry> items = ProtectionStore.entries();
            int i = Integer.parseInt(k.substring(4));
            if (i >= 0 && i < items.size()) {
                message = "§eUnprotected " + items.get(i).name();
                ProtectionStore.remove(items.get(i).dupe());
            }
        } else return false;
        return true;
    }

    private ProtectionModule() {}
}
