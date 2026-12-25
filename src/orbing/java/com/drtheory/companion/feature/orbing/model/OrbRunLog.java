package com.drtheory.companion.feature.orbing.model;

import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.feature.orbing.OrbItem;
import com.drtheory.companion.feature.orbing.OrbLine;
import com.drtheory.companion.feature.orbing.OrbLog;
import com.drtheory.companion.feature.orbing.OrbOdds;
import com.drtheory.companion.feature.orbing.OrbRules;
import com.drtheory.companion.feature.orbing.OrbRun;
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

    /** Every roll row (average rows included) as "LABEL value (roll%)", for the game log. */
    public static String valuesLine(List<OrbLine.Row> rows) {
        StringBuilder b = new StringBuilder();
        for (OrbLine.Row r : rows) {
            if (b.length() > 0) b.append(", ");
            b.append(r.label()).append(' ');
            if (!Double.isNaN(r.value())) b.append(r.spread().format(r.value())).append(' ');
            b.append('(').append(OrbRun.pct1(r.now())).append(')');
        }
        return b.toString();
    }

    /** The snapshot of a run starting on {@code it} with {@code rules}. */
    public static Snapshot snapshot(
            OrbItem it, OrbRules rules, OrbType type, int minPct, double min, OrbOddsRows odds, String itemName) {
        return snapshot(it, rules, type, minPct, min, odds, itemName, OrbRules.NONE);
    }

    /** As {@link #snapshot(OrbItem, OrbRules, OrbType, int, double, OrbOddsRows, String)} over the rows {@code skip} does not accept. */
    public static Snapshot snapshot(
            OrbItem it,
            OrbRules rules,
            OrbType type,
            int minPct,
            double min,
            OrbOddsRows odds,
            String itemName,
            java.util.function.Predicate<String> skip) {
        Map<String, String> labels = new LinkedHashMap<>();
        for (OrbLine.Row r : it.rows()) labels.put(r.rowKey(), r.label());
        List<Map<String, Double>> sets = rules.fractionSets(skip);
        List<Set<String>> must = rules.effectiveMust(skip);
        double chance = odds.chanceFor(min, sets, must, it.spreads()).met();
        for (int i = 0; i < OrbRules.SETS; i++)
            if (rules.hasTargets(i) && sets.get(i).isEmpty()) chance = 1;
        return new Snapshot(
                OrbLog.describeSets(rules.fractionSets(), rules.effectiveMust(), labels),
                minPct,
                chance,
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
