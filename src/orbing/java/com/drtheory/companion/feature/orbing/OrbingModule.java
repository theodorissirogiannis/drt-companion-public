package com.drtheory.companion.feature.orbing;

import static com.drtheory.companion.feature.orbing.OrbRunner.*;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.config.OrbSettings;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.core.domain.item.RangeSpread;
import com.drtheory.companion.feature.orbing.imprint.api.AutoImprints;
import com.drtheory.companion.feature.orbing.model.OrbOddsRows;
import com.drtheory.companion.feature.orbing.model.OrbPanelLayout;
import com.drtheory.companion.feature.orbing.planner.api.Planner;
import com.drtheory.companion.platform.Screens;
import com.drtheory.companion.platform.dialog.DialogState;
import com.drtheory.companion.ui.PanelGroup;
import com.drtheory.companion.ui.PanelLayout;
import com.drtheory.companion.ui.PressMask;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import org.slf4j.Logger;

/**
 * Orbing module: a panel beside the survival inventory that rerolls a marked item with Orbs of Reforging or Divinity
 * until the roll targets you set are met.
 * <p>
 * How DR applies an orb: put the orb stack on the cursor and left-click the item in the inventory. The server uses one
 * orb, rerolls every rolled entry of {@code dr:modifiers} (Reforge) or {@code dr:temp_modifiers} (Divinity) within a
 * tick and sends no chat message. The run loop therefore picks the orb stack up once, keeps it on the cursor, clicks the
 * marked item, waits until the item's rolls changed, and pauses 250-400 ms. The panel: Mark (then click the item,
 * swallowed so it is not picked up), orb type, orb limit, 5 rule sets of target % per roll with a red mandatory box,
 * Orb x1 / Start / Stop and a log; the odds box sits on the other side of the inventory.
 * <p>
 * Safety: clicks happen only while the cursor holds an orb of the selected type (or is empty, to pick it up); anything
 * else stops the run. The orb stack goes back to its slot whenever the run stops and before Esc / the inventory key
 * closes the screen. When the screen is closed the server returns the cursor stack itself, so nothing is clicked then.
 */
public final class OrbingModule {
    private static final Planner PLANNER = Planner.get();
    private static final Logger LOGGER = ModInfo.LOGGER;
    private static int swallowedPress;

    public static boolean enabled() {
        return Settings.MODULE_ORBING.get();
    }

    /** Wires the panel into the survival inventory when it opens. */
    /** Adds the panel to the shared side-panel group ({@link PanelLayout#PANELS}); no Fabric needed. */
    public static void registerPanel() {
        PanelLayout.PANELS.register(
                ID,
                0,
                c -> new PanelGroup.State(enabled() && !c.inShop(), OrbSettings.collapsed(), true),
                OrbingModule::collapse);
    }

    private static boolean wired;

    /** The module's own hooks, once: the panel and the Enchanter dialog reader. */
    static synchronized void wire() {
        registerPanel();
        if (wired) return;
        wired = true;
        DialogState.onShown(EnchanterUpgrades::onShown);
    }

