package com.drtheory.companion.feature.orbing;

import static com.drtheory.companion.feature.orbing.OrbingModule.*;

import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.config.OrbSettings;
import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.orbing.imprint.api.AutoImprints;
import com.drtheory.companion.feature.orbing.model.MarkQueue;
import com.drtheory.companion.feature.orbing.model.OrbMarking;
import com.drtheory.companion.feature.orbing.model.OrbRunLog;
import com.drtheory.companion.feature.orbing.planner.api.Planner;
import com.drtheory.companion.platform.item.ItemRefusals;
import com.drtheory.companion.platform.item.ItemSnbt;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

/**
 * The orbing run: the state machine behind Start / Orb x1 / Stop (click, settle, stop, return the cursor stack), the
 * mark queue and the readers the panels and the planner use. {@link OrbingModule} wires it into the inventory screen;
 * {@link OrbingState} is the narrow view of it the planner reads.
 */
public final class OrbRunner {
    private static final Planner PLANNER = Planner.get();

    enum State {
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
    /** A Reforge or Divinity sample run (the maintainer tool, see {@link OrbSample}): no targets, no stop on a hit, no history row. */
    private static boolean sampling;

    private static List<OrbToolsHook.Entry> sampleBefore = List.of();
    private static int cachedSlot = -1;
    /** The page, the edited rule set and the orb limit are kept in {@link HelperStore}; {@link #refresh} copies them here. */
    private static OrbType type = OrbType.REFORGE;

    private static int activeSet;
    private static int limitOverride = -1;
    /** The queue went on after an item was done: the next item is checked and started once the orbs are back. */
    private static boolean advancePending, resuming;

    private static long resumeDeadline;
    /** The two-click confirmation of the Reset button. */
    public static final com.drtheory.companion.ui.ListScreenParts.TwoClick RESET =
            new com.drtheory.companion.ui.ListScreenParts.TwoClick(System::currentTimeMillis);

    static final String CHAOSED_REASON = "§cChaotic items cannot have orbs applied to them";
    /** The most lines the panel's log shows. */
    static final int LOG_ROWS = 6;

    static final ArrayDeque<String> LOG = new ArrayDeque<>();
    /** Every roll line of the current run, oldest first (what the history row keeps; {@link #LOG} shows only the last few). */
    static final java.util.ArrayList<String> RUN_LINES = new java.util.ArrayList<>();

    // ------------------------------------------------------------------ inventory access

    /** Menu slot holding the marked item (cached, re-verified), or -1. */
    public static int findMarked(InventoryMenu m) {
        String d = markedDupe();
        if (d == null || m == null) return -1;
        return cachedSlot = OrbInventory.findMarked(m, d, cachedSlot);
    }

    static final Logger LOGGER = ModInfo.LOGGER;
    static final String PROTECTED = OrbMarking.PROTECTED;
    static final String ORBS_ON_CURSOR = "§eOrbs on cursor — click an empty slot";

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
        refresh();
        return HelperStore.rules(ruleKey());
    }

    static String ruleKey() {
        String d = markedDupe();
        return (d == null ? "" : d) + "|" + type;
    }

    static void saveRules() {
        HelperStore.saveRules(ruleKey(), rules());
    }

    /** Takes the page, rule set and limit from the store (another character's folder may have been bound). */
    static void refresh() {
        type = HelperStore.type();
        activeSet = HelperStore.set();
        limitOverride = HelperStore.limit();
    }

    static void setType(OrbType t) {
        type = t;
        HelperStore.setType(t);
    }

    static void setActiveSet(int i) {
        activeSet = i;
        HelperStore.setSet(i);
    }

    /** The orb limit in force, 0 = none ("No cap" or a limit of 0). */
    static int limit() {
        return OrbSettings.noCap() ? 0 : shownLimit();
    }

    /** The limit number the panel shows (kept while "No cap" is on). */
    static int shownLimit() {
        refresh();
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
        boolean onPlanner = PLANNER.engaged() || PLANNER.armed() || PLANNER.active();
        if (running && (PLANNER.engaged() ? !planner : !OrbSettings.partOn(OrbSettings.partOf(type))))
            stop("Part switched off");
        else if (!running && PLANNER.armed() && !planner) PLANNER.cancelWait();
        if (running || returning || PLANNER.armed() || PLANNER.engaged()) return;
        if (onPlanner && !planner) PLANNER.setActive(false);
        if (!PLANNER.active() && !OrbSettings.partOn(OrbSettings.partOf(type))) {
            for (OrbType t : OrbType.values())
                if (OrbSettings.partOn(OrbSettings.partOf(t))) {
                    setType(t);
                    return;
                }
            if (planner) PLANNER.setActive(true);
        }
    }

