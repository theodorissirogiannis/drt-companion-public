package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.config.OrbSettings;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.feature.orbing.model.OrbMarking;
import com.drtheory.companion.feature.orbing.model.OrbOddsRows;
import com.drtheory.companion.feature.orbing.model.OrbPanelLayout;
import com.drtheory.companion.feature.orbing.model.OrbRunLog;
import com.drtheory.companion.platform.Screens;
import com.drtheory.companion.platform.dialog.DialogState;
import com.drtheory.companion.platform.item.ItemRefusals;
import com.drtheory.companion.ui.PanelGroup;
import com.drtheory.companion.ui.PanelLayout;
import com.drtheory.companion.ui.PressMask;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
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

    private enum State {
        IDLE,
        CLICKED
    }

    private static State state = State.IDLE;
    private static boolean running, once;
    private static long clickAt, nextAt;
    private static String beforeQs = "", stopReason = "";
    private static OrbRunLog.Snapshot snapshot;
    private static int used, rollNo, runLimit, lastMet = -1, pickups;
    /** A stop requested while an orb is in flight (finished once DR answers), and the pending return of the cursor stack. */
    private static String deferredStop;

    private static boolean returning;
    private static long returnDeadline, returnClickAt;
    private static int returnTries;
    /** Slot the orb stack was picked up from (-1: not holding one) and the slot last clicked with it. */
    private static int origin = -1;

    private static boolean markMode;
    private static String markedDupe, markedName = "";
    private static int cachedSlot = -1;
    private static OrbType type = OrbType.REFORGE;
    private static int activeSet;
    private static int limitOverride = -1;
    private static final Map<String, OrbRules> RULES = new HashMap<>();
    private static final ArrayDeque<String> LOG = new ArrayDeque<>();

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
                boolean swallow = OrbRun.swallowRelease(was, running || returning);
                if (swallow && OrbInventory.carriedOrb())
                    LOGGER.info("[orbing] swallowed a mouse release (button {}) with orbs on the cursor", e.button());
                return !swallow;
            });
            in.allowDrag((s, e, dx, dy) -> !enabled() || !(running || returning));
            in.allowKey((s, e) -> {
                if (!enabled()) return true;
                Minecraft mc = Minecraft.getInstance();
                boolean closes = e.key() == InputConstants.KEY_ESCAPE || mc.options.keyInventory.matches(e);
                // While orbs are in play no hotbar / drop / swap key may reach the slot under the mouse (Q would throw
                // it).
                if (!closes) return !(running || returning);
                if (markMode && e.key() == InputConstants.KEY_ESCAPE) {
                    markMode = false;
                    return false;
                } // Esc cancels marking first
                boolean involved = running || returning || origin >= 0;
                if (running)
                    stop("Stopped"); // puts the orb stack back before the close packet (unless an orb is in flight)
                if (returning) tickReturn(mc);
                if (OrbRun.blockClose(involved, OrbInventory.carriedOrb(), state == State.CLICKED)) {
                    stopReason = state == State.CLICKED ? "§eStopping after this orb, then close" : ORBS_ON_CURSOR;
                    LOGGER.info("[orbing] close key held back: orbs still on the cursor / an orb in flight");
                    return false;
                }
                return true;
            });
            in.onRemove(() -> {
                // Closed: the server returns a cursor stack itself, a click now would hit a closed container.
                LOGGER.info(
                        "[orbing] screen closed, running={} returning={} carried={}",
                        running,
                        returning,
                        OrbInventory.describe(OrbInventory.carried()));
                if (running && !once) logRun("Inventory closed");
                running = false;
                once = false;
                state = State.IDLE;
                origin = -1;
                markMode = false;
                returning = false;
                deferredStop = null;
            });
        });
    }

    // ------------------------------------------------------------------ inventory access

    /** Menu slot holding the marked item (cached, re-verified), or -1. */
    static int findMarked(InventoryMenu m) {
        if (markedDupe == null || m == null) return -1;
        return cachedSlot = OrbInventory.findMarked(m, markedDupe, cachedSlot);
    }

    private static final Logger LOGGER = ModInfo.LOGGER;
    private static final String PROTECTED = OrbMarking.PROTECTED;
    private static final String ORBS_ON_CURSOR = "§eOrbs on cursor — click an empty slot";
    private static int swallowedPress;

    /**
     * The only way the module clicks: a PICKUP (left button) on a real slot of the player inventory menu. Anything else
     * (outside -999, out of range) is refused, so the module can never throw items. Every click is logged.
     */
    private static boolean clickSlot(Minecraft mc, InventoryMenu m, int slot, String why) {
        if (!OrbRun.safeSlot(slot, m.slots.size())) {
            LOGGER.warn("[orbing] REFUSED click on slot {} ({}): not a safe slot", slot, why);
            return false;
        }
        LOGGER.info(
                "[orbing] click {} slot={} button=0 input=PICKUP container={} carried={} slotItem={} state={} used={}",
                why,
                slot,
                m.containerId,
                OrbInventory.describe(m.getCarried()),
                OrbInventory.describe(m.getSlot(slot).getItem()),
                state,
                used);
        mc.gameMode.handleContainerInput(m.containerId, slot, 0, ContainerInput.PICKUP, mc.player);
        return true;
    }

    // ------------------------------------------------------------------ rules per item and orb type

    static OrbRules rules() {
        return RULES.computeIfAbsent((markedDupe == null ? "" : markedDupe) + "|" + type, k -> new OrbRules());
    }

    /** The orb limit in force, 0 = none ("No cap" or a limit of 0). */
    private static int limit() {
        return OrbSettings.noCap() ? 0 : shownLimit();
    }

    /** The limit number the panel shows (kept while "No cap" is on). */
    static int shownLimit() {
        return limitOverride >= 0 ? limitOverride : OrbSettings.defaultLimit();
    }

    static OrbItem current(InventoryMenu m) {
        int slot = findMarked(m);
        return slot < 0
                ? new OrbItem(type, List.of())
                : OrbInventory.parsed(m.getSlot(slot).getItem(), type);
    }

    // ------------------------------------------------------------------ run

    /** Client tick: drives a running orb loop. */
    public static void tick(Minecraft mc) {
        Screen s = mc.gui.screen();
        boolean open = enabled() && s instanceof InventoryScreen && mc.player != null && mc.gameMode != null;
        if (returning) {
            if (open) tickReturn(mc);
            else returning = false; // closed: the server returns the cursor stack
        }
        if (!running) return;
        if (!open) {
            finishStop("Inventory closed"); // screen gone: no clicks, the server returns the cursor stack
            return;
        }
        InventoryMenu m = mc.player.inventoryMenu;
        long now = System.currentTimeMillis();
        int slot = findMarked(m);
        if (state == State.CLICKED) {
            // (client prediction may show the item on the cursor until DR's resync: slot -1 simply waits)
            boolean changed = slot >= 0
                    && !OrbItem.of(m.getSlot(slot).getItem(), type)
                            .qs()
                            .toString()
                            .equals(beforeQs);
            if (OrbRun.settled(changed, OrbInventory.cursor(m, type)))
                settle(mc, m, m.getSlot(slot).getItem(), now);
            else if (now - clickAt > 5000L) {
                state = State.IDLE;
                finishStop("No answer from DR");
            }
            return;
        }
        if (now < nextAt) return;
        if (slot < 0) {
            stop("Marked item is gone");
            return;
        }
        ItemStack st = m.getSlot(slot).getItem();
        if (OrbItem.of(st, type).rows().isEmpty()) {
            stop("The item has no " + type.label + " lines");
            return;
        }
        OrbRun.Cursor c = OrbInventory.cursor(m, type);
        switch (OrbRun.next(c, c == OrbRun.Cursor.EMPTY ? OrbInventory.orbSlot(m, type) : -1)) {
            case NO_ORBS -> stop("No orbs left");
            case FOREIGN_CURSOR -> stop("The cursor holds something else");
            case PICKUP_ORB -> {
                if (++pickups > 2) {
                    stop("Could not pick the orbs up");
                    return;
                } // DR keeps refusing: don't loop
                int from = OrbInventory.orbSlot(m, type);
                if (!clickSlot(mc, m, from, "pickup-orbs")) {
                    stop("Unsafe click blocked");
                    return;
                }
                origin = from;
                nextAt = now + 150; // DR's answer to the pickup (at least a tick) before the item is clicked
            }
            case CLICK_ITEM -> {
                pickups = 0;
                if (origin < 0) origin = -2; // the player's own orb stack was on the cursor: no origin to return it to
                if (ItemRefusals.refuses(st)) {
                    stop(ItemRefusals.reason());
                    return;
                } // protected after it was marked
                beforeQs = OrbItem.of(st, type).qs().toString();
                if (!clickSlot(mc, m, slot, "orb-on-item")) {
                    stop("Unsafe click blocked");
                    return;
                }
                state = State.CLICKED;
                clickAt = now;
            }
        }
    }

    /** The item's rolls changed: count the orb, log it and decide whether to go on. */
    private static void settle(Minecraft mc, InventoryMenu m, ItemStack st, long now) {
        used++;
        rollNo++;
        OrbItem after = OrbItem.of(st, type);
        lastMet = rules().metSet(after.rolls());
        logRoll(after);
        state = State.IDLE;
        nextAt = now + 250 + (long) (Math.random() * 150);
        if (deferredStop != null) finishStop(deferredStop);
        else if (lastMet >= 0) stop("§aTargets reached (Set " + (lastMet + 1) + ")");
        else if (OrbRun.limitReached(runLimit, used)) stop(once ? "" : "Orb limit reached");
    }

    private static void logRoll(OrbItem after) {
        LOG.addFirst(OrbRunLog.rollLine(rollNo, after.rows(), rules().merged()));
        while (LOG.size() > 6) LOG.removeLast();
    }

    /** The run's start, kept for the history record written when it stops. */
    private static void snapshotRun(OrbItem it) {
        snapshot = OrbRunLog.snapshot(
                it, rules(), type, OrbSettings.minimumPct(type), OrbSettings.minimum(type), ODDS, markedName);
    }

    private static void logRun(String why) {
        OrbLog.Run r = OrbRunLog.record(snapshot, used, lastMet, why);
        if (r != null) OrbLog.run(r);
    }

    private static void start(InventoryMenu m, boolean single) {
        if (returning) {
            stopReason = "Returning the orbs, one moment";
            return;
        }
        int slot = findMarked(m);
        if (slot < 0) {
            stopReason = "Mark an item first";
            return;
        }
        OrbItem it = OrbItem.of(m.getSlot(slot).getItem(), type);
        if (it.rows().isEmpty()) {
            stopReason = "The item has no " + type.label + " lines";
            return;
        }
        if (!single) {
            if (!rules().anyTargets()) {
                stopReason = "Pick at least one target";
                return;
            }
            if (rules().metSet(it.rolls()) >= 0) {
                stopReason = "§aTargets already met";
                return;
            }
        }
        used = 0;
        once = single;
        runLimit = single ? 1 : limit();
        running = true;
        stopReason = "";
        state = State.IDLE;
        nextAt = 0;
        origin = -1;
        pickups = 0;
        lastMet = -1;
        if (!single) snapshotRun(it);
    }

    /** Stops the run. While an orb is in flight the stop waits for DR's answer so that orb is counted and nothing is clicked meanwhile. */
    private static void stop(String why) {
        if (running && state == State.CLICKED) {
            if (deferredStop == null) deferredStop = why;
            stopReason = "§eStopping after this orb";
            return;
        }
        finishStop(why);
    }

    private static void finishStop(String why) {
        boolean wasRunning = running;
        if (wasRunning && !once) logRun(why);
        running = false;
        once = false;
        state = State.IDLE;
        deferredStop = null;
        if (wasRunning || !why.isEmpty()) stopReason = why;
        if (origin >= 0) { // we hold the orb stack: give it back once the cursor is settled
            returning = true;
            returnDeadline = System.currentTimeMillis() + 8000L;
            returnClickAt = 0;
            returnTries = 0;
            tickReturn(Minecraft.getInstance());
        } else origin = -1;
    }

    /**
     * Puts the orb stack back (see {@link OrbRun#returnAction}) and keeps at it until the cursor is empty: it never clicks
     * while an orb is in flight or the cursor shows something else (a second click would be a second orb), re-sends the
     * click when the server put the stack back on the cursor, and when it cannot (no free slot, refused, 8 s) it leaves the
     * run's panel on "Orbs on cursor — click an empty slot" so the player does it; clicks are free again then.
     */
    private static void tickReturn(Minecraft mc) {
        InventoryMenu m = OrbInventory.menu();
        if (m == null || mc.gameMode == null || !(mc.gui.screen() instanceof InventoryScreen) || origin < 0) {
            endReturn();
            return;
        }
        long now = System.currentTimeMillis();
        int slot = findMarked(m);
        int to = OrbRun.returnSlot(
                origin, OrbInventory.invSlots(), i -> m.getSlot(i).getItem().isEmpty());
        boolean recent = returnClickAt > 0
                && now - returnClickAt < 400L; // the server has not answered the last return click yet
        switch (OrbRun.returnAction(
                state == State.CLICKED || recent, OrbInventory.cursor(m, type), markedDupe == null || slot > 0, to)) {
            case WAIT -> {
                if (now > returnDeadline) giveUpReturn(m);
            }
            case CLICK_TO -> {
                if (returnTries >= 5 || !clickSlot(mc, m, to, "return-orbs#" + (returnTries + 1))) {
                    giveUpReturn(m);
                    return;
                }
                returnTries++;
                returnClickAt = now;
            }
            case DONE -> {
                if (OrbInventory.cursor(m, type) == OrbRun.Cursor.ORB) giveUpReturn(m); // no free slot
                else endReturn();
            }
        }
    }

    private static void giveUpReturn(InventoryMenu m) {
        if (OrbInventory.carriedOrb()) stopReason = ORBS_ON_CURSOR;
        LOGGER.warn(
                "[orbing] could not return the orbs (carried={}, tries={})",
                OrbInventory.describe(m.getCarried()),
                returnTries);
        endReturn();
    }

    private static void endReturn() {
        returning = false;
        origin = -1;
        returnClickAt = 0;
        returnTries = 0;
    }

    // ------------------------------------------------------------------ marking

    private static void tryMark(InventoryMenu m, Slot slot) {
        ItemStack st = slot.getItem();
        markMode = false;
        String d = OrbInventory.dupe(st);
        boolean reforge = !OrbItem.of(st, OrbType.REFORGE).lines().isEmpty(),
                divinity = !OrbItem.of(st, OrbType.DIVINITY).lines().isEmpty();
        String refusal = OrbMarking.refusal(
                st.isEmpty(),
                slot.index,
                !st.isEmpty() && OrbItem.orbType(st) != null,
                d,
                !st.isEmpty() && d != null && ItemRefusals.refuses(st),
                reforge,
                divinity);
        if (refusal != null) {
            stopReason = OrbMarking.PROTECTED.equals(refusal) ? ItemRefusals.reason() : refusal;
            return;
        }
        markedDupe = d;
        markedName = st.getHoverName().getString();
        cachedSlot = slot.index;
        activeSet = 0;
        type = OrbMarking.typeFor(type, reforge, divinity);
        stopReason = "";
        LOG.clear();
    }

    // ------------------------------------------------------------------ panel

    /** The id in {@link PanelLayout#PANELS}. */
    public static final String ID = "orbing";

    /** The odds box's rows and the chance behind them. */
    static final OrbOddsRows ODDS = new OrbOddsRows();

    /** Collapses the panel (the Shopping panel opened in its place). */
    private static void collapse() {
        markMode = false;
        OrbSettings.setCollapsed(true);
    }

    // what the panel's view reads
    static boolean running() {
        return running;
    }

    static boolean markMode() {
        return markMode;
    }

    static String markedDupe() {
        return markedDupe;
    }

    static String markedName() {
        return markedName;
    }

    static String stopReason() {
        return stopReason;
    }

    static int used() {
        return used;
    }

    static OrbType type() {
        return type;
    }

    static int activeSet() {
        return activeSet;
    }

    static ArrayDeque<String> log() {
        return LOG;
    }

    // ------------------------------------------------------------------ clicks

    /** Whether {@code index} is the menu slot of the marked item (the outline's slot). */
    static boolean isMarkedSlot(int index) {
        InventoryMenu m = OrbInventory.menu();
        return enabled()
                && markedDupe != null
                && m != null
                && Minecraft.getInstance().gui.screen() instanceof InventoryScreen
                && index > 0
                && index == findMarked(m);
    }

    /** Returns true when the click was ours (swallowed): a slot click while marking, or any click while orbs are in play. */
    private static boolean click(Screen s, double mx, double my, int button) {
        InventoryMenu m = OrbInventory.menu();
        if (m == null) return false;
        switch (OrbRun.route(false, running || returning, markMode, button)) {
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
                markMode = false;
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
    private static OrbSpread spreadOf(String rowKey) {
        InventoryMenu m = OrbInventory.menu();
        if (m == null) return null;
        for (OrbLine.Row r : current(m).rows()) if (r.rowKey().equals(rowKey)) return r.spread();
        return null;
    }

    /** A limit step; while "No cap" is on it turns the cap back on first. */
    static void stepLimit(boolean up, boolean shift) {
        if (OrbSettings.noCap()) OrbSettings.toggleNoCap();
        limitOverride = OrbSettings.stepPanelLimit(shownLimit(), up, shift);
    }

    /** A panel button ({@code button}: the mouse button; {@code shift}: a fine step); false for a key the panel does not have. */
    static boolean press(String k, int button, boolean shift) {
        InventoryMenu m = OrbInventory.menu();
        if (m == null) return false;
        Minecraft mc = Minecraft.getInstance();
        if (k.equals("collapse")) {
            markMode = false;
            OrbSettings.setCollapsed(true);
        } else if (k.equals("expand")) {
            OrbSettings.setCollapsed(false);
            PanelLayout.PANELS.collapseOthers(ID); // only one panel is open
        } else if (k.startsWith("set:"))
            activeSet = Integer.parseInt(k.substring(4)); // viewing other sets is fine mid-run
        else if (k.equals("lim-") || k.equals("lim+")) {
            if (!running) stepLimit(k.equals("lim+"), shift);
        } else if (k.equals("nocap")) {
            if (!running) OrbSettings.toggleNoCap();
        } else if (k.equals("run")) {
            if (running) stop("Stopped");
            else {
                markMode = false;
                start(m, false);
            }
        } else if (running) {
            // everything below edits the run's setup: locked while it is going
        } else if (k.equals("mark")) {
            markMode = !markMode;
            stopReason = "";
        } else if (k.equals("unmark")) {
            markedDupe = null;
            markedName = "";
            cachedSlot = -1;
            markMode = false;
            LOG.clear();
            stopReason = "";
        } else if (k.startsWith("type:")) {
            type = OrbType.values()[Integer.parseInt(k.substring(5))];
            LOG.clear();
            stopReason = "";
        } else if (k.equals("once")) {
            markMode = false;
            if (mc.gameMode != null) start(m, true);
        } else if (k.startsWith("t:"))
            rules().click(
                            activeSet,
                            k.substring(2),
                            (button == InputConstants.MOUSE_BUTTON_RIGHT ? -1 : 1)
                                    * (shift ? OrbRules.FINE_STEP : OrbRules.STEP),
                            OrbSettings.minimumPct(type),
                            spreadOf(k.substring(2)));
        else if (k.startsWith("m:")) rules().toggleMust(activeSet, k.substring(2));
        else return false;
        return true;
    }

    private OrbingModule() {}
}