    public static void init(ModuleContext ctx) {
        OrbSidePanel.contributions().forEach(c -> ctx.ui().contribute(c));
        AutoImprints.get().contributions().forEach(c -> ctx.ui().contribute(c));
        ctx.screens().afterInit("orbing-panel", (screen, in) -> {
            if (!(screen instanceof InventoryScreen)) return;
            in.allowClick((s, e) -> {
                if (!enabled()) return true;
                boolean ours = click(s, e.x(), e.y(), e.button());
                swallowedPress = PressMask.press(swallowedPress, e.button(), ours);
                return !ours;
            });
            // The game turns every release with a stack on the cursor into a click, and a release outside the
            // container is slot -999: the whole stack is thrown. A slot click we swallowed must have its release
            // swallowed as well (the panel's own presses are covered by the UI host).
            in.allowRelease((s, e) -> {
                if (!enabled()) return true;
                boolean was = PressMask.swallows(swallowedPress, e.button());
                swallowedPress = PressMask.release(swallowedPress, e.button());
                boolean swallow = OrbRun.swallowRelease(was, busy());
                if (swallow && OrbInventory.carriedOrb())
                    LOGGER.info("[orbing] swallowed a mouse release (button {}) with orbs on the cursor", e.button());
                return !swallow;
            });
            in.allowDrag((s, e, dx, dy) -> !enabled() || !(busy()));
            in.allowKey((s, e) -> {
                if (!enabled()) return true;
                Minecraft mc = Minecraft.getInstance();
                boolean closes = e.key() == InputConstants.KEY_ESCAPE || mc.options.keyInventory.matches(e);
                // While orbs are in play no hotbar / drop / swap key may reach the slot under the mouse (Q would throw
                // it).
                if (!closes) return !(busy());
                if (markMode() && e.key() == InputConstants.KEY_ESCAPE) {
                    setMarkMode(false);
                    return false;
                } // Esc cancels marking first
                boolean involved = involved();
                closeStop(mc);
                if (OrbRun.blockClose(involved, OrbInventory.carriedOrb(), clicked())) {
                    setStopReason(clicked() ? "§eStopping after this orb, then close" : ORBS_ON_CURSOR);
                    LOGGER.info("[orbing] close key held back: orbs still on the cursor / an orb in flight");
                    return false;
                }
                return true;
            });
            in.onRemove(() -> {
                onScreenClosed();
            });
        });
    }
    /** The id in {@link PanelLayout#PANELS}. */
    public static final String ID = "orbing";

    /** The odds box's rows and the chance behind them. */
    static final OrbOddsRows ODDS = new OrbOddsRows();

    /** Collapses the panel (the Shopping panel opened in its place). */
    private static void collapse() {
        setMarkMode(false);
        LOGGER.info("[orbing] panel collapsed by another panel opening (running()={})", running());
        OrbSettings.setCollapsed(true);
    }

