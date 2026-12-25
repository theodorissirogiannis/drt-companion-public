package com.drtheory.companion.core.domain.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Where a mythic's base stat sits among the normal rarities. Mythics have their own spreads: a named elite's DMG or HP bracket
 * equals the Rare one of its kind and level, or lies halfway between Rare and Epic, or equals the Epic one (measured on the 108
 * named-elite items). An Orb of Transmutation (red mythic) moves every base stat exactly one rarity up and keeps the roll's
 * place in its bracket; the bonus lines do not change.
 *
 * <p>The scale is 0 Common, 1 Uncommon, 2 Rare, 3 Epic, 4 Legendary; a stat's position comes from the mean of its brackets
 * against the mean of each rarity's +0 brackets at the item's level ({@link WikiRanges}, {@link WikiLevels}).
 */
public final class MythicGrade {

    private static final String[] NAMES = {"Common", "Uncommon", "Rare", "Epic", "Legendary"};
    private static final char[] LETTERS = {'C', 'U', 'R', 'E', 'L'};
    /** DR's rarity colours, by scale step. */
    private static final char[] COLOURS = {'f', 'a', 'b', 'd', 'e'};

    /** The tier (1-5) of an item level, 0 outside 1-105. */
    public static int tierOf(int level) {
        if (level < 1 || level > 105) return 0;
        return level <= 20 ? 1 : level <= 40 ? 2 : level <= 60 ? 3 : level <= 80 ? 4 : 5;
    }

    /** Each rarity's +0 brackets of {@code stat} at {@code level}, null where the data has none or not with {@code parts} parts. */
    static double[][][] scale(String kind, int level, String stat, int parts) {
        WikiRanges.Tier t = kind == null ? null : WikiRanges.tier(kind, tierOf(level));
        if (t == null) return null;
        double[][][] out = new double[NAMES.length][][];
        for (int r = 0; r < NAMES.length; r++) {
            WikiRanges.Rarity cell = WikiRanges.cell(kind, t.tier(), WikiRanges.RARITIES.get(r));
            if (cell == null) continue;
            for (WikiRanges.Stat s : cell.stats()) {
                if (!s.name().equals(stat) || !"base".equals(s.role())) continue;
                List<double[]> b = WikiLevels.brackets(t, s, level);
                if (b.size() != parts || b.contains(null)) break;
                out[r] = b.toArray(new double[0][]);
                break;
            }
        }
        return out;
    }

    private static double mean(double[][] parts) {
        double sum = 0;
        for (double[] p : parts) sum += p[0] + p[1];
        return sum / (2 * parts.length);
    }

    /**
     * The position (0 Common … 4 Legendary, fractions between) of a stat with these +0 brackets; NaN when fewer than two
     * rarities are known. Past Legendary it goes on at the Epic → Legendary step.
     */
    public static double position(String kind, int level, String stat, double[][] parts) {
        double[][][] sc = scale(kind, level, stat, parts.length);
        if (sc == null) return Double.NaN;
        int n = 0;
        int[] k = new int[sc.length];
        double[] m = new double[sc.length];
        for (int r = 0; r < sc.length; r++)
            if (sc[r] != null) {
                k[n] = r;
                m[n++] = mean(sc[r]);
            }
        if (n < 2) return Double.NaN;
        double v = mean(parts);
        int j = 1;
        while (j < n - 1 && v > m[j]) j++;
        return k[j - 1] + (v - m[j - 1]) / (m[j] - m[j - 1]) * (k[j] - k[j - 1]);
    }

    /** The +0 brackets at {@code position} on the scale, between the two nearest known rarities (beyond them, extrapolated); null when unknown. */
    public static double[][] at(String kind, int level, String stat, double position, int parts) {
        double[][][] sc = scale(kind, level, stat, parts);
        if (sc == null) return null;
        int lo = -1, hi = -1;
        for (int r = 0; r < sc.length; r++) {
            if (sc[r] == null) continue;
            if (r <= position || lo < 0) lo = r;
        }
        for (int r = 0; r < sc.length; r++)
            if (sc[r] != null && r > lo) {
                hi = r;
                break;
            }
        if (hi < 0) { // at or past the last known rarity: use the step below it
            hi = lo;
            for (int r = lo - 1; r >= 0; r--)
                if (sc[r] != null) {
                    lo = r;
                    break;
                }
        }
        if (lo < 0 || hi < 0 || lo == hi) return null;
        double f = (position - lo) / (hi - lo);
        double[][] out = new double[parts][];
        for (int p = 0; p < parts; p++)
            out[p] = new double[] {
                sc[lo][p][0] + (sc[hi][p][0] - sc[lo][p][0]) * f, sc[lo][p][1] + (sc[hi][p][1] - sc[lo][p][1]) * f
            };
        return out;
    }

    /** The position rounded to the half step mythic spreads use (Rare, halfway to Epic, Epic, …). */
    public static double snap(double position) {
        return Math.round(position * 2) / 2.0;
    }

