package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.ItemTypes;
import com.drtheory.companion.core.domain.StatNames;
import com.drtheory.companion.core.domain.item.RangeSpread;
import com.drtheory.companion.core.domain.orbing.BonusRules;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The Divinity tab's "Use affixes" (pure, no Minecraft types). A roll row whose stat belongs to an exclusive family
 * (element, vs., defence, find) is not a Divinity target: the run finishes it with the family's affix ({@link
 * PlanDecision#familyAffix}), which turns the family line into a random other type of its family. The attribute lines
 * (STR, DEX, INT, VIT) are affix rows too: the class affix (Warrior, Rogue, Reaver, Paladin) turns one other attribute
 * line, picked at random, into the class attribute with a fresh roll. Attributes stack, so an attribute target is met by
 * the best attribute lines of its type: with several targets on one type, the best target needs the best line, the next
 * target the next best line, and so on. A class affix can convert a line that already met its target; the run then goes
 * back to the first open need.
 */
public final class DivinityAffixes {

    /** The most affixes one run applies before it stops (a safety net: an affix that does not reroll the roll could never finish). */
    public static final int MAX_USES = 200;

    /** The "family" of the attribute needs (an attribute is not an exclusive family, the class affix moves it). */
    public static final String ATTRIBUTE = "attribute";

    /**
     * One line an affix finishes: the target row ({@code rowKey}), its family ({@link #ATTRIBUTE} for an attribute) and
     * affix, the target percent and, for an attribute, the {@code rank} of its target among the targets of the same
     * attribute (0 = the highest target, which needs the best line).
     */
    public record Need(String rowKey, String family, String affix, int pct, int rank) {
        /** The stat key of the row (the type the line must be). */
        public String stat() {
            return DivinityAffixes.stat(rowKey);
        }

        /** Whether this is an attribute need (the class affix finishes it). */
        public boolean attribute() {
            return ATTRIBUTE.equals(family);
        }

        /** Whether a line of stat {@code s} belongs to this need (the same family, or the same attribute). */
        public boolean covers(String s, BonusRules br) {
            return attribute() ? stat().equals(s) : family.equals(br.family(s));
        }
    }

    /** The expected affix uses to finish {@code n} on a line with {@code spread} at minimum {@code min}; infinite when it never can. */
    public static double uses(Need n, RangeSpread spread, double min, BonusRules br) {
        return n.attribute()
                ? expectedClassUses(spread, n.pct() / 100.0, min)
                : expectedUses(br.members(n.family()).size(), spread, n.pct() / 100.0, min);
    }

    /** The name of an affix ({@code dr:affix_type}). */
    public static String label(String affix) {
        return ItemTypes.affixName(affix);
    }

    /** The stat key of a row key ({@code "vs_monsters#0"} gives {@code "vs_monsters"}). */
    public static String stat(String rowKey) {
        int i = rowKey.indexOf('#');
        return i < 0 ? rowKey : rowKey.substring(0, i);
    }

    /** The rows an affix converts: those of a family stat and the attributes. */
    public static Predicate<String> skip(BonusRules rules) {
        return rowKey -> rules.affixFamily(stat(rowKey)) != null || rules.attribute(stat(rowKey));
    }

    /** What the odds, the stop check and the run skip: the affix rows with the toggle on, nothing otherwise. */
    public static Predicate<String> skipFor(boolean on) {
        return on ? skip(BonusRules.get()) : OrbRules.NONE;
    }

    /**
     * The lines an affix finishes in {@code set}: one per family (the item has one line per family, so a second target in
     * a family could never be met together with the first; the first one wins) and one per attribute target row.
     */
    public static List<Need> needs(OrbRules rules, int set, BonusRules br) {
        List<Need> out = new ArrayList<>();
        Set<String> families = new HashSet<>();
        Map<String, Integer> targets = rules.skippedTargets(set, skip(br));
        for (Map.Entry<String, Integer> e : targets.entrySet()) {
            String s = stat(e.getKey());
            String fam = br.affixFamily(s);
            if (fam != null) {
                if (families.add(fam)) out.add(new Need(e.getKey(), fam, ItemTypes.familyAffix(fam), e.getValue(), 0));
            } else if (br.attribute(s)) {
                int rank = 0;
                for (Map.Entry<String, Integer> o : targets.entrySet()) {
                    if (o == e || !stat(o.getKey()).equals(s)) continue;
                    if (o.getValue() > e.getValue()
                            || (o.getValue().equals(e.getValue()) && o.getKey().compareTo(e.getKey()) < 0)) rank++;
                }
                out.add(new Need(e.getKey(), ATTRIBUTE, ItemTypes.classAffix(s), e.getValue(), rank));
            }
        }
        return out;
    }

