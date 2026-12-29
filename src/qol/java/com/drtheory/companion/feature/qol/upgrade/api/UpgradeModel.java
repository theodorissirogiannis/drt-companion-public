package com.drtheory.companion.feature.qol.upgrade.api;

import com.drtheory.companion.core.chat.HoverRules;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.upgrade.EnchantRules;
import com.drtheory.companion.core.domain.world.MythicGrade;
import com.drtheory.companion.core.domain.world.WikiLevels;
import com.drtheory.companion.core.domain.world.WikiRanges;
import com.drtheory.companion.core.text.Nameplate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The numbers of the upgrade preview: what a gear tooltip would say one level higher, or at a higher enchant. Pure text in,
 * text edits out (no Minecraft classes), so the numbers are unit-tested.
 *
 * <p>DR's base stat lines read "HP: +4811 (4640-4913)" or "DMG: +538 - 561 (515-538, 538-561)": the roll(s), then one
 * bracket per roll. Only DMG, HP and ENERGY REGEN change; ARMOR and the attributes keep their numbers.
 *
 * <ul>
 *   <li><b>Enchant</b>: the brackets and rolls of the three stats rise by 5 % of their +0 value for each enchant level
 *       (measured on recorded items: chainmail boots HP 257-278 at +0, 270-292 at +1, 296-320 at +3), so the value at
 *       +e+k is the value at +e times (1 + 0.05 (e + k)) / (1 + 0.05 e).
 *   <li><b>Level</b>: the bracket of the next level comes from {@link WikiLevels} (the item's own tier: a level never
 *       crosses into the next tier, so the last level of a tier has no level preview) raised by the item's enchant; the roll keeps its relative place in the bracket. Without wiki data for the item's
 *       kind, tier and rarity the 1 %-of-the-tier's-median-per-level rule is used and the header gets a "~".
 * </ul>
 */
public final class UpgradeModel {

    /** The last level of the game. */
    public static final int MAX_LEVEL = 105;

    /** The last level an Orb of Wisdom reaches: levels 101-105 only drop. */
    public static final int MAX_WISDOM_LEVEL = 100;

    /** The share of a stat's +0 value that each enchant level adds. */
    static final double ENCHANT_STEP = 0.05;

    public record Gear(String kind, int level, String rarity, int enchant, boolean chaosed) {
        public Gear(String kind, int level, String rarity, int enchant) {
            this(kind, level, rarity, enchant, false);
        }
    }

    /** A replacement of {@code [start, end)} of a line by {@code text}; start = end inserts. */
    public record Edit(int start, int end, String text) {}

    /**
     * The preview: {@code header} over the tooltip, {@code edits} one list per input line, {@code approx} when the numbers come
     * from the fallback rule.
     */
    public record Result(String header, List<List<Edit>> edits, boolean approx) {}

    private static final Pattern STAT = Pattern.compile("^(DMG|HP|ENERGY REGEN):\\s*(.*?)\\s*\\(([^()]*)\\)\\s*$");
    /** The base stats an Orb of Transcendence raises: the level ones and ARMOR. */
    private static final Pattern TRANSCENDED_STAT =
            Pattern.compile("^(DMG|HP|ENERGY REGEN|ARMOR):\\s*(.*?)\\s*\\(([^()]*)\\)\\s*$");
    /** An attribute line: "ACCURACY: +11 (10-16)", "* ITEM FIND: +4% +1% (3-5)" (groups: name, roll, min, max). */
    private static final Pattern ATTRIBUTE = Pattern.compile(
            "^(?:\\* )?([A-Za-z][A-Za-z .\\-]*?): \\+?(\\d+(?:\\.\\d+)?)%?(?: \\+\\d+(?:\\.\\d+)?%?)? \\((\\d+(?:\\.\\d+)?)-(\\d+(?:\\.\\d+)?)\\)$");

    private static final Pattern NUM = Pattern.compile("\\d+(?:\\.\\d+)?");
    private static final Pattern PART = Pattern.compile("(\\d+(?:\\.\\d+)?)(?:\\s*-\\s*(\\d+(?:\\.\\d+)?))?");
    private static final Pattern NAME_ENCHANT = Pattern.compile("^\\[\\+(\\d+)] ");

    /** The median level of each tier: DR's level rule is 1 % of the median per level around it. */
    private static final double[] MEDIAN = {0, 10.5, 30.5, 50, 70, 93};

    /** The gear kind of a vanilla item id ("minecraft:diamond_hoe" is SCYTHE), or null when it is not gear. */
    public static String kindOf(String itemId) {
        return WikiRanges.kindOf(itemId);
    }