    /** Client tick: drives a running orb loop. */
    static void tick(Minecraft mc) {
        refresh();
        partsGuard();
        Screen s = mc.gui.screen();
        boolean open = enabled() && s instanceof InventoryScreen && mc.player != null && mc.gameMode != null;
        if (returning) {
            if (open) tickReturn(mc);
            else returning = false; // closed: the server returns the cursor stack
        }
        if (open && !running && !returning && PLANNER.armed()) {
            PLANNER.tickArmed(mc, mc.player.inventoryMenu, System.currentTimeMillis());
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
        if (open
                && advancePending
                && !running
                && !returning
                && !PLANNER.engaged()
                && !AffixRun.pending()
                && !AffixRun.armed()
                && !PLANNER.armed()) {
            tickQueue(mc.player.inventoryMenu, System.currentTimeMillis());
            return;
        }
        if (!running) return;
        if (!open) {
            finishStop("Inventory closed"); // screen gone: no clicks, the server returns the cursor stack
            return;
        }
        InventoryMenu m = mc.player.inventoryMenu;
        long now = System.currentTimeMillis();
        if (PLANNER.engaged()) {
            PLANNER.tick(mc, m, now);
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
                int metNow = once || sampling ? -1 : rules().metSet(before.rolls(), affixSkip());
                if (metNow >= 0) {
                    lastMet = metNow;
                    LOGGER.info("[orbing] targets met before the next orb: {}", Strip.strip(rollText(before)));
                    targetsReached(metNow, st, before);
                    return;
                }
                beforeQs = before.qs().toString();
                if (sampling) sampleBefore = OrbSample.entries(st, type);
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
    static void settle(Minecraft mc, InventoryMenu m, ItemStack st, long now) {
        used++;
        if (sampling) {
            sampleSettle(st, now);
            return;
        }
        nextRoll();
        OrbItem after = OrbItem.of(st, type);
        lastMet = rules().metSet(after.rolls(), affixSkip());
        logRoll(after);
        state = State.IDLE;
        nextAt = now + 250 + (long) (Math.random() * 150);
        String buffOff = buffOffReason(after);
        if (buffOff != null) {
            LOGGER.info("[orbing] {}", Strip.strip(buffOff));
            finishStop(buffOff);
        } else if (deferredStop != null) finishStop(deferredStop);
        else if (lastMet >= 0) targetsReached(lastMet, st, after);
        else if (imprintNow(after)) return;
        else if (OrbRun.limitReached(runLimit, used)) stop(once ? "" : "Orb limit reached");
    }

    /**
     * Divinity's Imprint plan: when the hardest target line of the active set just rolled at its target, the run stops so
     * the player imprints it (the Enchanter's auto-imprint has that line preselected). True when it stopped.
     */
    static boolean imprintNow(OrbItem after) {
        if (type != OrbType.DIVINITY || !OrbSettings.divinityImprint() || AffixRun.engaged()) return false;
        java.util.function.Predicate<String> skip = affixSkip();
        ImprintFirst.Pick p = ImprintFirst.decide(
                true, after.rows(), false, rules().fractionSets(skip).get(activeSet), OrbSettings.minimum(type));
        if (p == null) return false;
        AutoImprints.get().preselect(p.stat());
        String value = "";
        for (OrbLine.Row r : after.rows())
            if (r.rowKey().equals(p.rowKey())) value = r.spread().format(r.value());
        stop("§eImprint " + p.label() + " now (" + value + "): it meets its target");
        return true;
    }

    /** An orb of a sample run landed: hands the result to the tools and goes on until the count is reached. */
    static void sampleSettle(ItemStack st, long now) {
        OrbSample.record(type.name(), st, used, sampleBefore, OrbSample.entries(st, type));
        state = State.IDLE;
        nextAt = now + 250 + (long) (Math.random() * 150);
        if (deferredStop != null) finishStop(deferredStop);
        else if (OrbRun.limitReached(runLimit, used)) {
            stop(OrbSample.DONE);
            OrbSample.itemDone();
        }
    }

    /** Drops the wait for the queue's next item (the Sample queue was stopped between two items). */
    static void cancelAdvance() {
        advancePending = false;
        resuming = false;
        stopReason = "Stopped";
    }

    /**
     * The stop reason when this roll shows a value under the floor of the run's minimum (impossible with the Enchanter
     * buff on): the estimate was made for a minimum DR isn't applying. Null for other orbs and rolls that fit.
     */
    static String buffOffReason(OrbItem after) {
        if ((type != OrbType.REFORGE && type != OrbType.DIVINITY) || PLANNER.engaged() || AffixRun.engaged())
            return null;
        String line = OrbOdds.buffOffRow(after.rows(), OrbSettings.minimum(type));
        return line == null ? null : OrbRun.buffOffMessage(line, OrbSettings.minimumPct(type));
    }

    /** What the run skips: with Divinity's "Use affixes" the rows an affix converts. */
    static java.util.function.Predicate<String> affixSkip() {
        return DivinityAffixes.skipFor(type == OrbType.DIVINITY && OrbSettings.divinityAffixes());
    }

    /** A set is met: the run ends, handing the lines an affix finishes to the affix step when the item still lacks them. */
    static void targetsReached(int set, ItemStack st, OrbItem it) {
        boolean queued = !once;
        if (type == OrbType.DIVINITY && OrbSettings.divinityAffixes() && AffixRun.queue(rules(), set, st, it.rolls())) {
            stop("§aDivinity done (Set " + (set + 1) + "), applying affixes");
            return;
        }
        stop("§aTargets reached (Set " + (set + 1) + ")");
        if (queued) itemDone();
    }

    static String rollText(OrbItem it) {
        return OrbRunLog.rollLine(rollNo, it.rows(), rules().merged());
    }

    static void logRoll(OrbItem after) {
        String line = rollText(after);
        // every roll with its values in the game log, so a report of a missed stop can be checked
        LOGGER.info("[orbing] roll {} met={} {}", rollNo, lastMet, Strip.strip(OrbRunLog.valuesLine(after.rows())));
        LOG.addFirst(line);
        while (LOG.size() > LOG_ROWS) LOG.removeLast();
        addRunLine(line);
    }

    static void addRunLine(String line) {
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

    /** The marked item's dupe id and stored tag when the run started (the tag a record keeps when the item is gone at the end). */
    private static String startDupe, startSnbt = "";

    /** The run's start, kept for the history record written when it stops. */
    static void snapshotRun(OrbItem it) {
        clearRunLines();
        startDupe = markedDupe();
        startSnbt = markedSnbt();
        snapshot = OrbRunLog.snapshot(
                it,
                rules(),
                type,
                OrbSettings.minimumPct(type),
                OrbSettings.minimum(type),
                ODDS,
                markedName(),
                affixSkip());
    }

    static void logRun(String why) {
        OrbLog.Run r = OrbRunLog.record(snapshot, used, lastMet, why);
        if (r != null) {
            r.rolls = runLines();
            String now = markedSnbt();
            r.snbt = now.isEmpty() || !java.util.Objects.equals(startDupe, markedDupe()) ? startSnbt : now;
            OrbLog.run(r);
        }
    }

    static boolean sampling() {
        return sampling;
    }

    /**
     * Starts a Reforge or Divinity sample ({@link OrbSample}): {@code count} orbs of {@code t} on the marked item, no targets and no
     * affix step, every result handed to the tools. The page is switched to {@code t} (the run reads the orb's lines and stack).
     */
    static void startSample(InventoryMenu m, OrbType t, int count) {
        if (returning) {
            stopReason = "Returning the orbs, one moment";
            return;
        }
        int slot = findMarked(m);
        if (slot < 0) {
            stopReason = "Mark an item first";
            return;
        }
        if (OrbInventory.chaosed(m.getSlot(slot).getItem())) {
            stopReason = CHAOSED_REASON;
            return;
        }
        if (OrbItem.of(m.getSlot(slot).getItem(), t).rows().isEmpty()) {
            stopReason = "The item has no " + t.label + " lines";
            return;
        }
        markMode = false;
        setType(t);
        used = 0;
        once = false;
        sampling = true;
        sampleBefore = List.of();
        runLimit = count;
        running = true;
        stopReason = "";
        state = State.IDLE;
        nextAt = 0;
        origin = -1;
        pickups = 0;
        lastMet = -1;
        deferredStop = null;
        clearRunLines();
    }

    static void start(InventoryMenu m, boolean single) {
        if (returning) {
            stopReason = "Returning the orbs, one moment";
            return;
        }
        int slot = findMarked(m);
        if (slot < 0) {
            stopReason = "Mark an item first";
            return;
        }
        if (OrbInventory.chaosed(m.getSlot(slot).getItem())) {
            stopReason = CHAOSED_REASON;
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
            if (met < 0) {
                String locked = ImprintFirst.blocked(
                        rules().fractionSets(affixSkip()), rules().effectiveMust(affixSkip()), it.rows(), rules());
                if (locked != null) {
                    stopReason = "§c" + locked + ": locked below its target, no set can be met";
                    return;
                }
            }
            if (met >= 0) {
                // Divinity has nothing to roll: only the affix lines are open (the step starts on the next tick)
                boolean affixes = type == OrbType.DIVINITY
                        && OrbSettings.divinityAffixes()
                        && AffixRun.queue(rules(), met, m.getSlot(slot).getItem(), it.rolls());
                stopReason = affixes ? "" : "§aTargets already met";
                return;
            }
        }
        sampling = false;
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
    static void stop(String why) {
        if (running && state == State.CLICKED) {
            if (deferredStop == null) deferredStop = why;
            stopReason = "§eStopping after this orb";
            return;
        }
        finishStop(why);
    }

    static void finishStop(String why) {
        boolean wasRunning = running;
        if (wasRunning && (sampling || PLANNER.sampling())) OrbSample.stopped(why);
        if (wasRunning && !once) {
            if (PLANNER.engaged()) PLANNER.onStopped(why);
            else if (AffixRun.engaged()) AffixRun.onStopped(why);
            else if (!sampling) logRun(why);
        }
        running = false;
        sampling = false;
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

    static OrbRun.Cursor cursorNow(InventoryMenu m) {
        OrbRun.Cursor c = OrbInventory.cursor(m, type);
        // the planner's orbs (also while its stack goes back after the run ended) are not Reforge or Divinity orbs
        return c == OrbRun.Cursor.OTHER
                        && (PLANNER.cursor(m) == OrbRun.Cursor.ORB || AffixRun.cursor(m) == OrbRun.Cursor.ORB)
                ? OrbRun.Cursor.ORB
                : c;
    }

    /**
     * Puts the orb stack back (see {@link OrbRun#returnAction}) and keeps at it until the cursor is empty: it never clicks
     * while an orb is in flight or the cursor shows something else (a second click would be a second orb), re-sends the
     * click when the server put the stack back on the cursor, and when it cannot (no free slot, refused, 8 s) it leaves the
     * run's panel on "Orbs on cursor — click an empty slot" so the player does it; clicks are free again then.
     */
    static void tickReturn(Minecraft mc) {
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
                state == State.CLICKED || recent, cursorNow(m), markedDupe() == null || slot > 0, to)) {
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

    static void giveUpReturn(InventoryMenu m) {
        if (OrbInventory.carriedOrb()) stopReason = ORBS_ON_CURSOR;
        LOGGER.warn(
                "[orbing] could not return the orbs (carried={}, tries={})",
                OrbInventory.describe(m.getCarried()),
                returnTries);
        endReturn();
    }

    static void endReturn() {
        returning = false;
        origin = -1;
        returnClickAt = 0;
        returnTries = 0;
    }

    // ------------------------------------------------------------------ marking

    static void tryMark(InventoryMenu m, Slot slot) {
        ItemStack st = slot.getItem();
        markMode = false;
        String d = OrbInventory.dupe(st);
        boolean
                reforge =
                        !OrbItem.of(st, OrbType.REFORGE).lines().isEmpty()
                                || ((PLANNER.active() || OrbSample.shown()) && PlanItemReader.read(st) != null),
                divinity = !OrbItem.of(st, OrbType.DIVINITY).lines().isEmpty();
        if (OrbInventory.chaosed(st)) {
            stopReason = CHAOSED_REASON;
            return;
        }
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
        MarkQueue q = HelperStore.queue();
        boolean first = q.size() == 0;
        switch (q.add(d, st.getHoverName().getString())) {
            case DUPLICATE -> {
                stopReason = "§7Already in the queue";
                return;
            }
            case FULL -> {
                stopReason = "The queue is full (" + MarkQueue.MAX + " items)";
                return;
            }
            default -> {}
        }
        HelperStore.saveQueue();
        if (first) {
            cachedSlot = slot.index;
            setActiveSet(0);
            setType(OrbMarking.typeFor(type, reforge, divinity));
            LOG.clear();
        }
        stopReason = "";
    }

    // ------------------------------------------------------------------ queue and reset

    /** The queue's first item changed (or it emptied): the run setup of the old one is dropped. */
    static void headChanged() {
        PLANNER.reset();
        AffixRun.reset();
        cachedSlot = -1;
        markMode = false;
        advancePending = false;
        resuming = false;
        LOG.clear();
        stopReason = "";
    }

    static void removeFromQueue(int index) {
        HelperStore.queue().remove(index);
        HelperStore.saveQueue();
        if (index == 0) headChanged();
    }

    /** The page a Reset applies to (the confirmation is per page). */
    static String resetPage() {
        return PLANNER.active() ? "planner" : type.name();
    }

    /** Reset: the page's targets, tab state, limit and the queue go back to the defaults; the other pages keep theirs. */
    static void resetPageNow() {
        if (PLANNER.active()) PLANNER.resetSetup();
        HelperStore.resetPage(type);
        RESET.clear();
        headChanged();
        refresh();
        stopReason = "§aPage reset";
    }

    /** Whether the Reset button is waiting for its second click. */
    static boolean resetArmed() {
        return RESET.armedFor(resetPage());
    }

    /** The queue's length (the panel lists it from two items). */
    static List<MarkQueue.Entry> queueItems() {
        return HelperStore.queue().items();
    }

    /** The marked item is done (targets reached or the goal met): the queue goes on to the next item once the orbs are back. */
    static void itemDone() {
        if (HelperStore.queue().size() > 1) {
            advancePending = true;
            resuming = false;
        }
    }

    static MarkQueue.Seen seen(InventoryMenu m, MarkQueue.Entry e) {
        int sl = OrbInventory.findMarked(m, e.dupe(), -1);
        if (sl < 0) return MarkQueue.Seen.MISSING;
        return OrbInventory.chaosed(m.getSlot(sl).getItem()) ? MarkQueue.Seen.CHAOSED : MarkQueue.Seen.READY;
    }

    static void pauseQueue(String why) {
        OrbSample.endQueue();
        advancePending = false;
        resuming = false;
        stopReason = "§eQueue paused: " + why;
        LOG.addFirst(stopReason);
        while (LOG.size() > LOG_ROWS) LOG.removeLast();
    }

    /** One tick of the queue between two items: moves on, then starts the next item once its run can begin. */
    static void tickQueue(InventoryMenu m, long now) {
        MarkQueue q = HelperStore.queue();
        if (!resuming) {
            String from = ruleKey();
            MarkQueue.Step step = q.advance(e -> seen(m, e));
            HelperStore.saveQueue();
            for (String n : step.notes()) {
                LOG.addFirst("§e" + n);
                while (LOG.size() > LOG_ROWS) LOG.removeLast();
            }
            cachedSlot = -1;
            if (step.finished()) {
                OrbSample.endQueue();
                advancePending = false;
                stopReason = "§aQueue finished";
                return;
            }
            AffixRun.reset(); // the affix step of the finished item must not outlive it (it locks the panel)
            if (step.next() != null) HelperStore.carryRules(from, ruleKey());
            if (!step.pause().isEmpty()) {
                pauseQueue(step.pause());
                return;
            }
            resuming = true;
            resumeDeadline = now + 15_000;
            stopReason = "";
            return;
        }
        int slot = findMarked(m);
        if (slot < 0) {
            pauseQueue(markedName() + " is not in the inventory");
            return;
        }
        if (OrbSample.queueOn()) {
            OrbSample.startCurrent(m);
            if (running) advancePending = resuming = false;
            else pauseQueue(stopReason.replaceAll("§.", ""));
            return;
        }
        if (PLANNER.active()) {
            PLANNER.prepareAndStart(m, slot);
            if (PLANNER.engaged()) {
                advancePending = resuming = false;
            } else if (!stopReason.equals(Planner.WAITING) && !stopReason.equals(Planner.CURSOR_FULL)
                    || now > resumeDeadline) {
                pauseQueue(stopReason.replaceAll("§.", ""));
            }
            return;
        }
        start(m, false);
        if (running || AffixRun.pending()) {
            advancePending = resuming = false;
        } else if (stopReason.contains("already met")) {
            resuming = false; // nothing to roll for this one: the next tick goes on to the next
        } else pauseQueue(stopReason.replaceAll("§.", ""));
    }

    // ------------------------------------------------------------------ panel

    // what the panel's view reads
    static boolean running() {
        return running;
    }

    static boolean markMode() {
        return markMode;
    }

    /** The dupe id of the item being worked on (the queue's first), or null. */
    static String markedDupe() {
        MarkQueue.Entry e = HelperStore.queue().head();
        return e == null ? null : e.dupe();
    }

    static String markedName() {
        MarkQueue.Entry e = HelperStore.queue().head();
        return e == null ? "" : e.name();
    }

    /** The marked item's stored tag as it is now, or "" when it is not in the inventory or cannot be encoded. */
    static String markedSnbt() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return "";
        InventoryMenu m = mc.player.inventoryMenu;
        int slot = findMarked(m);
        if (slot < 0) return "";
        String s = ItemSnbt.encode(m.getSlot(slot).getItem());
        return s == null ? "" : s;
    }

    static String stopReason() {
        return stopReason;
    }

    static int used() {
        return used;
    }

    static OrbType type() {
        refresh();
        return type;
    }

    static int activeSet() {
        refresh();
        return activeSet;
    }

    static ArrayDeque<String> log() {
        return LOG;
    }

    // ------------------------------------------------------------------ clicks

    /** The queue position (1 = the item being worked) of the item in menu slot {@code index}, 0 when it is not queued. */
    static int queueNumber(int index) {
        InventoryMenu m = OrbInventory.menu();
        if (m == null || !enabled() || index <= 0 || index >= m.slots.size()) return 0;
        if (!(Minecraft.getInstance().gui.screen() instanceof InventoryScreen)) return 0;
        List<MarkQueue.Entry> q = HelperStore.queue().items();
        if (q.isEmpty()) return 0;
        String d = OrbInventory.dupe(m.getSlot(index).getItem());
        if (d == null) return 0;
        for (int i = 0; i < q.size(); i++) if (q.get(i).dupe().equals(d)) return i + 1;
        return 0;
    }

    /** Whether {@code index} is the menu slot of the marked item (the outline's slot). */
    static boolean isMarkedSlot(int index) {
        InventoryMenu m = OrbInventory.menu();
        return enabled()
                && markedDupe() != null
                && m != null
                && Minecraft.getInstance().gui.screen() instanceof InventoryScreen
                && index > 0
                && index == findMarked(m);
    }

    /** A limit step; while "No cap" is on it turns the cap back on first. */
    static void stepLimit(boolean up, boolean shift) {
        if (OrbSettings.noCap()) OrbSettings.toggleNoCap();
        limitOverride = OrbSettings.stepPanelLimit(shownLimit(), up, shift);
        HelperStore.setLimit(limitOverride);
    }

    /** The inventory screen closed: the server returns a cursor stack itself, so the run is dropped without clicking. */
    static void onScreenClosed() {
        // Closed: the server returns a cursor stack itself, a click now would hit a closed container.
        LOGGER.info(
                "[orbing] screen closed, running={} returning={} carried={}",
                running,
                returning,
                OrbInventory.describe(OrbInventory.carried()));
        if (running && sampling) OrbSample.stopped("Inventory closed");
        else if (running && !once && !PLANNER.engaged()) logRun("Inventory closed");
        PLANNER.onClosed(running);
        AffixRun.reset();
        running = false;
        sampling = false;
        once = false;
        state = State.IDLE;
        origin = -1;
        markMode = false;
        returning = false;
        deferredStop = null;
    }

    /** A run or the return of the orb stack is going. */
    static boolean busy() {
        return running || returning;
    }

    /** The run or the return is under way, or an orb stack is held ({@code origin >= 0}). */
    static boolean involved() {
        return running || returning || origin >= 0;
    }

    /** An orb click was sent and DR has not answered yet. */
    static boolean clicked() {
        return state == State.CLICKED;
    }

    static void setMarkMode(boolean on) {
        markMode = on;
    }

    /** Closing the screen with the run going: stops it, and finishes the return of the orb stack when it is the one pending. */
    static void closeStop(Minecraft mc) {
        if (running) stop("Stopped"); // puts the orb stack back before the close packet (unless an orb is in flight)
        if (returning) tickReturn(mc);
    }

    private OrbRunner() {}
}
