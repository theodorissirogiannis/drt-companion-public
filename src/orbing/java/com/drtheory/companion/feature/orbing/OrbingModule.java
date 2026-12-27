package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.config.OrbSettings;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.core.domain.item.RangeSpread;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.orbing.model.MarkQueue;
import com.drtheory.companion.feature.orbing.model.OrbMarking;
import com.drtheory.companion.feature.orbing.model.OrbOddsRows;
import com.drtheory.companion.feature.orbing.model.OrbPanelLayout;
import com.drtheory.companion.feature.orbing.model.OrbRunLog;
import com.drtheory.companion.platform.Screens;
import com.drtheory.companion.platform.dialog.DialogState;
import com.drtheory.companion.platform.item.ItemRefusals;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.ui.PanelGroup;
import com.drtheory.companion.ui.PanelLayout;
import com.drtheory.companion.ui.PressMask;
import com.mojang.blaze3d.platform.InputConstants;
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
    static final com.drtheory.companion.ui.ListScreenParts.TwoClick RESET =
            new com.drtheory.companion.ui.ListScreenParts.TwoClick(System::currentTimeMillis);

    static final String CHAOSED_REASON = "§cChaotic items cannot have orbs applied to them";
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
                if (running && sampling) OrbSample.stopped("Inventory closed");
                else if (running && !once && !PlannerSession.engaged()) logRun("Inventory closed");
                PlannerSession.onClosed(running);
                AffixRun.reset();
                running = false;
                sampling = false;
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
        String d = markedDupe();
        if (d == null || m == null) return -1;
        return cachedSlot = OrbInventory.findMarked(m, d, cachedSlot);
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
        refresh();
        return HelperStore.rules(ruleKey());
    }

    private static String ruleKey() {
        String d = markedDupe();
        return (d == null ? "" : d) + "|" + type;
    }

    private static void saveRules() {
        HelperStore.saveRules(ruleKey(), rules());
    }

    /** Takes the page, rule set and limit from the store (another character's folder may have been bound). */
    static void refresh() {
        type = HelperStore.type();
        activeSet = HelperStore.set();
        limitOverride = HelperStore.limit();
    }

    private static void setType(OrbType t) {
        type = t;
        HelperStore.setType(t);
    }

    private static void setActiveSet(int i) {
        activeSet = i;
        HelperStore.setSet(i);
    }

    /** The orb limit in force, 0 = none ("No cap" or a limit of 0). */
    private static int limit() {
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
        boolean onPlanner = PlannerSession.engaged() || PlannerSession.armed() || PlannerSession.active();
        if (running && (PlannerSession.engaged() ? !planner : !OrbSettings.partOn(OrbSettings.partOf(type))))
            stop("Part switched off");
        else if (!running && PlannerSession.armed() && !planner) PlannerSession.cancelWait();
        if (running || returning || PlannerSession.armed() || PlannerSession.engaged()) return;
        if (onPlanner && !planner) PlannerSession.setActive(false);
        if (!PlannerSession.active() && !OrbSettings.partOn(OrbSettings.partOf(type))) {
            for (OrbType t : OrbType.values())
                if (OrbSettings.partOn(OrbSettings.partOf(t))) {
                    setType(t);
                    return;
                }
            if (planner) PlannerSession.setActive(true);
        }
    }

    /** Client tick: drives a running orb loop. */
    public static void tick(Minecraft mc) {
        refresh();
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
        if (open
                && advancePending
                && !running
                && !returning
                && !PlannerSession.engaged()
                && !AffixRun.pending()
                && !AffixRun.armed()
                && !PlannerSession.armed()) {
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
    private static void settle(Minecraft mc, InventoryMenu m, ItemStack st, long now) {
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
    private static boolean imprintNow(OrbItem after) {
        if (type != OrbType.DIVINITY || !OrbSettings.divinityImprint() || AffixRun.engaged()) return false;
        java.util.function.Predicate<String> skip = affixSkip();
        ImprintFirst.Pick p = ImprintFirst.decide(
                true, after.rows(), false, rules().fractionSets(skip).get(activeSet), OrbSettings.minimum(type));
        if (p == null) return false;
        AutoImprint.preselect(p.stat());
        String value = "";
        for (OrbLine.Row r : after.rows())
            if (r.rowKey().equals(p.rowKey())) value = r.spread().format(r.value());
        stop("§eImprint " + p.label() + " now (" + value + "): it meets its target");
        return true;
    }

    /** An orb of a sample run landed: hands the result to the tools and goes on until the count is reached. */
    private static void sampleSettle(ItemStack st, long now) {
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
    private static String buffOffReason(OrbItem after) {
        if ((type != OrbType.REFORGE && type != OrbType.DIVINITY) || PlannerSession.engaged() || AffixRun.engaged())
            return null;
        String line = OrbOdds.buffOffRow(after.rows(), OrbSettings.minimum(type));
        return line == null ? null : OrbRun.buffOffMessage(line, OrbSettings.minimumPct(type));
    }

    /** What the run skips: with Divinity's "Use affixes" the rows an affix converts. */
    static java.util.function.Predicate<String> affixSkip() {
        return DivinityAffixes.skipFor(type == OrbType.DIVINITY && OrbSettings.divinityAffixes());
    }

    /** A set is met: the run ends, handing the lines an affix finishes to the affix step when the item still lacks them. */
    private static void targetsReached(int set, ItemStack st, OrbItem it) {
        boolean queued = !once;
        if (type == OrbType.DIVINITY && OrbSettings.divinityAffixes() && AffixRun.queue(rules(), set, st, it.rolls())) {
            stop("§aDivinity done (Set " + (set + 1) + "), applying affixes");
            return;
        }
        stop("§aTargets reached (Set " + (set + 1) + ")");
        if (queued) itemDone();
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

    /** The marked item's dupe id and stored tag when the run started (the tag a record keeps when the item is gone at the end). */
    private static String startDupe, startSnbt = "";

    /** The run's start, kept for the history record written when it stops. */
    private static void snapshotRun(OrbItem it) {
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

    private static void logRun(String why) {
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
        if (wasRunning && (sampling || PlannerSession.sampling())) OrbSample.stopped(why);
        if (wasRunning && !once) {
            if (PlannerSession.engaged()) PlannerSession.onStopped(why);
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
                                || ((PlannerSession.active() || OrbSample.shown()) && PlanItemReader.read(st) != null),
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
    private static void headChanged() {
        PlannerSession.reset();
        AffixRun.reset();
        cachedSlot = -1;
        markMode = false;
        advancePending = false;
        resuming = false;
        LOG.clear();
        stopReason = "";
    }

    private static void removeFromQueue(int index) {
        HelperStore.queue().remove(index);
        HelperStore.saveQueue();
        if (index == 0) headChanged();
    }

    /** The page a Reset applies to (the confirmation is per page). */
    private static String resetPage() {
        return PlannerSession.active() ? "planner" : type.name();
    }

    /** Reset: the page's targets, tab state, limit and the queue go back to the defaults; the other pages keep theirs. */
    private static void resetPageNow() {
        if (PlannerSession.active()) PlannerSession.resetSetup();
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

    private static MarkQueue.Seen seen(InventoryMenu m, MarkQueue.Entry e) {
        int sl = OrbInventory.findMarked(m, e.dupe(), -1);
        if (sl < 0) return MarkQueue.Seen.MISSING;
        return OrbInventory.chaosed(m.getSlot(sl).getItem()) ? MarkQueue.Seen.CHAOSED : MarkQueue.Seen.READY;
    }

    private static void pauseQueue(String why) {
        OrbSample.endQueue();
        advancePending = false;
        resuming = false;
        stopReason = "§eQueue paused: " + why;
        LOG.addFirst(stopReason);
        while (LOG.size() > LOG_ROWS) LOG.removeLast();
    }

    /** One tick of the queue between two items: moves on, then starts the next item once its run can begin. */
    private static void tickQueue(InventoryMenu m, long now) {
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
        if (PlannerSession.active()) {
            PlanItemReader.Gear g = PlannerSession.gearCached(m.getSlot(slot).getItem());
            PlannerSession.sync(g);
            if (g != null) PlannerSession.ensure(PlannerSession.keyOf(g, PlanItemReader.held(m, g.tier())));
            PlannerSession.start(m, slot);
            if (PlannerSession.engaged()) {
                advancePending = resuming = false;
            } else if (!stopReason.equals(PlannerSession.WAITING) && !stopReason.equals(PlannerSession.CURSOR_FULL)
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
    private static RangeSpread spreadOf(String rowKey) {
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
        HelperStore.setLimit(limitOverride);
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
            markMode = false;
            LOGGER.info("[orbing] panel collapsed by its collapse button (running={})", running);
            OrbSettings.setCollapsed(true);
        } else if (k.equals("expand")) {
            OrbSettings.setCollapsed(false);
            PanelLayout.PANELS.collapseOthers(ID); // only one panel is open
        } else if (k.startsWith("set:"))
            setActiveSet(Integer.parseInt(k.substring(4))); // viewing other sets is fine mid-run
        else if (k.equals("lim-") || k.equals("lim+")) {
            if (!running) stepLimit(k.equals("lim+"), shift);
        } else if (k.equals("nocap")) {
            if (!running) OrbSettings.toggleNoCap();
        } else if (k.equals("affixes")) {
            if (!running && !AffixRun.armed()) OrbSettings.toggleDivinityAffixes();
        } else if (k.equals("imprint")) {
            if (!running && !AffixRun.armed()) OrbSettings.toggleDivinityImprint();
        } else if (k.equals("run")) {
            if (running) stop("Stopped");
            else if (AffixRun.armed() || AffixRun.pending()) {
                // Start with a stale affix step waiting: the step is dropped and the run starts from the page's targets
                AffixRun.reset();
                markMode = false;
                start(m, false);
            } else if (PlannerSession.armed()) PlannerSession.cancelWait();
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
        } else if (running || PlannerSession.armed()) {
            // everything below edits the run's setup: locked while it is going
        } else if (editsSetup(k) && (AffixRun.armed() || AffixRun.pending())) {
            // an edit while an affix step waits: the waiting step belongs to the old targets, so it is dropped and the
            // edit applies
            AffixRun.reset();
            return press(k, button, shift);
        } else if (k.equals("mark")) {
            markMode = !markMode;
            stopReason = "";
        } else if (k.equals("sample")) {
            if (OrbToolsHook.installed()) {
                OrbSample.setOn(true);
                PlannerSession.setActive(false);
                LOG.clear();
                stopReason = "";
            }
        } else if (k.equals("plan")) {
            OrbSample.setOn(false);
            PlannerSession.setActive(true);
            LOG.clear();
            stopReason = "";
        } else if (PlannerSession.active() && PlannerPanel.press(k, m)) {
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
            else stopReason = "§eClick Reset again to confirm";
        } else if (k.startsWith("type:")) {
            OrbSample.setOn(false);
            setType(OrbType.values()[Integer.parseInt(k.substring(5))]);
            AffixRun.reset();
            PlannerSession.setActive(false);
            LOG.clear();
            stopReason = "";
        } else if (k.equals("once")) {
            markMode = false;
            if (mc.gameMode != null) start(m, true);
        } else if (k.startsWith("t:")) {
            rules().click(
                            activeSet,
                            k.substring(2),
                            (button == InputConstants.MOUSE_BUTTON_RIGHT ? -1 : 1)
                                    * (shift ? OrbRules.FINE_STEP : OrbRules.STEP),
                            OrbSettings.minimumPct(type),
                            spreadOf(k.substring(2)));
            saveRules();
        } else if (k.startsWith("m:")) {
            rules().toggleMust(activeSet, k.substring(2));
            saveRules();
        } else return false;
        return true;
    }

    private OrbingModule() {}
}
