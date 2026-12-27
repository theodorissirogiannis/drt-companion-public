package com.drtheory.companion.feature.combat;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.core.combat.CombatTracker;
import com.drtheory.companion.core.combat.HealSources;
import com.drtheory.companion.core.combat.HitSample;
import com.drtheory.companion.core.combat.Proc;
import com.drtheory.companion.core.combat.Tally;
import com.drtheory.companion.ui.CoreTokens;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The estimate lines under the DPS meter, from the meter's current fight: what the effects and procs changed per second, the weapon lines
 * (main weapon and crossbow on two lines or one, abilities, Thorns and Reflect, each with its own switch), healing, the average crit and plain hit, the procs, the opponents of PvP fights, or
 * the hint that no notice or sound came. The meter's settings switch the proc and defence lines, and each proc, on and off.
 */
public final class CombatLines {

    /** One line: the label on the left, the value on the right. */
    public record Row(String left, String right, int colour) {}

    public static final String HINT = "Turn on combat messages in /toggles";
    /** Losses are red; gains (extra damage, damage prevented, healing) and measurements are plain. */
    static final ColourToken BAD = CoreTokens.COMBAT_BAD, NEUTRAL = CoreTokens.NEUTRAL_GREY, MUTED = CombatTokens.MUTED;

    private CombatLines() {}

    /** The rows for a fight; none when there is nothing to say. */
    public static List<Row> rows(Tally t, List<CombatTracker.PvpLine> pvp) {
        List<Row> out = new ArrayList<>();
        double secs = t.combatSeconds(); // the same divisor as the weapon lines
        Map<String, Double> est = t.estimates();
        est(out, est, "scorch", "Scorch", secs, "+%s/s", NEUTRAL);
        est(out, est, "strength", "Strength", secs, "+%s/s", NEUTRAL);
        est(out, est, "combo", "Combo Strike (about)", secs, "+%s/s", NEUTRAL);
        est(out, est, "shock", "Shock", secs, "+%s/s", NEUTRAL);
        est(out, est, "void", "Void", secs, "+%s/s", NEUTRAL);
        est(out, est, "purify", "Purify (lost)", secs, "-%s/s", BAD);
        est(out, est, "resistance", "Resistance (saved)", secs, "-%s/s", NEUTRAL);
        est(out, est, "chill", "Chill on you (lost, about)", secs, "-%s/s", BAD);
        est(out, est, "poison", "Poison on you (lost, about)", secs, "-%s/s", BAD);
        est(out, est, "chillOpp", "Chill on them (prevented, about)", secs, "-%s/s", NEUTRAL);
        est(out, est, "purifyOpp", "Purify on them (prevented)", secs, "-%s/s", NEUTRAL);
        est(out, est, "poisonOpp", "Poison on them (blocked, about)", secs, "+%s/s", NEUTRAL);
        est(out, est, "crit", "Crit", secs, "+%s/s", NEUTRAL);
        est(out, est, "execute", "Execute", secs, "+%s/s", NEUTRAL);
        est(out, est, "shatter", "Shatter", secs, "+%s/s", NEUTRAL);
        est(out, est, "cleave", "Cleave", secs, "+%s/s", NEUTRAL);
        est(out, est, "crush", "Crush", secs, "+%s/s", NEUTRAL);
        boolean joined = "joined".equals(CombatSettings.METER_WEAPONS.get())
                && CombatSettings.kindShown(Tally.MAIN)
                && CombatSettings.kindShown(Tally.CROSSBOW);
        Tally.Side main = t.kinds.get(Tally.MAIN), bow = t.kinds.get(Tally.CROSSBOW);
        if (joined && main != null && bow != null && main.hits > 0 && bow.hits > 0) {
            long[] both = java.util.stream.LongStream.concat(
                            java.util.Arrays.stream(main.sample()), java.util.Arrays.stream(bow.sample()))
                    .toArray();
            out.add(side("Weapons", main.total + bow.total, HitSample.median(both), secs));
        } else joined = false;
        for (String kind : java.util.stream.Stream.concat(Tally.KINDS.stream(), Tally.SOURCES.stream())
                .toList()) {
            if (!CombatSettings.kindShown(kind)) continue;
            if (joined && (kind.equals(Tally.MAIN) || kind.equals(Tally.CROSSBOW))) continue;
            Tally.Side s = t.kinds.get(kind);
            if (s != null && s.hits > 0) out.add(side(kindName(kind), s.total, s.median(), secs));
        }
        for (String src : HealSources.ALL) {
            long[] h = t.heals.get(src);
            if (h != null && h[0] > 0)
                out.add(new Row(
                        HealSources.label(src), "+" + DpsMeter.fmt(h[0]) + " HP (" + h[1] + ")", NEUTRAL.argb()));
        }
        shakeRow(out, t);
        ritesRow(out, t);
        holyRow(out, t);
        Tally.Side crit = t.phits.get("out.crit"), plain = t.phits.get("out.plain");
        if (crit != null && crit.hits > 0 && CombatSettings.shown(Proc.OUT_CRIT)) out.add(avg("Critical hit", crit));
        if (plain != null && plain.hits > 0) out.add(avg("Normal hit", plain));
        procRow(out, "Procs", t, p -> p.mine());
        procRow(out, "On you", t, p -> p.theirs());
        procRow(out, "Your defence", t, p -> p.name().startsWith("MY_"));
        procRow(out, "Their defence", t, p -> p.name().startsWith("OPP_"));
        if (t.procs.isEmpty() && t.dealt.hits + t.taken.hits >= 3) out.add(new Row(HINT, "", MUTED.argb()));
        for (CombatTracker.PvpLine l : pvp) {
            out.add(new Row(l.name(), DpsMeter.fmt(l.dealt()) + " / " + DpsMeter.fmt(l.taken()), NEUTRAL.argb()));
            if (CombatSettings.METER_PLAYER_DEFENCE.get()) playerDefence(out, t.opps.get(l.name()));
        }
        return out;
    }

