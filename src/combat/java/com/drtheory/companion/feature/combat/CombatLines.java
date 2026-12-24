package com.drtheory.companion.feature.combat;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.core.combat.CombatTracker;
import com.drtheory.companion.core.combat.HealSources;
import com.drtheory.companion.core.combat.Proc;
import com.drtheory.companion.core.combat.Tally;
import com.drtheory.companion.ui.CoreTokens;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Beta lines under the DPS meter, from the meter's current fight: what the six effects changed per second, potion healing, the
 * crit hit against the plain hit, the procs, the opponents of PvP fights, or the hint that no notice or sound came. Pure.
 */
public final class CombatLines {

    /** One line: the label on the left, the value on the right. */
    public record Row(String left, String right, int colour) {}

    public static final String HINT = "Turn on combat messages in /toggles";
    static final ColourToken GOOD = CoreTokens.COMBAT_GOOD,
            BAD = CoreTokens.COMBAT_BAD,
            NEUTRAL = CoreTokens.NEUTRAL_GREY,
            MUTED = CombatTokens.MUTED;

    private CombatLines() {}

    /** The rows for a fight; none when there is nothing to say. */
    public static List<Row> rows(Tally t, List<CombatTracker.PvpLine> pvp) {
        List<Row> out = new ArrayList<>();
        double secs = t.seconds();
        Map<String, Double> est = t.estimates();
        add(out, "Scorch", est.get("scorch") / secs, "+%s/s", GOOD.argb());
        add(out, "Strength", est.get("strength") / secs, "+%s/s", GOOD.argb());
        add(out, "Shock", est.get("shock") / secs, "+%s/s", GOOD.argb());
        add(out, "Void", est.get("void") / secs, "+%s/s", GOOD.argb());
        add(out, "Purify (lost)", est.get("purify") / secs, "-%s/s", BAD.argb());
        add(out, "Resistance (saved)", est.get("resistance") / secs, "-%s/s", GOOD.argb());
        add(out, "Chill (lost, about)", est.get("chill") / secs, "-%s/s", BAD.argb());
        add(out, "Poison (lost, about)", est.get("poison") / secs, "-%s/s", BAD.argb());
        double combat = t.combatSeconds();
        for (String kind : Tally.KINDS) {
            Tally.Side s = t.kinds.get(kind);
            if (s != null && s.hits > 0)
                out.add(new Row(
                        kindName(kind),
                        DpsMeter.fmt(s.total / combat) + "/s · med " + DpsMeter.fmt(s.median()),
                        NEUTRAL.argb()));
        }
        for (String src : HealSources.ALL) {
            long[] h = t.heals.get(src);
            if (h != null && h[0] > 0)
                out.add(new Row(HealSources.label(src), "+" + DpsMeter.fmt(h[0]) + " HP (" + h[1] + ")", GOOD.argb()));
        }
        if (t.dealt.crits > 0 && t.dealt.plainHits > 0)
            out.add(new Row(
                    "Crit hit / plain",
                    DpsMeter.fmt(t.dealt.critAvg()) + " / " + DpsMeter.fmt(t.dealt.plainAvg()),
                    NEUTRAL.argb()));
        procRow(out, "Procs", t, p -> p.mine());
        procRow(out, "On you", t, p -> p.theirs());
        procRow(out, "Defence", t, p -> p.name().startsWith("MY_") || p.name().startsWith("OPP_"));
        if (t.procs.isEmpty() && t.dealt.hits + t.taken.hits >= 3) out.add(new Row(HINT, "", MUTED.argb()));
        for (CombatTracker.PvpLine l : pvp)
            out.add(new Row(l.name(), DpsMeter.fmt(l.dealt()) + " / " + DpsMeter.fmt(l.taken()), NEUTRAL.argb()));
        return out;
    }

    /** The menu and HUD name of a weapon kind. */
    public static String kindName(String kind) {
        return switch (kind) {
            case Tally.MAIN -> "Main weapon";
            case Tally.CROSSBOW -> "Crossbow";
            default -> "Ability";
        };
    }

    private static void add(List<Row> out, String label, double perSecond, String fmt, int colour) {
        if (perSecond >= 0.5) out.add(new Row(label, String.format(fmt, DpsMeter.fmt(perSecond)), colour));
    }

    private static void procRow(List<Row> out, String label, Tally t, java.util.function.Predicate<Proc> which) {
        StringBuilder b = new StringBuilder();
        for (Proc p : Proc.values()) {
            long n = t.count(p);
            if (n > 0 && which.test(p))
                b.append(b.length() == 0 ? "" : " ")
                        .append(shortName(p))
                        .append(' ')
                        .append(n);
        }
        if (b.length() > 0) out.add(new Row(label, b.toString(), NEUTRAL.argb()));
    }

    /** A proc's name in a line: "Opp dodge" for the opponent's defence, else its label. */
    public static String shortName(Proc p) {
        String l = p.shortLabel();
        return p.name().startsWith("OPP_") ? "Opp " + l.toLowerCase(java.util.Locale.ROOT) : l;
    }

    /** Rows for the Move HUD preview. */
    public static List<Row> sample() {
        return List.of(
                new Row("Scorch", "+150/s", GOOD.argb()),
                new Row("Strength", "+120/s", GOOD.argb()),
                new Row("Purify (lost)", "-80/s", BAD.argb()),
                new Row("Main weapon", "310/s · med 95", NEUTRAL.argb()),
                new Row("Crossbow", "140/s · med 60", NEUTRAL.argb()),
                new Row("Procs", "Crit 12 Execute 3 Accuracy 2", NEUTRAL.argb()),
                new Row("Defence", "Opp dodged 4 Opp blocked 2", NEUTRAL.argb()));
    }
}
