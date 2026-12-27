package com.drtheory.companion.feature.augment;

import com.drtheory.companion.core.domain.StatNames;
import com.drtheory.companion.core.domain.augment.AugmentOdds;
import com.drtheory.companion.feature.augment.model.AugmentRarity;
import com.drtheory.companion.feature.augment.model.AugmentRun;
import com.drtheory.companion.ui.RuleSetLines;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Numbers for the Augments tab, from the logged rolls and runs. */
public final class AugmentStats {

    /** A row: heading, text (fraction -1) or a bar with its fraction, colour and value text. */
    public static final class Line {
        public final String label, value;
        public final float fraction;
        public final int colour;
        public final boolean heading;

        Line(String label, String value, float fraction, int colour, boolean heading) {
            this.label = label;
            this.value = value;
            this.fraction = fraction;
            this.colour = colour;
            this.heading = heading;
        }
    }

    private static Line head(String s) {
        return new Line(s, null, -1, 0, true);
    }

    private static Line text(String l, String v) {
        return new Line(l, v, -1, 0, false);
    }

    private static Line bar(String l, String v, float f, int c) {
        return new Line(l, v, f, c, false);
    }

    private final List<AugmentLog.Roll> rolls;
    private final List<AugmentLog.Run> runs;

    public AugmentStats(List<AugmentLog.Roll> rolls, List<AugmentLog.Run> runs) {
        this.rolls = rolls;
        this.runs = runs;
    }

    public int rolls() {
        return rolls.size();
    }

    private static String pct(double f) {
        if (f > 0 && f < 0.0001) return "<0.01%";
        return f > 0 && f < 0.001
                ? String.format(Locale.ROOT, "%.2f%%", f * 100)
                : String.format(Locale.ROOT, "%.1f%%", f * 100);
    }

    /** Left column: totals and the rarity of every augment. */
    public List<Line> summary() {
        List<Line> out = new ArrayList<>();
        long gems = 0;
        for (AugmentLog.Roll r : rolls) gems += r.cost;
        out.add(head("TOTALS"));
        out.add(text("§7Rolls", "§f" + String.format(Locale.ROOT, "%,d", rolls.size())));
        out.add(text("§7Gems spent", "§a" + String.format(Locale.ROOT, "%,d", gems) + "g"));
        out.add(text(
                "§7Per roll",
                "§a" + (rolls.isEmpty() ? "0" : String.format(Locale.ROOT, "%,d", gems / rolls.size())) + "g"));
        // Rarity of every augment landed (a roll can land several); Mythic items roll only Mythic, so they are left
        // out.
        int[] byRar = new int[7];
        int total = 0;
        for (AugmentLog.Roll r : rolls) {
            if (r.mythic) continue;
            for (int v : r.rolled.values()) {
                byRar[Math.max(0, Math.min(6, v))]++;
                total++;
            }
        }
        out.add(head("AUGMENT RARITY"));
        for (int i = 1; i <= 5; i++) {
            float f = total > 0 ? byRar[i] / (float) total : 0;
            out.add(bar(
                    AugmentRarity.code(i) + AugmentRarity.name(i),
                    pct(f) + " §8(" + byRar[i] + ")",
                    f,
                    AugmentRarity.colour(i)));
        }
        return out;
    }

    private static String name(int r) {
        return AugmentRarity.code(r) + AugmentRarity.name(r);
    }

    /** "Rare", "Rare ×3". */
    private static String counted(int r, int n) {
        return name(r) + (n > 1 ? " §f×" + n : "");
    }

    /** A roll's augments counted per rarity (index 1..6). */
    private static int[] count(Collection<Integer> rarities) {
        int[] n = new int[7];
        for (int v : rarities) n[Math.max(0, Math.min(6, v))]++;
        return n;
    }