    /** "Shake It Off": "cleared N · -Ns", only when the node cleared an ailment in this fight. */
    private static void shakeRow(List<Row> out, Tally t) {
        if (!CombatSettings.METER_SHAKE_IT_OFF.get()) return;
        long count = 0, ms = 0;
        for (long[] s : t.shake.values()) {
            ms += s[0];
            count += s[1];
        }
        if (count > 0) out.add(new Row("Shake It Off", "cleared " + count + " · -" + seconds(ms), NEUTRAL.argb()));
    }

    /** "Death Rites": "N · -Ns", only when it took time off Death's Grasp in this fight. */
    private static void ritesRow(List<Row> out, Tally t) {
        if (!CombatSettings.METER_DEATH_RITES.get()) return;
        long[] s = t.rites.get(Tally.RITES);
        if (s != null && s[1] > 0) out.add(new Row("Death Rites", s[1] + " · -" + seconds(s[0]), NEUTRAL.argb()));
    }

    /** "Holy Blessing": "N · +X HP", only when a heal in this fight looked doubled. */
    private static void holyRow(List<Row> out, Tally t) {
        if (!CombatSettings.METER_HOLY_BLESSING.get()) return;
        long count = 0, hp = 0;
        for (long[] s : t.holy.values()) {
            hp += s[0];
            count += s[1];
        }
        if (count > 0) out.add(new Row("Holy Blessing", count + " · +" + DpsMeter.fmt(hp) + " HP", NEUTRAL.argb()));
    }

    /** Milliseconds as whole or tenth seconds: 4200 as "4.2s", 3000 as "3s". */
    static String seconds(long ms) {
        double s = Math.round(ms / 100.0) / 10.0;
        return (s == Math.rint(s) ? String.valueOf((long) s) : String.valueOf(s)) + "s";
    }

    /** The menu and HUD name of a weapon kind. */
    public static String kindName(String kind) {
        return switch (kind) {
            case Tally.MAIN -> "Main weapon";
            case Tally.CROSSBOW -> "Crossbow";
            case Tally.THORNS -> "Thorns";
            case Tally.REFLECT -> "Reflect";
            default -> "Ability";
        };
    }

    /** An estimate's line, when it changed at least half a point per second and its proc is switched on. */
    private static void est(
            List<Row> out,
            Map<String, Double> est,
            String key,
            String label,
            double secs,
            String fmt,
            ColourToken colour) {
        double perSecond = est.getOrDefault(key, 0.0) / secs;
        if (perSecond >= 0.5 && CombatSettings.estimateShown(key))
            out.add(new Row(label, String.format(fmt, DpsMeter.fmt(perSecond)), colour.argb()));
    }

    /** A damage line: per second in combat and the median hit. */
    private static Row side(String label, long total, double median, double secs) {
        return new Row(label, DpsMeter.fmt(total / secs) + "/s · med " + DpsMeter.fmt(median), NEUTRAL.argb());
    }

    /** The average and median of the hits on a proc line. */
    private static Row avg(String label, Tally.Side s) {
        return new Row(
                label,
                "avg " + DpsMeter.fmt(s.total / (double) s.hits) + " · med " + DpsMeter.fmt(s.median()),
                NEUTRAL.argb());
    }

    /** Under a player's damage line: their dodges, blocks, reflects and guards against you, as counted for that player. */
    private static void playerDefence(List<Row> out, Tally.@Nullable Opp o) {
        if (o == null) return;
        String line = defenceText(o.procs);
        if (!line.isEmpty()) out.add(new Row("  Defence", line, NEUTRAL.argb()));
    }

    /** "Dodged 4 Blocked 2" from one opponent's proc counts: their defences against you, each with its switch on. */
    static String defenceText(Map<String, Long> procs) {
        StringBuilder b = new StringBuilder();
        for (Proc p : Proc.values()) {
            if (!p.name().startsWith("OPP_") || !CombatSettings.shown(p)) continue;
            long n = procs.getOrDefault(p.key(), 0L);
            if (n > 0)
                b.append(b.length() == 0 ? "" : " ")
                        .append(p.shortLabel())
                        .append(' ')
                        .append(n);
        }
        return b.toString();
    }

    private static void procRow(List<Row> out, String label, Tally t, java.util.function.Predicate<Proc> which) {
        StringBuilder b = new StringBuilder();
        for (Proc p : Proc.values()) {
            long n = t.count(p);
            if (n > 0 && which.test(p) && CombatSettings.shown(p))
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
                new Row("Scorch", "+150/s", NEUTRAL.argb()),
                new Row("Strength", "+120/s", NEUTRAL.argb()),
                new Row("Purify (lost)", "-80/s", BAD.argb()),
                new Row("Main weapon", "310/s · med 95", NEUTRAL.argb()),
                new Row("Crossbow", "140/s · med 60", NEUTRAL.argb()),
                new Row("Critical hit", "avg 210 · med 205", NEUTRAL.argb()),
                new Row("Normal hit", "avg 98 · med 95", NEUTRAL.argb()),
                new Row("Procs", "Crit 12 Execute 3 Shatter 2", NEUTRAL.argb()),
                new Row("Defence", "Opp dodged 4 Opp blocked 2", NEUTRAL.argb()));
    }
}
