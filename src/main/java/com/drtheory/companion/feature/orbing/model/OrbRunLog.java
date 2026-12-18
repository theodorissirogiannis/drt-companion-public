package com.drtheory.companion.feature.orbing.model;

import com.drtheory.companion.feature.orbing.OrbItem;
import com.drtheory.companion.feature.orbing.OrbLine;
import com.drtheory.companion.feature.orbing.OrbLog;
import com.drtheory.companion.feature.orbing.OrbOdds;
import com.drtheory.companion.feature.orbing.OrbRules;
import com.drtheory.companion.feature.orbing.OrbRun;
import com.drtheory.companion.feature.orbing.OrbType;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** What the Orbing run writes down (pure): the panel's log line per orb and the history record of a run. */
public final class OrbRunLog {

    private static final Pattern TRAILING_SEPARATOR = Pattern.compile("§8, $");

    /** The run's start, kept for the history record written when it stops. */
    public record Snapshot(String sets, int min, double chance, String item, OrbType type) {}

    private OrbRunLog() {}

    /** The log line of roll {@code rollNo}: each targeted row with its value, a tick when it meets its target. */
    public static String rollLine(int rollNo, List<OrbLine.Row> rows, Map<String, Integer> targets) {
        StringBuilder b = new StringBuilder("§8#" + rollNo + " ");
        boolean any = false;
        for (OrbLine.Row r : rows) {
            Integer t = targets.get(r.rowKey());
            if (t == null) continue;
            boolean hit = OrbRules.meets(r.now(), t);
            b.append(hit ? "§a" : "§7")
                    .append(r.label())
                    .append(' ')
                    .append(OrbRun.pct1(r.now()))
                    .append(hit ? " ✔" : "")
                    .append("§8, ");
            any = true;
        }
        if (!any) b.append("§7rolled");
        return TRAILING_SEPARATOR.matcher(b.toString()).replaceAll("");
    }

    /** The snapshot of a run starting on {@code it} with {@code rules}. */
    public static Snapshot snapshot(
            OrbItem it, OrbRules rules, OrbType type, int minPct, double min, OrbOddsRows odds, String itemName) {
        Map<String, String> labels = new LinkedHashMap<>();
        for (OrbLine.Row r : it.rows()) labels.put(r.rowKey(), r.label());
        List<Map<String, Double>> sets = rules.fractionSets();
        List<Set<String>> must = rules.effectiveMust();
        return new Snapshot(
                OrbLog.describeSets(sets, must, labels),
                minPct,
                odds.chanceFor(min, sets, must, it.spreads()).met(),
                itemName,
                type);
    }

    /** The history record of a run that used {@code used} orbs and stopped for {@code why}; null when it used none. */
    public static OrbLog.Run record(Snapshot s, int used, int lastMet, String why) {
        if (used <= 0 || s == null || s.type() == null) return null;
        OrbLog.Run r = new OrbLog.Run();
        r.item = s.item();
        r.orb = s.type();
        r.sets = s.sets();
        r.used = used;
        r.min = s.min();
        r.chance = s.chance();
        r.expected = s.chance() > 0 ? OrbOdds.mean(s.chance()) : -1;
        r.result = why;
        r.metSet = lastMet >= 0 ? lastMet + 1 : 0;
        return r;
    }
}