    /** Rows of one section: bars scaled to the section's largest so small shares stay visible. */
    private void section(List<Line> out, String heading, List<Object[]> rows) {
        if (rows.isEmpty()) return;
        double max = 0;
        for (Object[] r : rows) if (r.length < 5) max = Math.max(max, share(r)); // a 5th element: not part of the scale
        out.add(head(heading));
        for (Object[] r : rows) {
            double f = share(r);
            out.add(bar(
                    (String) r[0], pct(f) + " §8(" + r[1] + ")", max > 0 ? (float) Math.min(1, f / max) : 1, (Integer)
                            r[2]));
        }
    }

    /** A section row {label, count, colour[, denominator]}: its share of the denominator (all rolls by default). */
    private double share(Object[] r) {
        int of = r.length > 3 ? (Integer) r[3] : rolls.size();
        return (Integer) r[1] / (double) Math.max(1, of);
    }

    /**
     * Right column: roll combinations, grouped — one augment by rarity; N augments all of one rarity; how many
     * augments a roll lands at all; mixed rolls grouped by their best rarity and how many of it, each group followed
     * by the lower rarities it came with. Everything sorted Common → Mythic.
     */
    public List<Line> details() {
        List<Line> out = new ArrayList<>();
        int[][] same = new int[7][7]; // [augments][rarity] → rolls with only that rarity
        int[] perRoll = new int[7]; // augments landed → rolls
        // Mixed rolls: "best rarity, count" → lower-rarity part → rolls.
        Map<Integer, Map<String, Integer>> mixed = new TreeMap<>();
        Map<String, int[]> lowerOrder = new LinkedHashMap<>();
        int base = 0; // rolls on non-Mythic items: the rarity sections' denominator
        for (AugmentLog.Roll r : rolls) if (!r.mythic) base++;
        final int of = Math.max(1, base);
        for (AugmentLog.Roll r : rolls) {
            int[] n = count(r.rolled.values());
            int total = 0, distinct = 0, best = 0;
            for (int k = 1; k <= 6; k++)
                if (n[k] > 0) {
                    total += n[k];
                    distinct++;
                    best = k;
                }
            if (total == 0) continue;
            perRoll[Math.min(AugmentOdds.MAX_AUGMENTS, total)]++;
            if (r.mythic) continue; // a Mythic item's augments are all Mythic: its odds are the per-roll counts
            if (distinct == 1) {
                same[Math.min(AugmentOdds.MAX_AUGMENTS, total)][best]++;
                continue;
            }
            StringBuilder low = new StringBuilder();
            for (int k = best - 1; k >= 1; k--) {
                if (n[k] == 0) continue;
                low.append(low.length() > 0 ? " §8+ " : "").append(counted(k, n[k]));
            }
            mixed.computeIfAbsent(best * 10 + Math.min(9, n[best]), x -> new LinkedHashMap<String, Integer>())
                    .merge(low.toString(), 1, Integer::sum);
            int[] lowOnly = Arrays.copyOf(n, 7);
            for (int k = best; k <= 6; k++) lowOnly[k] = 0;
            lowerOrder.putIfAbsent(low.toString(), lowOnly);
        }
        for (int c = 1; c <= AugmentOdds.MAX_AUGMENTS; c++) { // the smith lands at most 4 augments a roll
            List<Object[]> rows = new ArrayList<>();
            for (int k = 1; k <= 5; k++) {
                if (same[c][k] == 0 && c > 1) continue; // one-augment rarities always listed
                rows.add(new Object[] {counted(k, c), same[c][k], AugmentRarity.colour(k), of});
            }
            // Mythic ×N: a Mythic item rolls only Mythic, so its chance is the generic chance of N augments.
            if (perRoll[c] > 0)
                rows.add(new Object[] {
                    counted(6, c) + " §8(Mythic items)", perRoll[c], AugmentRarity.colour(6), rolls.size(), true
                });
            section(out, c == 1 ? "1 AUGMENT" : c + " AUGMENTS  §r§8all one rarity", rows);
        }
        List<Object[]> any = new ArrayList<>();
        for (int c = 1; c <= AugmentOdds.MAX_AUGMENTS; c++)
            any.add(new Object[] {
                "§f" + c + (c == 1 ? " augment" : " augments"), perRoll[c], AugmentTokens.PROGRESS_BLUE.argb()
            });
        section(out, "AUGMENTS PER ROLL  §r§8any rarities", any);
        if (!mixed.isEmpty()) {
            int max = 1;
            for (Map<String, Integer> g : mixed.values()) for (int v : g.values()) max = Math.max(max, v);
            int gmax = 1;
            for (Map<String, Integer> g : mixed.values())
                gmax = Math.max(
                        gmax, g.values().stream().mapToInt(Integer::intValue).sum());
            out.add(head("MIXED  §r§8by best rarity, with lower ones"));
            for (Map.Entry<Integer, Map<String, Integer>> g : mixed.entrySet()) {
                int best = g.getKey() / 10, cnt = g.getKey() % 10;
                int sum = g.getValue().values().stream()
                        .mapToInt(Integer::intValue)
                        .sum();
                out.add(bar(
                        counted(best, cnt) + " §8+ lower",
                        pct(sum / (double) of) + " §8(" + sum + ")",
                        sum / (float) gmax,
                        AugmentRarity.colour(best)));
                List<Map.Entry<String, Integer>> kids =
                        new ArrayList<>(g.getValue().entrySet());
                kids.sort((x, y) -> { // lower part ordered by its best rarity, then counts, Common first
                    int[] a = lowerOrder.get(x.getKey()), b = lowerOrder.get(y.getKey());
                    for (int k = 6; k >= 1; k--) {
                        if (a[k] != b[k]) return Integer.compare(a[k], b[k]);
                    }
                    return 0;
                });
                for (Map.Entry<String, Integer> k : kids) {
                    if (g.getValue().size() == 1) break; // a single sub-combination says nothing more than its group
                    out.add(bar(
                            "    §8+ " + k.getKey(),
                            pct(k.getValue() / (double) of) + " §8(" + k.getValue() + ")",
                            k.getValue() / (float) max,
                            AugmentTokens.PROGRESS_BLUE.withAlphaByte(0x80).argb()));
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ runs page

    /** Run list label: the custom name, else the item. */
    public static String runTitle(AugmentLog.Run r) {
        return r.name != null && !r.name.isBlank() ? r.name : r.item;
    }

    /** The runs, newest first (the Runs page's list). */
    public List<AugmentLog.Run> runsNewestFirst() {
        List<AugmentLog.Run> out = new ArrayList<>(runs);
        Collections.reverse(out);
        return out;
    }

    /**
     * The rolls a run made: those logged for its item after the previous run ended, up to the run's own time. Empty
     * when that doesn't add up to the run's roll count (the run's rolls were logged by an older version, or a single
     * "Augment x1" click fell in between), so the page never shows rolls that are not the run's.
     */
    public List<AugmentLog.Roll> rollsOf(AugmentLog.Run run) {
        long from = Long.MIN_VALUE;
        for (AugmentLog.Run o : runs) if (o.t < run.t && o.t > from) from = o.t;
        List<AugmentLog.Roll> out = new ArrayList<>();
        for (AugmentLog.Roll r : rolls) if (r.t > from && r.t <= run.t && r.item.equals(run.item)) out.add(r);
        return out.size() == run.rolls ? out : new ArrayList<AugmentLog.Roll>();
    }

    /** The Runs page's detail view of one run. */
    /** Rolls by how many augments they landed (index 0 = none, capped at {@link AugmentOdds#MAX_AUGMENTS}). */
    static int[] perRoll(List<AugmentLog.Roll> rolls) {
        int[] out = new int[AugmentOdds.MAX_AUGMENTS + 1];
        for (AugmentLog.Roll x : rolls) out[Math.min(AugmentOdds.MAX_AUGMENTS, x.rolled.size())]++;
        return out;
    }

    /** The side log's lines for a run's rolls, newest first under a heading (the last {@link #MAX_ROLL_LINES}); a roll that met a target ends in a green check. */
    static List<Line> rollLines(List<AugmentLog.Roll> mine) {
        List<Line> out = new ArrayList<>();
        out.add(head("ROLLS  §r§8newest first"));
        int from = Math.max(0, mine.size() - MAX_ROLL_LINES);
        for (int i = mine.size() - 1; i >= from; i--) {
            AugmentLog.Roll x = mine.get(i);
            out.add(text(AugmentRun.logLine(i + 1, x.rolled) + (x.hit ? " §a✔" : ""), null));
        }
        return out;
    }

    /** The most roll lines a run's detail lists. */
    static final int MAX_ROLL_LINES = 500;

    public List<Line> runDetails(AugmentLog.Run r) {
        List<Line> out = new ArrayList<>();
        boolean ok = r.result != null && r.result.startsWith("Targets");
        out.add(head((ok ? "§a✔ " : "§c✘ ") + runTitle(r)));
        if (r.name != null && !r.name.isBlank()) out.add(text("§7Item", "§f" + r.item));
        out.add(text("§7Result", (ok ? "§a" : "§c") + r.result));
        out.add(text("§7Rolls", "§f" + String.format(Locale.ROOT, "%,d", r.rolls)));
        out.add(text("§7Gems spent", "§a" + String.format(Locale.ROOT, "%,d", r.gems) + "g"));
        out.add(text(
                "§7Per roll", "§a" + (r.rolls == 0 ? "0" : String.format(Locale.ROOT, "%,d", r.gems / r.rolls)) + "g"));
        if (r.sets != null && !r.sets.isEmpty()) {
            out.add(head("RULE SETS"));
            for (String l : RuleSetLines.of(r.sets)) out.add(text(l, null));
        } else if (!r.targets.isEmpty()) {
            out.add(head("TARGETS"));
            for (Map.Entry<String, Integer> e : r.targets.entrySet()) {
                int m = Math.max(0, Math.min(6, e.getValue()));
                out.add(text(
                        (r.must.contains(e.getKey()) ? "§6! " : "  ")
                                + AugmentRarity.code(m)
                                + StatNames.label(e.getKey()),
                        AugmentRarity.code(m) + AugmentRarity.name(m) + "+"));
            }
        }
        List<AugmentLog.Roll> mine = rollsOf(r);
        if (!mine.isEmpty()) {
            int[] by = new int[7];
            int total = 0;
            for (AugmentLog.Roll x : mine) {
                if (x.mythic) continue;
                for (int v : x.rolled.values()) {
                    by[Math.max(0, Math.min(6, v))]++;
                    total++;
                }
            }
            if (total > 0) {
                out.add(head("AUGMENTS LANDED  §r§8in this run"));
                for (int i = 1; i <= 5; i++) {
                    float f = by[i] / (float) total;
                    out.add(bar(
                            AugmentRarity.code(i) + AugmentRarity.name(i),
                            pct(f) + " §8(" + by[i] + ")",
                            f,
                            AugmentRarity.colour(i)));
                }
            }
            int[] per = perRoll(mine); // how many augments each roll landed, as the Statistics part counts them
            if (mine.size() > 0) {
                out.add(head("AUGMENTS PER ROLL  §r§8in this run"));
                for (int c = 1; c <= AugmentOdds.MAX_AUGMENTS; c++) {
                    float f = per[c] / (float) mine.size();
                    out.add(bar(
                            "§f" + c + (c == 1 ? " augment" : " augments"),
                            pct(f) + " §8(" + per[c] + ")",
                            f,
                            AugmentTokens.PROGRESS_BLUE.argb()));
                }
            }
            out.addAll(rollLines(mine));
        }
        return out;
    }
}
