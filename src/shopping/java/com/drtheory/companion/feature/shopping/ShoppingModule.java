package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.shopping.markers.api.ShopFlag;
import com.drtheory.companion.feature.shopping.markers.api.ShopFlagStore;
import com.drtheory.companion.feature.shopping.markers.api.ShopMarkerHud;
import com.drtheory.companion.feature.shopping.markers.api.ShopMarkerStore;
import com.drtheory.companion.feature.shopping.markers.api.ShopPlaceStore;
import com.drtheory.companion.feature.shopping.model.ShopPanelState;
import com.drtheory.companion.feature.shopping.prices.api.Prices;
import com.drtheory.companion.platform.Displays;
import com.drtheory.companion.platform.Screens;
import com.drtheory.companion.platform.dialog.DialogState;
import com.drtheory.companion.platform.input.EntitySnapshot;
import com.drtheory.companion.ui.PanelGroup;
import com.drtheory.companion.ui.PanelLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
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
    public static ShopVisit recentVisit(long now, long graceMs) {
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
        boolean tabsStay =
                !inShop && s instanceof InventoryScreen && com.drtheory.companion.platform.ContainerLook.restyled(s);
        return new PanelLayout.Ctx(s.width, s.height, Screens.left(s), inShop, tabsStay);
    }

    private static PanelGroup.State panelState(PanelLayout.Ctx c) {
        return new PanelGroup.State(enabled(), ShopSettings.collapsed(c.inShop()), true); // the host places it
    }

    // ------------------------------------------------------------------ wiring

    /** Adds the panel to the shared side-panel group and tells the group how this module reads a frame's context; no Fabric needed. */
    public static void registerPanel() {
        PanelLayout.PANELS.register(ID, 1, ShoppingModule::panelState, () -> ShopSettings.setCollapsed(false, true));
        PanelLayout.ctxProvider(ShoppingModule::ctx);
    }

    private static boolean wired;

    /**
     * The module's own hooks, once: the panel and its frame state, the Buy dialog reader and the three close listeners (the
     * shop marker, the shop's place and the log), in that order.
     */
    static synchronized void wire() {
        registerPanel();
        if (wired) return;
        wired = true;
        DialogState.onShown(ShopTrades::onDialog);
        addCloseListener(ShopMarkerStore::onClose);
        addCloseListener(ShopPlaceStore::onClose);
        addCloseListener(ShopLog::onClose);
    }

    /** Whether the panel docks to {@code s}: the survival inventory, or a player shop's container. */
    static boolean dock(Screen s) {
        return s instanceof InventoryScreen
                || s instanceof AbstractContainerScreen<?>
                        && ShopScreen.isShopTitle(s.getTitle().getString());
    }

    /** Whether the panel shows on {@code s}: on, and no other panel of the group is open. */
    static boolean visible(Screen s) {
        if (!enabled() || screen != s) return false;
        PanelLayout.Ctx c = ctx(s);
        String open = PanelLayout.PANELS.expanded(c);
        if (!inShop && open != null && !ID.equals(open) && !ShopSettings.collapsed(false))
            ShopSettings.setCollapsed(false, true); // only one panel is open
        return PanelLayout.PANELS.visible(ID, c, c.tabsStay());
    }

    /** What the panel shows now. */
    static ShoppingSidePanel.View view(Screen s) {
        return new ShoppingSidePanel.View(
                ShopSettings.collapsed(inShop),
                inShop,
                PANEL,
                visit,
                owner,
                ShopFlagStore.flags(),
                ShopMarkerStore.markers(),
                s.height);
    }

    public static void init(ModuleContext ctx) {
        ctx.ui().contribute(ShoppingSidePanel.contribution());
        ctx.ui().contribute(ShopMarkerHud.contribution());
        ctx.ui().contribute(Prices.help());
        ctx.ui().contribute(ShopSlotLayer.contribution());
        ctx.screens().afterInit("shopping-panel", (s, in) -> {
            if (!dock(s)) return;
            if (screen != s)
                open(s, !(s instanceof InventoryScreen)); // a resize re-inits the same screen: keep the visit
            in.onRemove(() -> close());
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

    /** A panel button or row action; false for a key the panel does not have. */
    static boolean press(String key) {
        ShoppingModule.PANEL.action(key, inShop, ENV);
        return true;
    }

    private ShoppingModule() {}
}
