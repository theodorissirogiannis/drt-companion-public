package com.drtheory.companion.feature.protection;

import static com.drtheory.companion.ui.PanelDraw.PAD;
import static com.drtheory.companion.ui.PanelDraw.W;
import static com.drtheory.companion.ui.PanelDraw.button;
import static com.drtheory.companion.ui.PanelDraw.small;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.platform.Screens;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.PanelDraw;
import com.drtheory.companion.ui.PanelGroup;
import com.drtheory.companion.ui.PanelHits;
import com.drtheory.companion.ui.PanelLayer;
import com.drtheory.companion.ui.PanelLayout;
import com.drtheory.companion.ui.PressMask;
import com.drtheory.companion.ui.SidePanel;
import com.drtheory.companion.ui.Theme;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Protection module: a collapsible panel (barrier icon) in the survival inventory to mark items as protected and to list / unprotect them.
 * What protection does is {@link ProtectionGuard}, hooked in {@code MultiPlayerGameModeMixin}; this class
 * only edits {@link ProtectionStore}, and outlines protected slots in every container screen ({@link #outline}).
 */
public final class ProtectionModule {

    /** The id in {@link PanelLayout#PANELS}. */
    public static final String ID = "protection";

    private static final int HANDLE_W = PanelLayout.HANDLE_W,
            HANDLE_H = PanelLayout.HANDLE_H,
            LIST_ROW = 17,
            PANEL_H = 210,
            FIXED_H = 17 + 22 + 14 + 14 + 22;
    private static final int RED = 0xFFDC2626;

    private enum Mode {
        NONE,
        PROTECT,
        UNPROTECT
    }

    private static Mode mode = Mode.NONE;
    private static String message = "";
    private static int scroll, px, py, ph, swallowedPress;
    private static boolean panelShown, drawn;
    private static final PanelHits HITS = new PanelHits();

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

    private static PanelGroup.State panelState(PanelLayout.Ctx c) {
        boolean room = PanelLayout.panelRect(c.w(), c.h(), c.left(), Math.min(PANEL_H, c.h() - 8)) != null;
        return new PanelGroup.State(enabled() && !c.inShop(), collapsed(), room);
    }

    /** Adds the panel to the shared side-panel group ({@link PanelLayout#PANELS}); no Fabric needed. */
    public static void registerPanel() {
        PanelLayout.PANELS.register(ID, 2, ProtectionModule::panelState, ProtectionModule::collapse);
    }

    public static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof InventoryScreen)) return;
            PanelLayer.set(screen, "protection", (s, g, mx, my, pt) -> {
                if (!enabled()) {
                    drawn = false;
                    return;
                }
                render(s, g, mx, my);
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> {
                if (!enabled()) return true;
                boolean ours = click(s, e.x(), e.y(), e.button());
                swallowedPress = PressMask.press(swallowedPress, e.button(), ours);
                return !ours;
            });
            // A swallowed press must have its release swallowed too (a release the game handles with a stack on the
            // cursor is a click).
            ScreenMouseEvents.allowMouseRelease(screen).register((s, e) -> {
                boolean was = PressMask.swallows(swallowedPress, e.button());
                swallowedPress = PressMask.release(swallowedPress, e.button());
                return !enabled() || !was;
            });
            ScreenMouseEvents.allowMouseDrag(screen).register((s, e, dx, dy) -> !enabled() || !inPanel(e.x(), e.y()));
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, sx, sy) -> {
                if (!enabled() || !panelShown || !inPanel(mx, my)) return true;
                scroll = Math.max(0, scroll - (int) Math.signum(sy));
                return false;
            });
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, e) -> {
                if (enabled() && drawn && mode != Mode.NONE && e.key() == 256) {
                    mode = Mode.NONE;
                    return false;
                } // Esc cancels marking first
                return true;
            });
            ScreenEvents.remove(screen).register(s -> {
                drawn = panelShown = false;
                mode = Mode.NONE;
                swallowedPress = 0;
            });
        });
    }

    // ------------------------------------------------------------------ slot outline

    /** A barrier-red outline around a slot holding a protected item; {@code x}, {@code y} are the slot's own coordinates. */
    public static void outline(GuiGraphicsExtractor g, ItemStack st, int x, int y) {
        if (!Settings.MODULE_PROTECTION.get() || st.isEmpty() || !ProtectionStore.isProtected(st)) return;
        g.fill(x - 1, y - 1, x + 17, y, RED);
        g.fill(x - 1, y + 16, x + 17, y + 17, RED);
        g.fill(x - 1, y, x, y + 16, RED);
        g.fill(x + 16, y, x + 17, y + 16, RED);
        g.fill(x, y, x + 16, y + 16, 0x30DC2626);
    }

    // ------------------------------------------------------------------ panel

    private static void hit(int x, int y, int w, int h, String key) {
        HITS.add(x, y, w, h, key);
    }

    private static boolean inPanel(double mx, double my) {
        return drawn && mx >= px && mx < px + (panelShown ? W : HANDLE_W) && my >= py && my < py + ph;
    }

    private static void render(Screen s, GuiGraphicsExtractor g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        HITS.clear();
        int left = Screens.left(s), top = Screens.top(s);
        PanelLayout.Ctx ctx = PanelLayout.ctx(s);
        String open = PanelLayout.PANELS.expanded(ctx);
        if (open != null && !ID.equals(open) && !collapsed()) setCollapsed(true); // only one panel is open
        if (!PanelLayout.PANELS.visible(
                ID, ctx)) { // another panel is expanded: nothing of ours shows or answers clicks
            drawn = panelShown = false;
            return;
        }
        drawn = true;
        if (!ID.equals(open)) {
            panelShown = false;
            int[] hp = PanelLayout.handle(PanelLayout.PANELS.handleSlot(ID, ctx), s.width, s.height, left, top);
            SidePanel.handle(
                    g,
                    font,
                    hp[0],
                    hp[1],
                    SidePanel.overHandle(mx, my, hp[0], hp[1]),
                    RED,
                    "§f»",
                    new ItemStack(Items.BARRIER));
            px = hp[0];
            py = hp[1];
            ph = HANDLE_H;
            hit(hp[0], hp[1], HANDLE_W, HANDLE_H, "expand");
            return;
        }
        panelShown = true;
        PanelLayout.Rect r = PanelLayout.panelRect(s.width, s.height, left, Math.min(PANEL_H, s.height - 8));
        px = r.x();
        py = r.y();
        ph = r.h();
        int x = px, y = py;
        List<ProtectionStore.Entry> items = ProtectionStore.entries();
        String status = mode == Mode.PROTECT
                ? "§eclick an item"
                : mode == Mode.UNPROTECT ? "§eclick a protected item" : "§7" + items.size() + " protected";
        PanelDraw.header(g, font, x, y, ph, "PROTECTION", status, 16);
        SidePanel.collapseButton(g, font, x, y, mx, my, HITS);
        y += 17;

        int hw = (W - 2 * PAD - 4) / 2;
        button(g, font, x + PAD, y, hw, mode == Mode.PROTECT ? "§eCancel" : "Mark item", mx, my);
        hit(x + PAD, y, hw, 11, "mark");
        button(g, font, x + PAD + hw + 4, y, hw, mode == Mode.UNPROTECT ? "§eCancel" : "Unprotect", mx, my);
        hit(x + PAD + hw + 4, y, hw, 11, "unprotect");
        y += 14;
        button(
                g,
                font,
                x + PAD,
                y,
                W - 2 * PAD,
                ItemLock.on() ? "§cItem lock: ON (click to turn off)" : "Item lock: off",
                mx,
                my);
        hit(x + PAD, y, W - 2 * PAD, 11, "lock");
        y += 14;
        PanelDraw.fitLabel(
                g,
                font,
                message.isEmpty() ? "§8Protected items refuse orbs, affixes and scrolls" : message,
                x + PAD + 2,
                y + 1,
                W - 2 * PAD - 4,
                0.65F);
        y += 11;

        int rows = Math.max(1, (ph - FIXED_H - 5) / LIST_ROW);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, items.size() - rows)));
        g.fill(x + PAD, y, x + W - PAD, y + rows * LIST_ROW, 0x40000000);
        if (items.isEmpty()) small(g, font, "§8no protected items", x + PAD + 4, y + 4, 0.7F);
        for (int i = 0; i < rows && scroll + i < items.size(); i++) {
            ProtectionStore.Entry e = items.get(scroll + i);
            int ry = y + i * LIST_ROW;
            ItemStack icon = ItemSnbt.decode(e.snbt());
            boolean xHov = mx >= x + W - PAD - 13 && mx < x + W - PAD - 2 && my >= ry + 3 && my < ry + 14;
            boolean rowHov = mx >= x + PAD && mx < x + W - PAD - 13 && my >= ry && my < ry + LIST_ROW;
            if (rowHov) g.fill(x + PAD, ry, x + W - PAD, ry + LIST_ROW, Theme.HOVER);
            g.item(icon.isEmpty() ? new ItemStack(Items.BARRIER) : icon, x + PAD + 1, ry);
            small(
                    g,
                    font,
                    FitText.cut(font, e.name(), (int) ((W - 2 * PAD - 38) / 0.75F)),
                    x + PAD + 20,
                    ry + 4,
                    0.75F);
            g.fill(x + W - PAD - 13, ry + 3, x + W - PAD - 2, ry + 14, xHov ? 0xFFDC2626 : 0x80263040);
            small(g, font, "✕", x + W - PAD - 11, ry + 5, 0.75F);
            hit(x + W - PAD - 13, ry + 3, 11, 11, "del:" + (scroll + i));
            if (rowHov) {
                if (icon.isEmpty()) g.setTooltipForNextFrame(font, Component.literal(e.name()), mx, my);
                else g.setTooltipForNextFrame(font, icon, mx, my);
            }
        }
        y += rows * LIST_ROW + 3;
        PanelDraw.fitLabel(
                g,
                font,
                "§8Mark: left-click an item (right-click or Esc cancels)",
                x + PAD + 2,
                y,
                W - 2 * PAD - 4,
                0.6F);
    }

    // ------------------------------------------------------------------ clicks

    /** Returns true when the click was ours (swallowed). */
    private static boolean click(Screen s, double mx, double my, int button) {
        if (!drawn) return false;
        if (inPanel(mx, my)) {
            if (button != InputConstants.MOUSE_BUTTON_LEFT) return true; // other buttons do nothing over the panel
            String key = HITS.keyAt(mx, my);
            if (key != null) {
                action(key);
                return true;
            }
            return true; // inside the panel: never click through to the inventory
        }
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

    private static void action(String k) {
        if (k.equals("collapse")) collapse();
        else if (k.equals("expand")) {
            setCollapsed(false);
            PanelLayout.PANELS.collapseOthers(ID); // only one panel is open
        } else if (k.equals("mark")) {
            mode = mode == Mode.PROTECT ? Mode.NONE : Mode.PROTECT;
            message = "";
        } else if (k.equals("lock")) {
            Settings.ITEM_LOCK.set(!ItemLock.on());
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
        }
    }

    private ProtectionModule() {}
}
