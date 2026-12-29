package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.config.OrbSettings;
import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.core.domain.item.RangeSpread;
import com.drtheory.companion.core.domain.orbing.PlanAction;
import com.drtheory.companion.feature.orbing.model.MarkQueue;
import com.drtheory.companion.feature.orbing.planner.api.Planner;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The Sample page's state and the sample run's start: the maintainer tool that uses the chosen orb on the marked item X times and
 * hands every result to {@link OrbToolsHook}. The page only exists while the {@code orbtools} module is installed. Reforge and
 * Divinity runs are a normal run with no target ({@link OrbRunner#startSample}), Alteration runs go through the planner's click
 * machinery ({@link Planner#startSample}); both stop on the usual guards (count reached, out of orbs, item gone, inventory
 * closed, unsafe click).
 */
public final class OrbSample {
    private static final Planner PLANNER = Planner.get();

    /** The orbs a sample can use. */
    public enum Orb {
        ALTERATION("Alteration"),
        REFORGE("Reforge"),
        DIVINITY("Divinity");

        public final String label;

        Orb(String label) {
            this.label = label;
        }

        /** The orb type a Reforge or Divinity sample runs on; null for Alteration. */
        @Nullable
        OrbType type() {
            return switch (this) {
                case REFORGE -> OrbType.REFORGE;
                case DIVINITY -> OrbType.DIVINITY;
                case ALTERATION -> null;
            };
        }
    }

    /** The count the field starts with. */
    public static final int DEFAULT_COUNT = 100;

    private static final int MAX_COUNT = 1_000_000;

    /** The stop reason of a run that reached its count. */
    public static final String DONE = "Sample done";

    private static boolean on;
    /** The queue run: it goes item to item (each with its own count) until the queue ends, a run stops early or Stop is pressed. */
    private static boolean queueOn;

    private static int queueIndex, queueTotal;
    private static final java.util.Map<String, String> COUNTS = new java.util.HashMap<>();
    private static Orb orb = Orb.ALTERATION;
    private static String countText = Integer.toString(DEFAULT_COUNT);
    private static long session;
    private static int total;

    private OrbSample() {}

    /** Whether the Sample page is the one shown (the tools are installed and its tab is picked). */
    public static boolean shown() {
        return on && OrbToolsHook.installed();
    }

    static boolean on() {
        return on;
    }

    static void setOn(boolean v) {
        on = v;
    }

    public static Orb orb() {
        return orb;
    }

    /** Picks the orb (ignored while a run is going). */
    public static void setOrb(Orb o) {
        if (!running()) orb = o;
    }

    public static String countText() {
        return countText;
    }

    /** The field's text: digits only, at most seven. */
    public static void setCountText(String t) {
        StringBuilder b = new StringBuilder();
        for (char c : t.toCharArray()) if (c >= '0' && c <= '9' && b.length() < 7) b.append(c);
        countText = b.toString();
    }

    /** The count to run: the field's number, {@link #DEFAULT_COUNT} while it is empty, at most one million. */
    public static int count() {
        if (countText.isEmpty()) return DEFAULT_COUNT;
        return (int) Math.min(MAX_COUNT, Long.parseLong(countText));
    }

    /** Whether a sample run is going (or the queue is between two items). */
    public static boolean running() {
        return queueOn || OrbRunner.running() && (OrbRunner.sampling() || PLANNER.sampling());
    }

    /** The items marked in the orbing queue, the first is the one being sampled. */
    public static List<MarkQueue.Entry> queue() {
        return OrbRunner.queueItems();
    }

    /** Whether the queue is being sampled item by item. */
    public static boolean queueOn() {
        return queueOn;
    }

    /** The item of the queue being sampled, from 1. */
    public static int queueIndex() {
        return queueIndex;
    }

    /** How many items the queue had when the sample started. */
    public static int queueTotal() {
        return queueTotal;
    }

    /** The count typed for the queued item {@code dupe}; empty uses the main count. */
    public static String countTextFor(String dupe) {
        return COUNTS.getOrDefault(dupe, "");
    }

    /** Sets the count of a queued item (digits only; empty means the main count). */
    public static void setCountFor(String dupe, String t) {
        StringBuilder b = new StringBuilder();
        for (char c : t.toCharArray()) if (c >= '0' && c <= '9' && b.length() < 7) b.append(c);
        if (b.length() == 0) COUNTS.remove(dupe);
        else COUNTS.put(dupe, b.toString());
    }

    private static int countFor(String dupe) {
        String t = COUNTS.get(dupe);
        if (t == null || t.isEmpty()) return Math.max(1, count());
        return (int) Math.max(1, Math.min(MAX_COUNT, Long.parseLong(t)));
    }

    /** Orbs used in the current (or last) run. */
    public static int done() {
        return PLANNER.sampling() ? PLANNER.used() : OrbRunner.used();
    }

    /** The count the current (or last) run was started with. */
    public static int total() {
        return total;
    }

    /** The run's status text (why it stopped, or empty). */
    public static String status() {
        return OrbRunner.stopReason();
    }

    /** Starts a run of {@link #count()} orbs of the chosen kind on the marked item. */
    public static void start() {
        InventoryMenu m = OrbInventory.menu();
        if (m == null || running()) return;
        queueTotal = HelperStore.queue().size();
        queueOn = queueTotal > 1;
        queueIndex = 1;
        startCurrent(m);
        if (!OrbRunner.running()) queueOn = false;
    }

    /** Starts the run of the queue's first item with its own count and its own session id (also called when the queue moves on). */
    static void startCurrent(InventoryMenu m) {
        MarkQueue.Entry head = HelperStore.queue().head();
        total = head == null ? Math.max(1, count()) : countFor(head.dupe());
        session = System.currentTimeMillis();
        if (orb == Orb.ALTERATION) {
            int slot = OrbRunner.findMarked(m);
            if (OrbRunner.returning()) OrbRunner.setStopReason("Returning the orbs, one moment");
            else if (slot < 0) OrbRunner.setStopReason("Mark an item first");
            else PLANNER.startSample(m, slot, total);
        } else OrbRunner.startSample(m, orb.type(), total);
    }

    /** The run of one item reached its count: the queue goes on to the next one, or ends after the last. */
    public static void itemDone() {
        if (!queueOn) return;
        if (HelperStore.queue().size() > 1) {
            queueIndex++;
            OrbRunner.itemDone();
        } else queueOn = false;
    }

    /** A sample run stopped for {@code why}: any reason but reaching the count ends the whole queue (out of orbs, Stop, closed). */
    static void stopped(String why) {
        if (!DONE.equals(why)) queueOn = false;
    }

    /** The queue stopped moving (an item is missing, the queue finished). */
    static void endQueue() {
        queueOn = false;
    }

    /** Stops the run (the orb in flight is still counted) and the queue. */
    public static void stop() {
        boolean between = queueOn && !OrbRunner.running();
        queueOn = false;
        if (between) OrbRunner.cancelAdvance();
        else if (OrbRunner.running()) OrbRunner.stopRun("Stopped");
    }

    /** How many of the chosen orb the inventory holds for the marked item's tier. */
    public static int held() {
        InventoryMenu m = OrbInventory.menu();
        if (m == null) return 0;
        if (orb == Orb.ALTERATION) {
            PlanItemReader.Gear g = marked(m);
            return g == null ? 0 : PlanItemReader.held(m, g.tier())[PlanAction.ALTERATION.ordinal()];
        }
        return OrbInventory.orbCount(m, orb.type(), false);
    }

    /** The marked item's facts; null when nothing is marked or it is not planner gear. */
    public static OrbToolsHook.@Nullable Item markedItem() {
        InventoryMenu m = OrbInventory.menu();
        if (m == null) return null;
        int slot = OrbRunner.findMarked(m);
        return slot < 0 ? null : itemOf(m.getSlot(slot).getItem());
    }

    private static PlanItemReader.@Nullable Gear marked(InventoryMenu m) {
        int slot = OrbRunner.findMarked(m);
        return slot < 0 ? null : PlanItemReader.read(m.getSlot(slot).getItem());
    }

    static OrbToolsHook.@Nullable Item itemOf(ItemStack st) {
        PlanItemReader.Gear g = PlanItemReader.read(st);
        if (g == null) return null;
        return new OrbToolsHook.Item(
                g.kind(),
                g.tier(),
                g.rarity() == null ? "" : g.rarity(),
                DrItem.num(st, DrTags.LEVEL, 0),
                DrItem.num(st, DrTags.MYTHIC, 0) > 0,
                DrItem.num(st, DrTags.ENCHANT_LEVEL, 0));
    }

    /**
     * The lines of the stack's {@code temp_modifiers} (an Alteration's and a Divinity's section) or {@code modifiers} (a Reforge's),
     * each roll with its value and lore range.
     */
    static List<OrbToolsHook.Entry> entries(ItemStack st, OrbType section) {
        List<OrbToolsHook.Entry> out = new ArrayList<>();
        for (OrbLine l : OrbItem.of(st, section).lines()) {
            for (int i = 0; i < l.rolls(); i++) {
                RangeSpread sp = l.spreads()[i];
                out.add(new OrbToolsHook.Entry(
                        l.key(),
                        l.values()[i],
                        sp == null ? Double.NaN : sp.lo(),
                        sp == null ? Double.NaN : sp.hi(),
                        l.rolls() == 1 ? -1 : i));
            }
        }
        return out;
    }

    /** The bonus lines after an Alteration: the rolled ones with their values, plus any type the item has without a readable roll. */
    public static List<OrbToolsHook.Entry> bonusEntries(ItemStack st, PlanItemReader.@Nullable Gear g) {
        List<OrbToolsHook.Entry> out = entries(st, OrbType.DIVINITY);
        if (g != null)
            for (String t : g.lines())
                if (out.stream().noneMatch(e -> e.type().equals(t)))
                    out.add(new OrbToolsHook.Entry(t, Double.NaN, Double.NaN, Double.NaN, -1));
        return out;
    }

    /** One orb's result, handed to the tools. {@code n} is the index in the run (from 1). */
    public static void record(
            String orbName, ItemStack st, int n, List<OrbToolsHook.Entry> before, List<OrbToolsHook.Entry> after) {
        OrbToolsHook.Item item = itemOf(st);
        if (item == null) item = new OrbToolsHook.Item("", 0, "", 0, false, 0);
        int min = orbName.equals(Orb.ALTERATION.name())
                ? 0
                : OrbSettings.minimumPct(orbOf(orbName).type());
        OrbToolsHook.record(
                new OrbToolsHook.Sample(System.currentTimeMillis(), orbName, item, min, session, n, before, after));
    }

    private static Orb orbOf(String name) {
        return Orb.valueOf(name);
    }
}