    /**
     * The gear facts of an item that carries no {@code dr:*} data (one shown in chat, whose hover has only a name and lore):
     * the level and rarity come from the lore ("Mythic [Lv 100]", see {@link HoverRules#lore}), the enchant from the name
     * ("[+3] Name"). Null when the lore has no level.
     */
    public static Gear fromLore(String kind, List<String> text, boolean chaosed) {
        HoverRules.Lore lore = HoverRules.lore(text);
        if (kind == null || lore.level() < 1) return null;
        int enchant = 0;
        if (!text.isEmpty()) {
            Matcher n = NAME_ENCHANT.matcher(text.get(0).trim());
            if (n.find()) enchant = Integer.parseInt(n.group(1));
        }
        return new Gear(kind, lore.level(), lore.rarity(), enchant, chaosed);
    }

    /** True when the lines carry a base stat the preview can change (DMG, HP or ENERGY REGEN with a bracket). */
    public static boolean hasBaseStat(List<String> lines) {
        for (String s : lines) if (STAT.matcher(s.trim()).matches()) return true;
        return false;
    }

    /**
     * False at the last level of the item's tier (20, 40, 60, 80) and from level 100 on (levels 101-105 only drop): the level
     * preview is not shown then, only the enchant ones.
     */
    public static boolean hasNextLevel(Gear g) {
        if (g.chaosed()) return false; // an item an Orb of Chaos was used on gets no level preview
        int t = tier(g.level());
        return t > 0 && g.level() < MAX_WISDOM_LEVEL && tier(g.level() + 1) == t;
    }

    /** True below +8: an enchant scroll does not go past +8. */
    public static boolean hasNextEnchant(Gear g) {
        return g.enchant() < EnchantRules.MAX_ENCHANT;
    }

    /** True for an item no Orb of Chaos was used on, below +9. */
    public static boolean canChaos(Gear g) {
        return !g.chaosed() && g.enchant() < EnchantRules.MAX_CHAOS_ENCHANT;
    }

    /**
     * Where a mythic's main base stat (DMG, else HP) sits on the rarity scale ({@link MythicGrade#position}), its enchant
     * taken out; NaN for an unknown kind or without the stat.
     */
    public static double grade(Gear g, List<String> lines) {
        if (g.kind() == null) return Double.NaN;
        return MythicGrade.gradeOf(g.kind(), g.level(), lines, 1 + ENCHANT_STEP * g.enchant());
    }

    /** True for a normal mythic (not yet red) of a kind the item ranges know: an Orb of Transcendence can make it red. */
    public static boolean canTranscend(Gear g) {
        return "MYTHIC".equals(g.rarity()) && g.kind() != null && WikiRanges.kind(g.kind()) != null;
    }

    /**
     * The item after an Orb of Transcendence (a red mythic): every base stat one rarity up from where its spread sits
     * ({@link MythicGrade#transcended}), the roll at the same place in its bracket; the bonus lines stay. Only when
     * {@link #canTranscend}.
     */
    public static Result transcend(Gear g, List<String> lines) {
        double f = 1 + ENCHANT_STEP * g.enchant();
        List<List<Edit>> out = new ArrayList<>();
        for (String line : lines) {
            List<Edit> e = new ArrayList<>();
            statLine(line, e, TRANSCENDED_STAT, (parts, name) -> {
                double[][] plain = new double[parts.length][];
                for (int p = 0; p < parts.length; p++) plain[p] = new double[] {parts[p][0] / f, parts[p][1] / f};
                double[][] t = MythicGrade.transcended(g.kind(), g.level(), name, plain);
                if (t == null) return null;
                for (double[] b : t) {
                    b[0] *= f;
                    b[1] *= f;
                }
                return t;
            });
            out.add(e);
        }
        return new Result("Orb of Transcendence (red mythic)", out, false);
    }

    /** The item after an Orb of Chaos: +3, at most +9 (+6, +7 and +8 all become +9); only when {@link #canChaos}. */
    public static Result chaos(Gear g, List<String> lines) {
        return enchantTo(
                g, Math.min(g.enchant() + EnchantRules.CHAOS_STEP, EnchantRules.MAX_CHAOS_ENCHANT), true, lines);
    }