    /** The +0 brackets of the stat after an Orb of Transmutation: one rarity up from its snapped position; null when unknown. */
    public static double[][] transmuted(String kind, int level, String stat, double[][] parts) {
        double pos = position(kind, level, stat, parts);
        return Double.isNaN(pos) ? null : at(kind, level, stat, snap(pos) + 1, parts.length);
    }

    /** "Rare", "Rare +50 % → Epic", "Legendary +50 %": the rarity at or below, and how far towards the next (5 % steps). */
    public static String label(double position) {
        if (Double.isNaN(position)) return "";
        double p = Math.max(0, position);
        int i = (int) Math.floor(p + 0.05);
        int pct = (int) Math.round((p - i) * 20) * 5;
        if (i >= NAMES.length - 1) {
            int over = (int) Math.round((p - (NAMES.length - 1)) * 20) * 5;
            return over <= 0 ? NAMES[NAMES.length - 1] : NAMES[NAMES.length - 1] + " +" + over + " %";
        }
        if (pct <= 0) return NAMES[i];
        if (pct >= 100) return NAMES[i + 1];
        return NAMES[i] + " +" + pct + " % → " + NAMES[i + 1];
    }

    /** The first rarity on the {@link #bar}: mythic spreads never sit below Rare. */
    private static final int BAR_FROM = 2;

    /**
     * A small text scale "R─◆─E───L": Rare, Epic and Legendary in their colours (mythics never roll below Rare), a marker
     * where the stat sits. On a rarity the letter is bracketed; the rarities either side of the marker are bright, the rest
     * grey. A position below Rare shows at Rare, one above Legendary at Legendary.
     */
    public static String bar(double position) {
        if (Double.isNaN(position)) return "";
        double p = Math.max(BAR_FROM, Math.min(NAMES.length - 1, position));
        double snapped = Math.round(p * 4) / 4.0; // three cells between two letters: quarter steps
        int on = Math.abs(snapped - Math.rint(snapped)) < 1e-9 ? (int) Math.rint(snapped) : -1;
        int below = (int) Math.floor(snapped);
        StringBuilder b = new StringBuilder();
        for (int r = BAR_FROM; r < NAMES.length; r++) {
            boolean bright = r == on || (on < 0 && (r == below || r == below + 1));
            if (r == on) b.append("§f[§").append(COLOURS[r]).append(LETTERS[r]).append("§f]");
            else b.append(bright ? "§" + COLOURS[r] : "§8").append(LETTERS[r]);
            if (r == NAMES.length - 1) break;
            int cell = on < 0 && r == below ? (int) Math.round((snapped - below) * 4) - 1 : -1;
            for (int c = 0; c < 3; c++) b.append(c == cell ? "§f◆" : "§8─");
        }
        return b.toString();
    }

    private static final Pattern BRACKET = Pattern.compile("\\(([^()]*)\\)\\s*$");
    private static final Pattern PART = Pattern.compile("(\\d+(?:\\.\\d+)?)(?:\\s*-\\s*(\\d+(?:\\.\\d+)?))?");

    /** The stat name of a lore line ("DMG" of "DMG: +186 - 192 (179-187, 187-196)"), "" without a colon. */
    public static String statOf(String line) {
        int c = line.indexOf(':');
        return c < 0 ? "" : line.substring(0, c).trim();
    }

    /** The brackets in a lore line's parentheses, one [min, max] per part (a lone number is [v, v]); null without any. */
    public static double[][] brackets(String line) {
        Matcher m = BRACKET.matcher(line);
        if (!m.find()) return null;
        List<double[]> out = new ArrayList<>();
        for (String part : m.group(1).split(",")) {
            Matcher pm = PART.matcher(part);
            if (!pm.find()) return null;
            double lo = Double.parseDouble(pm.group(1));
            out.add(new double[] {lo, pm.group(2) == null ? lo : Double.parseDouble(pm.group(2))});
        }
        return out.isEmpty() ? null : out.toArray(new double[0][]);
    }

    /** The position of a piece by its main base stat (DMG, else HP) as lore lines show it; NaN when unknown. */
    public static double gradeOf(String kind, int level, List<String> base) {
        return gradeOf(kind, level, base, 1);
    }

    /**
     * As {@link #gradeOf(String, int, List)} on an enchanted item's lines: {@code factor} is what the enchant multiplies the
     * brackets by (1.05 per level), taken out before grading.
     */
    public static double gradeOf(String kind, int level, List<String> base, double factor) {
        for (String main : new String[] {"DMG", "HP"})
            for (String line : base) {
                if (!statOf(line).equals(main)) continue;
                double[][] b = brackets(line);
                if (b == null) return Double.NaN;
                for (double[] part : b) {
                    part[0] /= factor;
                    part[1] /= factor;
                }
                return position(kind, level, main, b);
            }
        return Double.NaN;
    }

    /** DR's rarity id ("EPIC") of a scale step, or "" outside the scale. */
    public static String rarityId(int step) {
        return step >= 0 && step < NAMES.length ? NAMES[step].toUpperCase(Locale.ROOT) : "";
    }

    private MythicGrade() {}
}