    /** Returns true when the click was ours (swallowed): a slot click while marking, or any click while orbs are in play. */
    private static boolean click(Screen s, double mx, double my, int button) {
        InventoryMenu m = OrbInventory.menu();
        if (m == null) return false;
        switch (OrbRun.route(false, busy(), markMode(), button)) {
            case MARK_SLOT -> {
                int left = Screens.left(s), top = Screens.top(s);
                for (Slot sl : m.slots) {
                    if (sl.index == 0 || !sl.isActive()) continue;
                    if (OrbPanelLayout.overSlot(mx, my, left + sl.x, top + sl.y)) {
                        tryMark(m, sl);
                        break;
                    }
                }
                return true; // swallowed: the item is not picked up
            }
            case CANCEL_MARK -> {
                setMarkMode(false);
                return true;
            }
            case SWALLOW -> {
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /** The spread of a roll row of the marked item, or null. */
    private static RangeSpread spreadOf(String rowKey) {
        InventoryMenu m = OrbInventory.menu();
        if (m == null) return null;
        if (OrbLine.isAvg(rowKey)) return null; // an average has no even spread to snap to: plain 5 % steps
        for (OrbLine.Row r : current(m).rows()) if (r.rowKey().equals(rowKey)) return r.spread();
        return null;
    }

    /** A limit step; while "No cap" is on it turns the cap back on first. */
    static void stepLimit(boolean up, boolean shift) {
        OrbRunner.stepLimit(up, shift);
    }

    /** Whether panel key {@code k} changes the run's setup (a target, a must, the queue, the page), not the run itself. */
    static boolean editsSetup(String k) {
        return k.startsWith("t:")
                || k.startsWith("m:")
                || k.startsWith("qx:")
                || k.startsWith("type:")
                || k.equals("mark")
                || k.equals("unmark")
                || k.equals("qclear")
                || k.equals("reset")
                || k.equals("once")
                || k.equals("sample")
                || k.equals("plan");
    }

    /** A panel button ({@code button}: the mouse button; {@code shift}: a fine step); false for a key the panel does not have. */
    static boolean press(String k, int button, boolean shift) {
        InventoryMenu m = OrbInventory.menu();
        if (m == null) return false;
        Minecraft mc = Minecraft.getInstance();
        if (k.equals("collapse")) {
            setMarkMode(false);
            LOGGER.info("[orbing] panel collapsed by its collapse button (running()={})", running());
            OrbSettings.setCollapsed(true);
        } else if (k.equals("expand")) {
            OrbSettings.setCollapsed(false);
            PanelLayout.PANELS.collapseOthers(ID); // only one panel is open
        } else if (k.startsWith("set:"))
            setActiveSet(Integer.parseInt(k.substring(4))); // viewing other sets is fine mid-run
        else if (k.equals("lim-") || k.equals("lim+")) {
            if (!running()) stepLimit(k.equals("lim+"), shift);
        } else if (k.equals("nocap")) {
            if (!running()) OrbSettings.toggleNoCap();
        } else if (k.equals("affixes")) {
            if (!running() && !AffixRun.armed()) OrbSettings.toggleDivinityAffixes();
        } else if (k.equals("imprint")) {
            if (!running() && !AffixRun.armed()) OrbSettings.toggleDivinityImprint();
        } else if (k.equals("run")) {
            if (running()) stop("Stopped");
            else if (AffixRun.armed() || AffixRun.pending()) {
                // Start with a stale affix step waiting: the step is dropped and the run starts from the page's targets
                AffixRun.reset();
                setMarkMode(false);
                start(m, false);
            } else if (PLANNER.armed()) PLANNER.cancelWait();
            else if (PLANNER.active()) {
                setMarkMode(false);
                int sl = findMarked(m);
                if (returning()) setStopReason("Returning the orbs, one moment");
                else if (sl < 0) setStopReason("Mark an item first");
                else PLANNER.start(m, sl);
            } else {
                setMarkMode(false);
                start(m, false);
            }
        } else if (running() || PLANNER.armed()) {
            // everything below edits the run's setup: locked while it is going
        } else if (editsSetup(k) && (AffixRun.armed() || AffixRun.pending())) {
            // an edit while an affix step waits: the waiting step belongs to the old targets, so it is dropped and the
            // edit applies
            AffixRun.reset();
            return press(k, button, shift);
        } else if (k.equals("mark")) {
            setMarkMode(!markMode());
            setStopReason("");
        } else if (k.equals("sample")) {
            if (OrbToolsHook.installed()) {
                OrbSample.setOn(true);
                PLANNER.setActive(false);
                LOG.clear();
                setStopReason("");
            }
        } else if (k.equals("plan")) {
            OrbSample.setOn(false);
            PLANNER.setActive(true);
            LOG.clear();
            setStopReason("");
        } else if (PLANNER.active() && PLANNER.press(k, m)) {
            // a planner panel button
        } else if (k.equals("unmark")) {
            removeFromQueue(0);
        } else if (k.startsWith("qx:")) {
            removeFromQueue(Integer.parseInt(k.substring(3)));
        } else if (k.equals("qclear")) {
            HelperStore.queue().clear();
            HelperStore.saveQueue();
            headChanged();
        } else if (k.equals("reset")) {
            if (RESET.confirm(resetPage())) resetPageNow();
            else setStopReason("§eClick Reset again to confirm");
        } else if (k.startsWith("type:")) {
            OrbSample.setOn(false);
            setType(OrbType.values()[Integer.parseInt(k.substring(5))]);
            AffixRun.reset();
            PLANNER.setActive(false);
            LOG.clear();
            setStopReason("");
        } else if (k.equals("once")) {
            setMarkMode(false);
            if (mc.gameMode != null) start(m, true);
        } else if (k.startsWith("t:")) {
            rules().click(
                            activeSet(),
                            k.substring(2),
                            (button == InputConstants.MOUSE_BUTTON_RIGHT ? -1 : 1)
                                    * (shift ? OrbRules.FINE_STEP : OrbRules.STEP),
                            OrbSettings.minimumPct(type()),
                            spreadOf(k.substring(2)));
            saveRules();
        } else if (k.startsWith("m:")) {
            rules().toggleMust(activeSet(), k.substring(2));
            saveRules();
        } else return false;
        return true;
    }

    /** Client tick: drives a running() orb loop. */
    public static void tick(Minecraft mc) {
        OrbRunner.tick(mc);
    }

    private OrbingModule() {}
}
