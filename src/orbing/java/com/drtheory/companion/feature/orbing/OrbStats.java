package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.ui.RuleSetLines;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Numbers for the Orbing tab, from the logged runs (pure). Run statistics only (D6): no odds, distribution or logged-roll
 * pages, since every item kind, tier and rarity has its own spread.
 */
public final class OrbStats {

    /** Totals of one orb type. */
    public static final class Totals {
        public int runs, orbsUsed;
    }

    private final List<OrbLog.Run> runs;
    private final Map<OrbType, Totals> by = new EnumMap<>(OrbType.class);
    private int successes;

    public OrbStats(List<OrbLog.Run> runs) {
        this.runs = runs;
        for (OrbType t : OrbType.values()) by.put(t, new Totals());
        for (OrbLog.Run r : runs) {
            // A planner run is not a Reforge or Divinity run: it is left out of the per-orb totals.
            Totals t = r.planner ? null : by.get(r.orb);
            if (t != null) {
                t.runs++;
                t.orbsUsed += r.used;
            }
            if (r.success()) successes++;
        }
    }

    /** Share of runs that reached their targets, 0..1 (0 with no runs). */
    public double successRate() {
        return runs.isEmpty() ? 0 : successes / (double) runs.size();
    }

    public Totals totals(OrbType t) {
        return by.get(t);
    }

    /** The runs, newest first. */
    public List<OrbLog.Run> runsNewestFirst() {
        List<OrbLog.Run> out = new ArrayList<>(runs);
        Collections.reverse(out);
        return out;
    }

    /** Run list label: the custom name, else the item. */
    public static String runTitle(OrbLog.Run r) {
        return r.name != null && !r.name.isBlank() ? r.name : r.item;
    }

    public static String pct(double f) {
        if (f > 0 && f < 0.0001) return "<0.01%";
        return f > 0 && f < 0.001
                ? String.format(Locale.ROOT, "%.2f%%", f * 100)
                : String.format(Locale.ROOT, "%.1f%%", f * 100);
    }

    /** "odds 2.1% → expected 48 orbs, used 51" (expected "?" when the chance was 0). */
    public static String oddsVsActual(OrbLog.Run r) {
        String exp = r.expected < 0 || r.chance <= 0
                ? "?"
                : String.format(Locale.ROOT, "%,d", Math.max(1, Math.round(r.expected)));
        return pct(r.chance) + " → expected " + exp + ", used " + String.format(Locale.ROOT, "%,d", r.used);
    }

    /** The totals header: one text line with the runs, the success rate and the orbs per orb type. */
    public List<String> header() {
        List<String> out = new ArrayList<>();
        StringBuilder b = new StringBuilder("§7Runs §f" + runs.size() + " §8· §7success §f"
                + (runs.isEmpty() ? "-" : String.format(Locale.ROOT, "%.0f%%", successRate() * 100)));
        for (OrbType t : OrbType.values())
            b.append(" §8· §7")
                    .append(t.label)
                    .append(" orbs §f")
                    .append(String.format(Locale.ROOT, "%,d", by.get(t).orbsUsed));
        out.add(b.toString());
        return out;
    }

    /** The details of one run as {label, value} rows; value null = a heading or free text. */
    public List<String[]> runDetails(OrbLog.Run r) {
        List<String[]> out = new ArrayList<>();
        out.add(new String[] {(r.success() ? "§a✔ " : "§c✘ ") + runTitle(r), null});
        if (r.name != null && !r.name.isBlank()) out.add(new String[] {"§7Item", "§f" + r.item});
        out.add(new String[] {"§7Orb", "§f" + r.orbLabel() + " §8(min " + r.min + "%)"});
        out.add(new String[] {"§7Result", (r.success() ? "§a" : "§c") + r.result});
        out.add(new String[] {"§7Orbs used", "§f" + String.format(Locale.ROOT, "%,d", r.used)});
        out.add(new String[] {"§7Chance per orb at start", "§f" + pct(r.chance)});
        out.add(new String[] {
            "§7Expected orbs at start",
            "§f"
                    + (r.expected < 0 || r.chance <= 0
                            ? "?"
                            : String.format(Locale.ROOT, "%,d", Math.max(1, Math.round(r.expected))))
        });
        if (!r.sets.isEmpty()) {
            out.add(new String[] {"§lRULE SETS", null});
            for (String l : RuleSetLines.of(r.sets)) out.add(new String[] {l, null});
        }
        if (!r.rolls.isEmpty()) {
            out.add(new String[] {"§lROLLS  §r§8newest first", null});
            for (int i = r.rolls.size() - 1; i >= 0; i--) out.add(new String[] {r.rolls.get(i), null});
        }
        return out;
    }
}