    /** The item one level higher; only for an item that has one ({@link #hasNextLevel}). */
    public static Result level(Gear g, List<String> lines) {
        int to = g.level() + 1;
        boolean[] approx = {false};
        List<List<Edit>> out = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            List<Edit> e = new ArrayList<>();
            String line = lines.get(i);
            Matcher lv = Nameplate.TAG.matcher(line);
            if (lv.find()) e.add(new Edit(lv.start(1), lv.end(1), Integer.toString(to)));
            statLine(line, e, (parts, name) -> levelBrackets(g, to, name, parts, approx));
            if (to > WikiLevels.ATTRIBUTE_KNEE) attributeLine(g, line, to, e);
            out.add(e);
        }
        return new Result(
                "Level " + g.level() + " → " + to + " (Orb of Wisdom)" + (approx[0] ? " ~" : ""), out, approx[0]);
    }

    /** The item {@code plus} enchant levels higher ("+4 → +5 (Enchantment Scroll)" for 1, "+4 → +7 (Orb of Chaos)" for 3). */
    public static Result enchant(Gear g, int plus, List<String> lines) {
        return enchantTo(g, g.enchant() + plus, plus == EnchantRules.CHAOS_STEP, lines);
    }

    private static Result enchantTo(Gear g, int to, boolean chaos, List<String> lines) {
        double f = (1 + ENCHANT_STEP * to) / (1 + ENCHANT_STEP * g.enchant());
        List<List<Edit>> out = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            List<Edit> e = new ArrayList<>();
            String line = lines.get(i);
            if (i == 0) {
                Matcher n = NAME_ENCHANT.matcher(line);
                if (n.find()) e.add(new Edit(n.start(1), n.end(1), Integer.toString(to)));
                else e.add(new Edit(0, 0, "[+" + to + "] "));
            }
            statLine(line, e, (parts, name) -> {
                double[][] b = new double[parts.length][];
                for (int p = 0; p < parts.length; p++) b[p] = new double[] {parts[p][0] * f, parts[p][1] * f};
                return b;
            });
            out.add(e);
        }
        String header =
                "+" + g.enchant() + " → +" + to + (chaos ? " (Orb of Chaos, if +3 enchants)" : " (Enchantment Scroll)");
        return new Result(header, out, false);
    }

    /**
     * Above level 100 an attribute's min rises with each level ({@link WikiLevels#attributeAt}): the bracket moves to the one of
     * level {@code to}, and the roll stays where it is unless it falls below the new min (then it is shown at the new min).
     */
    private static void attributeLine(Gear g, String line, int to, List<Edit> out) {
        Matcher m = ATTRIBUTE.matcher(line.trim());
        if (!m.matches() || g.kind() == null || STAT.matcher(line.trim()).matches()) return;
        WikiRanges.Tier t = WikiRanges.tier(g.kind(), 5);
        if (t == null) return;
        int off = line.indexOf(line.trim());
        for (WikiRanges.Stat a : t.attributes()) {
            if (!a.name().equals(m.group(1))
                    || a.first().size() != 1
                    || a.first().get(0) == null) continue;
            double[] base = a.first().get(0);
            double max = Double.parseDouble(m.group(4));
            if (base[1] != max) return; // not this attribute's bracket
            double newMin = WikiLevels.attributeAt(base, to)[0];
            out.add(new Edit(off + m.start(3), off + m.end(3), fmt(newMin, decimalsOf(m.group(3)))));
            double roll = Double.parseDouble(m.group(2));
            if (roll < newMin) out.add(new Edit(off + m.start(2), off + m.end(2), fmt(newMin, decimalsOf(m.group(2)))));
            return;
        }
    }

    private static int decimalsOf(String number) {
        int dot = number.indexOf('.');
        return dot < 0 ? 0 : number.length() - dot - 1;
    }

    /** The new brackets of a stat's parts from the item's own ones; null leaves the line as it is. */
    private interface Rebracket {
        double[][] apply(double[][] parts, String stat);
    }

    /** Adds the edits that move the roll(s) and bracket(s) of a base stat line, when the line is one. */
    private static void statLine(String line, List<Edit> out, Rebracket re) {
        statLine(line, out, STAT, re);
    }

    /** As {@link #statLine(String, List, Rebracket)}, for the stats {@code stat} matches. */
    private static void statLine(String line, List<Edit> out, Pattern stat, Rebracket re) {
        Matcher m = stat.matcher(line);
        if (!m.matches()) return;
        // The brackets: one part each, "min-max" (a fixed value has no spread and is left alone).
        List<double[]> parts = new ArrayList<>();
        List<int[]> spans = new ArrayList<>(); // per part: min start/end, max start/end
        Matcher pm = PART.matcher(m.group(3));
        int base3 = m.start(3);
        while (pm.find()) {
            if (pm.group(2) == null) return;
            parts.add(new double[] {Double.parseDouble(pm.group(1)), Double.parseDouble(pm.group(2))});
            spans.add(new int[] {base3 + pm.start(1), base3 + pm.end(1), base3 + pm.start(2), base3 + pm.end(2)});
        }
        if (parts.isEmpty()) return;
        // The rolls: the first numbers before the bracket, one per part (a bonus after them is not touched).
        List<double[]> rolls = new ArrayList<>(); // {value, start, end, decimals}
        Matcher nm = NUM.matcher(m.group(2));
        int base2 = m.start(2);
        while (nm.find() && rolls.size() < parts.size()) {
            String t = nm.group();
            int dot = t.indexOf('.');
            rolls.add(new double[] {
                Double.parseDouble(t), base2 + nm.start(), base2 + nm.end(), dot < 0 ? 0 : t.length() - dot - 1
            });
        }
        if (rolls.size() != parts.size()) return;
        double[][] old = parts.toArray(new double[0][]);
        double[][] now = re.apply(old, m.group(1));
        if (now == null) return;
        for (int p = 0; p < old.length; p++) {
            double[] r = rolls.get(p);
            int dec = (int) r[3];
            double lo = old[p][0], hi = old[p][1];
            double v = r[0];
            double nv = hi > lo ? now[p][0] + (v - lo) / (hi - lo) * (now[p][1] - now[p][0]) : now[p][0];
            out.add(new Edit((int) r[1], (int) r[2], fmt(nv, dec)));
            int[] s = spans.get(p);
            out.add(new Edit(s[0], s[1], fmt(now[p][0], dec)));
            out.add(new Edit(s[2], s[3], fmt(now[p][1], dec)));
        }
    }

    /** The brackets of the stat at {@code to}, with the item's enchant in them; null when the stat has no such parts. */
    private static double[][] levelBrackets(Gear g, int to, String stat, double[][] parts, boolean[] approx) {
        double enchant = 1 + ENCHANT_STEP * g.enchant();
        double[][] wiki = wiki(g, to, stat, parts.length);
        double[][] out = new double[parts.length][];
        if (wiki != null) {
            for (int p = 0; p < parts.length; p++) out[p] = new double[] {wiki[p][0] * enchant, wiki[p][1] * enchant};
            return out;
        }
        approx[0] = true;
        double m = MEDIAN[Math.max(1, Math.min(5, tier(g.level())))];
        double r = (1 + 0.01 * (to - m)) / (1 + 0.01 * (g.level() - m));
        for (int p = 0; p < parts.length; p++) out[p] = new double[] {parts[p][0] * r, parts[p][1] * r};
        return out;
    }

    /** The wiki's +0 brackets of the stat at {@code level}; null when the data has no complete answer. */
    private static double[][] wiki(Gear g, int level, String stat, int parts) {
        if (g.kind() == null || g.rarity() == null) return null;
        int tier = tier(level);
        WikiRanges.Tier t = WikiRanges.tier(g.kind(), tier);
        WikiRanges.Rarity cell = WikiRanges.cell(g.kind(), tier, g.rarity());
        if (t == null || cell == null) return null;
        for (WikiRanges.Stat s : cell.stats()) {
            if (!s.name().equals(stat) || !"base".equals(s.role())) continue;
            List<double[]> b = WikiLevels.brackets(t, s, level);
            if (b.size() != parts) return null;
            double[][] out = new double[parts][];
            for (int p = 0; p < parts; p++) {
                if (b.get(p) == null) return null;
                out[p] = b.get(p);
            }
            return out;
        }
        return null;
    }

    /** The tier (1-5) of a level, 0 below level 1 ({@link Tier#fromLevel}). */
    static int tier(int level) {
        return Tier.fromLevel(level).number();
    }

    /** A number with {@code decimals} places, rounded half up. */
    static String fmt(double v, int decimals) {
        double m = Math.pow(10, decimals);
        double r = Math.floor(v * m + 0.5) / m;
        return String.format(Locale.ROOT, "%." + decimals + "f", r);
    }

    /** The lines with the edits applied, for tests and for lines without styling. */
    public static String apply(String line, List<Edit> edits) {
        List<Edit> sorted = new ArrayList<>(edits);
        sorted.sort((a, b) ->
                b.start() != a.start() ? Integer.compare(b.start(), a.start()) : Integer.compare(b.end(), a.end()));
        StringBuilder sb = new StringBuilder(line);
        for (Edit e : sorted) sb.replace(e.start(), e.end(), e.text());
        return sb.toString();
    }

    private UpgradeModel() {}
}
