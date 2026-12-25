package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.config.OrbSettings;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.core.text.Strip;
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
    /** The most lines the panel's log shows. */
    static final int LOG_ROWS = 6;

    private static final ArrayDeque<String> LOG = new ArrayDeque<>();
    /** Every roll line of the current run, oldest first (what the history row keeps; {@link #LOG} shows only the last few). */
    private static final java.util.ArrayList<String> RUN_LINES = new java.util.ArrayList<>();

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
        ImprintSidePanel.contributions().forEach(c -> ctx.ui().contribute(c));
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
                if (running && !once && !PlannerSession.engaged()) logRun("Inventory closed");
                PlannerSession.onClosed(running);
                AffixRun.reset();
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
    static boolean clickSlot(Minecraft mc, InventoryMenu m, int slot, String why) {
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

    /**
     * Keeps the shown tab and a running orb loop within the parts Settings → Orbing leaves on: a run of a part
     * switched off stops (as a Stop click would), and a hidden tab gives way to the first one that is on.
     */
    static void partsGuard() {
        boolean planner = OrbSettings.partOn(OrbSettings.PART_PLANNER);
        boolean onPlanner = PlannerSession.engaged() || PlannerSession.armed() || PlannerSession.active();
        if (running && (PlannerSession.engaged() ? !planner : !OrbSettings.partOn(OrbSettings.partOf(type))))
            stop("Part switched off");
        else if (!running && PlannerSession.armed() && !planner) PlannerSession.cancelWait();
        if (running || returning || PlannerSession.armed() || PlannerSession.engaged()) return;
        if (onPlanner && !planner) PlannerSession.setActive(false);
        if (!PlannerSession.active() && !OrbSettings.partOn(OrbSettings.partOf(type))) {
            for (OrbType t : OrbType.values())
                if (OrbSettings.partOn(OrbSettings.partOf(t))) {
                    type = t;
                    return;
                }
            if (planner) PlannerSession.setActive(true);
        }
    }

    /** Client tick: drives a running orb loop. */
    public static void tick(Minecraft mc) {
        partsGuard();
        Screen s = mc.gui.screen();
        boolean open = enabled() && s instanceof InventoryScreen && mc.player != null && mc.gameMode != null;
        if (returning) {
            if (open) tickReturn(mc);
            else returning = false; // closed: the server returns the cursor stack
        }
        if (open && !running && !returning && PlannerSession.armed()) {
            PlannerSession.tickArmed(mc, mc.player.inventoryMenu, System.currentTimeMillis());
            return;
        }
        if (open && !running && !returning) {
            if (AffixRun.pending()) {
                AffixRun.startPending(mc.player.inventoryMenu);
                return;
            }
            if (AffixRun.armed()) {
                AffixRun.tickArmed(mc.player.inventoryMenu, System.currentTimeMillis());
                return;
            }
        }
        if (!running) return;
        if (!open) {
            finishStop("Inventory closed"); // screen gone: no clicks, the server returns the cursor stack
            return;
        }
        InventoryMenu m = mc.player.inventoryMenu;
        long now = System.currentTimeMillis();
        if (PlannerSession.engaged()) {
            PlannerSession.tick(mc, m, now);
            return;
        }
        if (AffixRun.engaged()) {
            AffixRun.tick(mc, m, now);
            return;
        }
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
                OrbItem before = OrbItem.of(st, type);
                // DR may update the tooltip after the stored roll that settled the last orb: check the item as it is
                // now
                // before paying another orb
                int metNow = once ? -1 : rules().metSet(before.rolls(), affixSkip());
                if (metNow >= 0) {
                    lastMet = metNow;
                    LOGGER.info("[orbing] targets met before the next orb: {}", Strip.strip(rollText(before)));
                    targetsReached(metNow, st, before);
                    return;
                }
                beforeQs = before.qs().toString();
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
        nextRoll();
        OrbItem after = OrbItem.of(st, type);
        lastMet = rules().metSet(after.rolls(), affixSkip());
        logRoll(after);
        state = State.IDLE;
        nextAt = now + 250 + (long) (Math.random() * 150);
        if (deferredStop != null) finishStop(deferredStop);
        else if (lastMet >= 0) targetsReached(lastMet, st, after);
        else if (OrbRun.limitReached(runLimit, used)) stop(once ? "" : "Orb limit reached");
    }

    /** What the run skips: with Divinity's "Use affixes" the rows an affix converts. */
    static java.util.function.Predicate<String> affixSkip() {
        return DivinityAffixes.skipFor(type == OrbType.DIVINITY && OrbSettings.divinityAffixes());
    }

    /** A set is met: the run ends, handing the lines an affix finishes to the affix step when the item still lacks them. */
    private static void targetsReached(int set, ItemStack st, OrbItem it) {
        if (type == OrbType.DIVINITY && OrbSettings.divinityAffixes() && AffixRun.queue(rules(), set, st, it.rolls())) {
            stop("§aDivinity done (Set " + (set + 1) + "), applying affixes");
            return;
        }
        stop("§aTargets reached (Set " + (set + 1) + ")");
    }

    private static String rollText(OrbItem it) {
        return OrbRunLog.rollLine(rollNo, it.rows(), rules().merged());
    }

    private static void logRoll(OrbItem after) {
        String line = rollText(after);
        // every roll with its values in the game log, so a report of a missed stop can be checked
        LOGGER.info("[orbing] roll {} met={} {}", rollNo, lastMet, Strip.strip(OrbRunLog.valuesLine(after.rows())));
        LOG.addFirst(line);
        while (LOG.size() > LOG_ROWS) LOG.removeLast();
        addRunLine(line);
    }

    private static void addRunLine(String line) {
        RUN_LINES.add(line);
        if (RUN_LINES.size() > 2 * OrbLog.MAX_ROLLS)
            RUN_LINES.subList(0, OrbLog.MAX_ROLLS).clear();
    }

    /** The current run's roll lines (a copy, capped), for its history row. */
    static java.util.List<String> runLines() {
        return OrbLog.capRolls(RUN_LINES);
    }

    /** Forgets the roll lines and the roll numbering of the run before (a run starts), so each run counts from #1. */
    static void clearRunLines() {
        RUN_LINES.clear();
        rollNo = 0;
    }

    /** Counts a roll of the current run and returns its number. */
    static int nextRoll() {
        return ++rollNo;
    }

    /** The run's start, kept for the history record written when it stops. */
    private static void snapshotRun(OrbItem it) {
        clearRunLines();
        snapshot = OrbRunLog.snapshot(
                it,
                rules(),
                type,
                OrbSettings.minimumPct(type),
                OrbSettings.minimum(type),
                ODDS,
                markedName,
                affixSkip());
    }

    private static void logRun(String why) {
        OrbLog.Run r = OrbRunLog.record(snapshot, used, lastMet, why);
        if (r != null) {
            r.rolls = runLines();
            OrbLog.run(r);
        }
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
            int met = rules().metSet(it.rolls(), affixSkip());
            if (met >= 0) {
                // Divinity has nothing to roll: only the affix lines are open (the step starts on the next tick)
                boolean affixes = type == OrbType.DIVINITY
                        && OrbSettings.divinityAffixes()
                        && AffixRun.queue(rules(), met, m.getSlot(slot).getItem(), it.rolls());
                stopReason = affixes ? "" : "§aTargets already met";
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
        if (wasRunning && !once) {
            if (PlannerSession.engaged()) PlannerSession.onStopped(why);
            else if (AffixRun.engaged()) AffixRun.onStopped(why);
            else logRun(why);
        }
        running = false;
        once = false;
        state = State.IDLE;
        deferredStop = null;
        if (wasRunning || !why.isEmpty()) stopReason = why;
        if (origin >= 0) beginReturn();
        else origin = -1;
    }

    /** We hold the orb stack: gives it back once the cursor is settled. */
    static void beginReturn() {
        returning = true;
        returnDeadline = System.currentTimeMillis() + 8000L;
        returnClickAt = 0;
        returnTries = 0;
        tickReturn(Minecraft.getInstance());
    }

    // ---- the planner run's use of the click, wait and return machinery (PlannerSession)

    static boolean returning() {
        return returning;
    }

    static boolean inFlight() {
        return state == State.CLICKED;
    }

    /** An orb was clicked onto the item: wait for DR's answer. */
    static void flight() {
        state = State.CLICKED;
    }

    /** DR answered: pauses 250-400 ms and returns the stop that was requested meanwhile (null for none). */
    static String endFlight(long now) {
        state = State.IDLE;
        nextAt = now + 250 + (long) (Math.random() * 150);
        return deferredStop;
    }

    static long nextAt() {
        return nextAt;
    }

    static void delay(long until) {
        nextAt = until;
    }

    static void setOrigin(int slot) {
        origin = slot;
    }

    static void stopRun(String why) {
        stop(why);
    }

    static void finishRun(String why) {
        finishStop(why);
    }

    static void setStopReason(String why) {
        stopReason = why;
    }

    static void logLine(String line) {
        LOG.addFirst(line);
        while (LOG.size() > LOG_ROWS) LOG.removeLast();
        addRunLine(line);
    }

    /** Starts (or resumes) a planner run: the run loop goes, the cursor is empty. */
    static void beginRun(int limit) {
        running = true;
        once = false;
        runLimit = limit;
        stopReason = "";
        state = State.IDLE;
        nextAt = 0;
        origin = -1;
        pickups = 0;
        deferredStop = null;
    }

    private static OrbRun.Cursor cursorNow(InventoryMenu m) {
        OrbRun.Cursor c = OrbInventory.cursor(m, type);
        // the planner's orbs (also while its stack goes back after the run ended) are not Reforge or Divinity orbs
        return c == OrbRun.Cursor.OTHER
                        && (PlannerSession.cursor(m) == OrbRun.Cursor.ORB || AffixRun.cursor(m) == OrbRun.Cursor.ORB)
                ? OrbRun.Cursor.ORB
                : c;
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
                state == State.CLICKED || recent, cursorNow(m), markedDupe == null || slot > 0, to)) {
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
                if (cursorNow(m) == OrbRun.Cursor.ORB) giveUpReturn(m); // no free slot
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
        boolean
                reforge =
                        !OrbItem.of(st, OrbType.REFORGE).lines().isEmpty()
                                || (PlannerSession.active() && PlanItemReader.read(st) != null),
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
        LOGGER.info("[orbing] panel collapsed by another panel opening (running={})", running);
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
        if (OrbLine.isAvg(rowKey)) return null; // an average has no even spread to snap to: plain 5 % steps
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
            LOGGER.info("[orbing] panel collapsed by its collapse button (running={})", running);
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
        } else if (k.equals("affixes")) {
            if (!running && !AffixRun.armed()) OrbSettings.toggleDivinityAffixes();
        } else if (k.equals("run")) {
            if (running) stop("Stopped");
            else if (AffixRun.armed()) AffixRun.cancel();
            else if (AffixRun.pending()) AffixRun.reset();
            else if (PlannerSession.armed()) PlannerSession.cancelWait();
            else if (PlannerSession.active()) {
                markMode = false;
                int sl = findMarked(m);
                if (returning) stopReason = "Returning the orbs, one moment";
                else if (sl < 0) stopReason = "Mark an item first";
                else PlannerSession.start(m, sl);
            } else {
                markMode = false;
                start(m, false);
            }
        } else if (running || PlannerSession.armed() || AffixRun.armed() || AffixRun.pending()) {
            // everything below edits the run's setup: locked while it is going
        } else if (k.equals("mark")) {
            markMode = !markMode;
            stopReason = "";
        } else if (k.equals("plan")) {
            PlannerSession.setActive(true);
            LOG.clear();
            stopReason = "";
        } else if (PlannerSession.active() && PlannerPanel.press(k, m)) {
            // a planner panel button
        } else if (k.equals("unmark")) {
            PlannerSession.reset();
            AffixRun.reset();
            markedDupe = null;
            markedName = "";
            cachedSlot = -1;
            markMode = false;
            LOG.clear();
            stopReason = "";
        } else if (k.startsWith("type:")) {
            type = OrbType.values()[Integer.parseInt(k.substring(5))];
            AffixRun.reset();
            PlannerSession.setActive(false);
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
