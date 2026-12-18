package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.shopping.model.ShopPanelLayout;
import com.drtheory.companion.feature.shopping.model.ShopPanelState;
import com.drtheory.companion.platform.Displays;
import com.drtheory.companion.platform.Screens;
import com.drtheory.companion.platform.input.EntitySnapshot;
import com.drtheory.companion.ui.PanelGroup;
import com.drtheory.companion.ui.PanelLayer;
import com.drtheory.companion.ui.PanelLayout;
import com.drtheory.companion.ui.PressMask;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Shopping module: a collapsible panel with a gem handle.
 * <ul>
 * <li>In the survival inventory it edits the flags: the list, then Add flag -> category -> filters (tiers, rarities, subtype,
 * variant, max price) -> Save. Flags persist in {@link ShopFlagStore}.</li>
 * <li>In a player shop (generic container whose title is "&lt;Name&gt;'s Shop" and that stocks priced DR items) it matches the stock
 * against the flags, outlines the hits in the container and lists them with price and flag. The scan repeats whenever the
 * container's contents or the flags change (the server's slot updates arrive after the screen opens).</li>
 * </ul>
 * The current visit is exposed as a {@link ShopVisit} ({@link #current}, {@link #addCloseListener}) for the found-item marker and
 * the price history. The panel takes the Orbing panel's place and only one of the two is open ({@link PanelLayout}).
 */
public final class ShoppingModule {

    private static final Consumer<ShopVisit> NONE = v -> {};

    // ---- the open screen
    private static Screen screen;
    private static boolean inShop;
    private static String owner;
    private static Vec3 openPos, plate, chest;
    private static String plateName;
    private static long openTime;
    private static ShopVisit visit;
    private static ShopVisit lastVisit;
    private static long lastVisitAt;
    private static int scanSig = Integer.MIN_VALUE, ticks;
    private static final List<Consumer<ShopVisit>> CLOSE_LISTENERS = new ArrayList<>();

    /** What the inventory panel shows (the page, the flag being edited, the scroll). */
    static final ShopPanelState PANEL = new ShopPanelState();

    /** The id in {@link PanelLayout#PANELS}. */
    public static final String ID = "shopping";

    private static int swallowedPress;

    /** The clicks' reach into the stores and the panel group. */
    private static final ShopPanelState.Env ENV = new ShopPanelState.Env() {
        @Override
        public List<ShopFlag> flags() {
            return ShopFlagStore.flags();
        }

        @Override
        public void putFlag(int index, ShopFlag flag) {
            ShopFlagStore.put(index, flag);
        }

        @Override
        public void removeFlag(int index) {
            ShopFlagStore.remove(index);
        }

        @Override
        public void clearMarkers() {
            ShopMarkerStore.clear();
        }

        @Override
        public void removeMarker(int index) {
            ShopMarkerStore.remove(index);
        }

        @Override
        public void setCollapsed(boolean inShop, boolean collapsed) {
            ShopSettings.setCollapsed(inShop, collapsed);
        }

        @Override
        public void collapseOthers() {
            PanelLayout.PANELS.collapseOthers(ID);
        }
    };

    /** The open shop's visit, else the one of a shop closed within {@code graceMs} (its Buy dialog replaces its screen), else null. */
    static ShopVisit recentVisit(long now, long graceMs) {
        if (visit != null) return visit;
        return lastVisit != null && now - lastVisitAt <= graceMs ? lastVisit : null;
    }

    /** The open shop's visit, or null (read by the panel's view). */
    static ShopVisit visit() {
        return visit;
    }

    static boolean inShop() {
        return inShop;
    }

    static String owner() {
        return owner;
    }

    public static boolean enabled() {
        return Settings.MODULE_SHOPPING.get();
    }

    /** Called when a player shop screen closes, with its last {@link ShopVisit} (not called for a shop that never stocked anything). */
    public static void addCloseListener(Consumer<ShopVisit> l) {
        CLOSE_LISTENERS.add(l == null ? NONE : l);
    }

    /** How many close listeners are registered (the wiring test). */
    public static int closeListeners() {
        return CLOSE_LISTENERS.size();
    }

    /** The frame's state for {@link PanelLayout#PANELS}. */
    static PanelLayout.Ctx ctx(Screen s) {
        int left = Screens.left(s);
        return new PanelLayout.Ctx(s.width, s.height, left, inShop, height(s));
    }

    private static PanelGroup.State panelState(PanelLayout.Ctx c) {
        boolean room = PanelLayout.panelRect(c.w(), c.h(), c.left(), Math.min(c.shopPanelH(), c.h() - 8)) != null;
        return new PanelGroup.State(enabled(), ShopSettings.collapsed(c.inShop()), room);
    }

    // ------------------------------------------------------------------ wiring

    /** Adds the panel to the shared side-panel group and tells the group how this module reads a frame's context; no Fabric needed. */
    public static void registerPanel() {
        PanelLayout.PANELS.register(ID, 1, ShoppingModule::panelState, () -> ShopSettings.setCollapsed(false, true));
        PanelLayout.ctxProvider(ShoppingModule::ctx);
    }

    public static void init() {
        ScreenEvents.AFTER_INIT.register((client, s, w, h) -> {
            if (s instanceof DialogScreen<?>) {
                PriceHelp.attach(s); // the box beside DR's Price dialog
                return;
            }
            boolean shop = s instanceof AbstractContainerScreen<?>
                    && !(s instanceof InventoryScreen)
                    && ShopScreen.isShopTitle(s.getTitle().getString());
            if (!(s instanceof InventoryScreen) && !shop) return;
            if (screen != s) open(s, shop); // a resize re-inits the same screen: keep the visit
            PanelLayer.set(s, "shopping", (sc, g, mx, my, pt) -> {
                if (!enabled()) {
                    ShoppingPanelView.hide();
                    return;
                }
                ShoppingPanelView.render(sc, g, mx, my);
            });
            ScreenMouseEvents.allowMouseClick(s).register((sc, e) -> {
                if (!enabled()) return true;
                if (ShoppingPanelView.filterField().click(e)
                        || ShoppingPanelView.priceField().click(e)
                        || ShoppingPanelView.minLevelField().click(e)
                        || ShoppingPanelView.maxLevelField()
                                .click(e)) { // typing into a box: the click is ours, and so is its release
                    swallowedPress = PressMask.press(swallowedPress, e.button(), true);
                    return false;
                }
                boolean ours = ShoppingPanelView.inPanel(e.x(), e.y());
                if (ours) click(e.x(), e.y(), e.button());
                swallowedPress = PressMask.press(swallowedPress, e.button(), ours);
                return !ours;
            });
            // A press swallowed over the panel must have its release swallowed too: with a stack on the cursor a
            // release outside
            // the container throws it (see the Orbing module).
            ScreenMouseEvents.allowMouseRelease(s).register((sc, e) -> {
                boolean was = PressMask.swallows(swallowedPress, e.button());
                swallowedPress = PressMask.release(swallowedPress, e.button());
                return !enabled() || !was;
            });
            ScreenMouseEvents.allowMouseDrag(s)
                    .register((sc, e, dx, dy) -> !enabled() || !ShoppingPanelView.inPanel(e.x(), e.y()));
            ScreenMouseEvents.allowMouseScroll(s).register((sc, mx, my, sx, sy) -> {
                if (!enabled() || !ShoppingPanelView.panelShown() || !ShoppingPanelView.inPanel(mx, my)) return true;
                PANEL.wheel(sy);
                return false;
            });
            ScreenKeyboardEvents.allowCharType(s)
                    .register((sc, e) -> !enabled()
                            || !(ShoppingPanelView.filterField().chr(e)
                                    || ShoppingPanelView.priceField().chr(e)
                                    || ShoppingPanelView.minLevelField().chr(e)
                                    || ShoppingPanelView.maxLevelField().chr(e)));
            ScreenKeyboardEvents.allowKeyPress(s)
                    .register((sc, e) -> !enabled()
                            || !(ShoppingPanelView.filterField().key(e)
                                    || ShoppingPanelView.priceField().key(e)
                                    || ShoppingPanelView.minLevelField().key(e)
                                    || ShoppingPanelView.maxLevelField().key(e)));
            ScreenEvents.remove(s).register(sc -> close());
        });
    }

    private static void open(Screen s, boolean shop) {
        close();
        screen = s;
        inShop = shop;
        PANEL.open();
        visit = null;
        scanSig = Integer.MIN_VALUE;
        ticks = 0;
        plate = null;
        plateName = null;
        chest = null;
        owner = shop ? ShopScreen.owner(s.getTitle().getString()) : null;
        Minecraft mc = Minecraft.getInstance();
        openPos = mc.player == null ? Vec3.ZERO : mc.player.position();
        openTime = System.currentTimeMillis();
        if (shop && owner != null && mc.level != null)
            ShopMarkerStore.unmark(owner, ShopMarkerStore.world(mc)); // opening a marked shop takes the mark off
        if (shop
                && mc.level != null
                && mc.hitResult instanceof BlockHitResult b
                && b.getType() == HitResult.Type.BLOCK
                && isChest(mc.level.getBlockState(b.getBlockPos()))) {
            chest = Vec3.atLowerCornerWithOffset(
                    b.getBlockPos(), 0.5, 1, 0.5); // the chest the player clicked: its top centre
        }
    }

    private static boolean isChest(BlockState st) {
        return st.getBlock() instanceof ChestBlock || st.getBlock() instanceof BarrelBlock;
    }

    private static void close() {
        ShopVisit v = visit;
        boolean wasShop = inShop;
        screen = null;
        visit = null;
        swallowedPress = 0;
        ShoppingPanelView.reset();
        if (wasShop && v != null) {
            lastVisit = v;
            lastVisitAt = System.currentTimeMillis();
        }
        if (wasShop && v != null) for (Consumer<ShopVisit> l : new ArrayList<>(CLOSE_LISTENERS)) l.accept(v);
    }

    // ------------------------------------------------------------------ scan

    /** Client tick: re-matches the open shop's stock when its slots or the flags changed, and looks for the nameplate. */
    public static void tick(Minecraft mc) {
        if (!enabled() || !inShop || screen == null || mc.gui.screen() != screen || mc.player == null) return;
        if (!(screen instanceof AbstractContainerScreen<?> acs)) return;
        AbstractContainerMenu m = acs.getMenu();
        ticks++;
        int sig = m.getStateId() * 31 + ShopFlagStore.version() * 7 + m.slots.size();
        if (sig != scanSig || ticks % 20 == 0) {
            scanSig = sig;
            scan(m);
        }
        if (plate == null && ticks % 10 == 0 && mc.level != null) {
            List<ShopVisit.PlateCandidate> cands = new ArrayList<>();
            for (Entity e : EntitySnapshot.of(mc)) {
                if (e instanceof Display.TextDisplay td && e.position().distanceToSqr(openPos) <= 400)
                    cands.add(new ShopVisit.PlateCandidate(Displays.text(td).getString(), e.position()));
            }
            ShopVisit.PlateCandidate found = ShopVisit.findPlate(owner, openPos, chest, cands);
            plate = found == null ? null : found.pos();
            plateName = found == null ? null : ShopVisit.shopName(found.text());
            if (plate != null && chest == null) {
                Level lv = mc.level;
                chest = ShopVisit.chestBelow(plate, (x, y, z) -> isChest(lv.getBlockState(new BlockPos(x, y, z))));
            }
            if (plate != null && visit != null)
                visit = visit.withPlate(plate).withChest(chest).withName(plateName);
        }
    }

    private static void scan(AbstractContainerMenu m) {
        int n = Math.max(0, m.slots.size() - 36); // the container's own slots; the last 36 are the player's inventory
        List<ItemStack> items = new ArrayList<>(n);
        for (int i = 0; i < n; i++) items.add(m.getSlot(i).getItem());
        List<ShopScreen.Stock> stock = ShopScreen.stock(items);
        // Not (yet) a player shop: nothing arrived. Once the control row has arrived an empty stock is a real empty
        // shop (its marker goes).
        if (stock.isEmpty()
                && visit == null
                && !ShopScreen.controlsArrived(n, i -> !items.get(i).isEmpty())) return;
        visit = new ShopVisit(
                owner,
                openPos,
                plate,
                chest,
                openTime,
                stock,
                ShopHits.compute(stock, ShopFlagStore.flags()),
                plateName);
    }

    // ------------------------------------------------------------------ height

    private static int height(Screen s) {
        if (inShop) return ShopPanelLayout.shopHeight(ShoppingPanelView.hitRowsVisible(s));
        return switch (PANEL.view()) {
            case LIST ->
                ShopPanelLayout.listHeight(
                        ShopFlagStore.flags().size(), ShopMarkerStore.markers().size());
            case CATEGORY -> ShopPanelLayout.categoryHeight(ShopCatalog.tree().size());
            case EDIT -> {
                ShopCatalog.Group g = ShoppingPanelView.group();
                yield ShopPanelLayout.editHeightFor(
                        s.height,
                        g,
                        g == null ? 0 : ShoppingPanelView.filtered(g).size());
            }
        };
    }

    // ------------------------------------------------------------------ clicks

    private static void click(double mx, double my, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT)
            return; // other buttons are swallowed over the panel but do nothing
        String key = ShoppingPanelView.keyAt(mx, my);
        if (key == null) return;
        switch (PANEL.action(key, inShop, ENV)) {
            case STARTED_EDIT -> {
                ShoppingPanelView.filterField().setValue("");
                ShoppingPanelView.priceField().show(PANEL.draft().maxPrice);
            }
            case TO_LIST -> ShoppingPanelView.hideFields();
            case NONE -> {}
        }
    }

    private ShoppingModule() {}
}