    /**
     * Whether the need is met by the rolls (rowKey to roll fraction). A family need: the wanted type is on the item with a
     * roll at the target. An attribute need: the line of its {@code rank} in the descending rolls of that attribute is at
     * the target (one line only counts for one target).
     */
    public static boolean satisfied(Need n, Map<String, Double> rolls) {
        if (!n.attribute()) {
            Double q = rolls.get(n.rowKey());
            return q != null && OrbRules.meets(q, n.pct());
        }
        List<Double> best = new ArrayList<>();
        for (Map.Entry<String, Double> e : rolls.entrySet())
            if (stat(e.getKey()).equals(n.stat())) best.add(e.getValue());
        best.sort(Comparator.reverseOrder());
        return n.rank() < best.size() && OrbRules.meets(best.get(n.rank()), n.pct());
    }

    /** The first need the rolls do not meet yet, or null. */
    public static Need firstOpen(List<Need> needs, Map<String, Double> rolls) {
        for (Need n : needs) if (!satisfied(n, rolls)) return n;
        return null;
    }

    /**
     * Whether the item has a line the need's affix can convert: one of the family, or for an attribute another attribute
     * than the wanted one.
     */
    public static boolean hasFamilyLine(Need n, Set<String> stats, BonusRules br) {
        for (String s : stats) {
            if (n.attribute()
                    ? br.attribute(s) && !s.equals(n.stat())
                    : n.family().equals(br.family(s))) return true;
        }
        return false;
    }

    /** What the affix step does next. */
    public enum Kind {
        /** Every converted line is the wanted type with its roll. */
        DONE,
        /** Apply {@code need}'s affix. */
        APPLY,
        /** The affix is not in the inventory: wait for it. */
        SHORT,
        /** The item has no line of the family to convert, or the use cap is reached. */
        STUCK
    }

    /** The next action of the affix step; {@code need} is null for DONE and STUCK on the cap. */
    public record Step(Kind kind, Need need, String text) {}

    /**
     * The step after Divinity met a set: the first line the rolls do not meet yet gets its family affix. {@code stats} are
     * the stat keys of the item's lines, {@code held} the affixes of the item's tier by {@code dr:affix_type} (the cursor
     * included), {@code uses} the affixes this run applied.
     */
    public static Step next(
            List<Need> needs,
            Map<String, Double> rolls,
            Set<String> stats,
            Map<String, Integer> held,
            int uses,
            BonusRules br) {
        Need n = firstOpen(needs, rolls);
        if (n == null) return new Step(Kind.DONE, null, "Affix lines done");
        if (uses >= MAX_USES) return new Step(Kind.STUCK, null, "Affix limit reached (" + MAX_USES + ")");
        String want = StatNames.label("dr:" + n.stat());
        if (!hasFamilyLine(n, stats, br))
            return new Step(
                    Kind.STUCK,
                    n,
                    n.attribute()
                            ? "No other attribute line to turn into " + want
                            : "No " + n.family() + " line to convert into " + want);
        String name = label(n.affix());
        if (held.getOrDefault(n.affix(), 0) <= 0) return new Step(Kind.SHORT, n, "Short on " + name);
        return new Step(Kind.APPLY, n, "Next: " + name + " for " + want);
    }

    /**
     * The expected affix uses for a line that is not yet the wanted type: {@code (members - a) / a} with
     * {@code a = atLeast(spread, t, min)}. The affix always moves the line to another member of the family, so a use that
     * lands on the wanted type with a roll under {@code t} is converted away again by the next use; the long-run share of
     * uses ending on the wanted type with a good roll is {@code a / (members - 1)} per use, and the expected uses from a
     * wrong type are {@code (members - a) / a}. Infinity when it cannot be met.
     */
    public static double expectedUses(int members, RangeSpread spread, double t, double min) {
        if (members < 2) return Double.POSITIVE_INFINITY;
        double a = OrbOdds.atLeast(spread, t, min);
        return a <= 0 ? Double.POSITIVE_INFINITY : (members - a) / a;
    }

    /**
     * The chance that one class affix use leaves a line of the wanted attribute with a roll at {@code t} (0..1): the
     * converted line gets a fresh roll within {@code spread} (the Enchanter minimum {@code min} applies).
     */
    public static double perClassUse(RangeSpread spread, double t, double min) {
        return OrbOdds.atLeast(spread, t, min);
    }

    /** The expected class affix uses for one attribute row, {@code 1 / perClassUse}; infinity when it cannot be met. */
    public static double expectedClassUses(RangeSpread spread, double t, double min) {
        double p = perClassUse(spread, t, min);
        return p <= 0 ? Double.POSITIVE_INFINITY : 1 / p;
    }

    private DivinityAffixes() {}
}
