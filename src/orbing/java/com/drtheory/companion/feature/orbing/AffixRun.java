package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.config.ModInfo;
import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.core.domain.orbing.BonusRules;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.item.ItemRefusals;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

/**
 * The affix step of a Divinity run with "Use affixes" on (Minecraft glue; the decisions are
 * {@link DivinityAffixes#next}). Once Divinity met the lines it aims at, the module returns the orb stack and hands over
 * ({@link #queue}); the step then clicks the family affix of each converted line onto the marked item until the line is
 * the wanted type with its roll, reusing the module's click, wait and return machinery like {@link PlannerSession}. It
 * pauses ("armed") while the affix is not in the inventory and resumes by itself once it is.
 */
final class AffixRun {

    private static final Logger LOGGER = ModInfo.LOGGER;

    private static List<DivinityAffixes.Need> needs = List.of();
    private static int set, tier, uses;
    /** Handed over by the Divinity run: starts once the orb stack is back. */
    private static boolean pending;
    /** The step is running (the module's run loop is going). */
    private static boolean engaged;
    /** Paused for a missing affix. */
    private static boolean armed;

    private static String beforeQs = "", lastAffix;
    private static long clickAt, checkAt;
    private static int pickups;

    static boolean pending() {
        return pending;
    }

    static boolean engaged() {
        return engaged;
    }

    static boolean armed() {
        return armed;
    }

    /**
     * Hands over after Divinity met {@code metSet}: true when that set has lines an affix finishes that the item does not
     * meet yet (the caller stops the Divinity run and the step starts once the orbs are back).
     */
    static boolean queue(OrbRules rules, int metSet, ItemStack st, Map<String, Double> rolls) {
        List<DivinityAffixes.Need> n = DivinityAffixes.needs(rules, metSet, BonusRules.get());
        if (DivinityAffixes.firstOpen(n, rolls) == null) return false;
        needs = n;
        set = metSet;
        tier = DrItem.num(st, DrTags.TIER, 0);
        uses = 0;
        pending = true;
        engaged = false;
        armed = false;
        return true;
    }

    /** Forgets the step (unmark, another tab, the screen closed). */
    static void reset() {
        pending = false;
        engaged = false;
        armed = false;
        needs = List.of();
        lastAffix = null;
    }

    /** The cursor relative to the step's affixes. */
    static OrbRun.Cursor cursor(InventoryMenu m) {
        ItemStack c = m.getCarried();
        if (c.isEmpty()) return OrbRun.Cursor.EMPTY;
        return (engaged || armed || pending) && PlanItemReader.endAffixOf(c, tier) != null
                ? OrbRun.Cursor.ORB
                : OrbRun.Cursor.OTHER;
    }

    /** The orb stack is back: starts the step. */
    static void startPending(InventoryMenu m) {
        pending = false;
        pickups = 0;
        OrbingModule.logLine("§dAffixes: " + needs.size() + (needs.size() == 1 ? " line" : " lines"));
        OrbingModule.beginRun(0);
        engaged = true;
    }

    /** The Stop button or the end of the run: the step is over (a pause keeps it armed). */
    static void onStopped(String why) {
        engaged = false;
        lastAffix = null;
        LOGGER.info("[orbing] affix step over: {} ({} uses)", why, uses);
    }

    /** Stop while paused. */
    static void cancel() {
        armed = false;
        needs = List.of();
        OrbingModule.setStopReason("Stopped");
    }

    private static Map<String, Integer> held(InventoryMenu m) {
        Map<String, Integer> out = PlanItemReader.affixes(m, tier);
        String c = PlanItemReader.endAffixOf(m.getCarried(), tier);
        if (c != null) out.merge(c, m.getCarried().getCount(), Integer::sum);
        return out;
    }

    private static DivinityAffixes.Step step(InventoryMenu m, ItemStack st) {
        OrbItem it = OrbItem.of(st, OrbType.DIVINITY);
        Set<String> stats = new HashSet<>();
        for (OrbLine.Row r : it.rows()) stats.add(DivinityAffixes.stat(r.rowKey()));
        return DivinityAffixes.next(needs, it.rolls(), stats, held(m), uses, BonusRules.get());
    }

    /** Every client tick while paused with the screen open: resumes once the affix is there. */
    static void tickArmed(InventoryMenu m, long now) {
        if (now < checkAt) return;
        checkAt = now + 500;
        int slot = OrbingModule.findMarked(m);
        if (slot < 0) return;
        DivinityAffixes.Step s = step(m, m.getSlot(slot).getItem());
        if (s.kind() == DivinityAffixes.Kind.SHORT) {
            OrbingModule.setStopReason(s.text());
            return;
        }
        armed = false;
        OrbingModule.logLine("§aResuming");
        OrbingModule.beginRun(0);
        pickups = 0;
        engaged = true;
    }

    /** One step of the running affix step (the module calls it from its tick). */
    static void tick(Minecraft mc, InventoryMenu m, long now) {
        if (OrbingModule.returning()) return;
        int slot = OrbingModule.findMarked(m);
        if (OrbingModule.inFlight()) {
            OrbItem it = slot >= 0 ? OrbItem.of(m.getSlot(slot).getItem(), OrbType.DIVINITY) : null;
            boolean changed = it != null && !it.qs().toString().equals(beforeQs);
            boolean back = cursor(m) != OrbRun.Cursor.OTHER;
            // An affix always changes a line: an unchanged item means DR refused it, so it is never counted as used.
            if (changed && back) settle(it, now);
            else if (now - clickAt > 5000L) {
                OrbingModule.endFlight(now);
                OrbingModule.finishRun("No answer from DR (the affix may not apply)");
            }
            return;
        }
        if (now < OrbingModule.nextAt()) return;
        if (slot < 0) {
            OrbingModule.stopRun("Marked item is gone");
            return;
        }
        ItemStack st = m.getSlot(slot).getItem();
        if (ItemRefusals.refuses(st)) {
            OrbingModule.stopRun(ItemRefusals.reason());
            return;
        }
        DivinityAffixes.Step s = step(m, st);
        switch (s.kind()) {
            case DONE -> {
                armed = false;
                OrbingModule.finishRun("§aTargets reached (Set " + (set + 1) + ", " + uses + " affixes)");
            }
            case STUCK -> OrbingModule.stopRun(s.text());
            case SHORT -> {
                armed = true;
                OrbingModule.logLine("§e" + s.text());
                LOGGER.info("[orbing] affix step paused: {}", s.text());
                OrbingModule.finishRun(s.text());
            }
            case APPLY -> apply(mc, m, slot, s.need().affix(), now, OrbItem.of(st, OrbType.DIVINITY));
        }
    }

    private static void settle(OrbItem after, long now) {
        uses++;
        String stop = OrbingModule.endFlight(now);
        OrbingModule.logLine("§d" + DivinityAffixes.label(lastAffix) + " §7#" + uses + " " + rollLine(after));
        LOGGER.info("[orbing] affix {} #{}: {}", lastAffix, uses, rollLine(after));
        lastAffix = null;
        if (stop != null) OrbingModule.finishRun(stop);
    }

    private static String rollLine(OrbItem it) {
        StringBuilder b = new StringBuilder();
        for (DivinityAffixes.Need n : needs)
            for (OrbLine.Row r : it.rows())
                if (n.covers(DivinityAffixes.stat(r.rowKey()), BonusRules.get()))
                    b.append(b.length() > 0 ? ", " : "")
                            .append(r.label())
                            .append(' ')
                            .append(OrbRun.pct1(r.now()));
        return b.toString();
    }

    private static void apply(Minecraft mc, InventoryMenu m, int slot, String affix, long now, OrbItem before) {
        ItemStack c = m.getCarried();
        String onCursor = PlanItemReader.endAffixOf(c, tier);
        if (!c.isEmpty() && onCursor == null) {
            OrbingModule.stopRun("The cursor holds something else");
            return;
        }
        if (!c.isEmpty() && !affix.equals(onCursor)) {
            OrbingModule.beginReturn(); // another affix is on the cursor: it goes back first
            return;
        }
        if (c.isEmpty()) {
            int from = PlanItemReader.affixSlot(m, affix, tier);
            if (from < 0 || ++pickups > 2) {
                OrbingModule.stopRun(
                        from < 0 ? "No " + DivinityAffixes.label(affix) + " left" : "Could not pick the affix up");
                return;
            }
            if (!OrbingModule.clickSlot(mc, m, from, "divinity-affix-pickup")) {
                OrbingModule.stopRun("Unsafe click blocked");
                return;
            }
            OrbingModule.setOrigin(from);
            OrbingModule.delay(now + 150);
            return;
        }
        pickups = 0;
        beforeQs = before.qs().toString();
        lastAffix = affix;
        if (!OrbingModule.clickSlot(mc, m, slot, "divinity-" + affix)) {
            OrbingModule.stopRun("Unsafe click blocked");
            return;
        }
        OrbingModule.flight();
        clickAt = now;
    }

    private AffixRun() {}
}
