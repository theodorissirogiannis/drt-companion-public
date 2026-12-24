package com.drtheory.companion.feature.wiki.model;

import com.drtheory.companion.core.domain.world.WikiLevels;
import com.drtheory.companion.core.domain.world.WikiRanges;
import com.drtheory.companion.core.io.Lang;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The right-hand lines of the Item Ranges tab: for the chosen item kind, tier and rarity, every stat and attribute with DR's
 * min-max at the tier's first and last level (the bars above pick kind, tier and rarity). A value that is not known shows "-"; the
 * others are plain numbers, worked out between or past the seen levels where DR's own were not seen (a note at the bottom says
 * they may be off by 1 point).
 * Attributes are the same for every rarity, so the tier's one list is shown. A table lists the base stats that grow with the
 * level at every level of the tier ({@link WikiLevels}).
 */
public final class WikiRangeLines {

    private static final String[] SECTIONS = {"Base stats", "Fixed on this kind", "Attributes", "From augments"};
    private static final String[] ROLES = {"base", "innate", "attribute", "augment"};
    private static final List<String> LEVEL_STATS = List.of("DMG", "HP", "ENERGY REGEN");

    private final WikiState st;

    public WikiRangeLines(WikiState st) {
        this.st = st;
    }

    public void lines(List<WikiLine> out) {
        if (WikiRanges.kinds().isEmpty()) {
            out.add(WikiLine.text("§fThe item range data is missing from this jar."));
            return;
        }
        String rarity = WikiRanges.RARITIES.get(st.rangeRarity());
        WikiRanges.Kind kind = WikiRanges.kind(st.rangeKind());
        WikiRanges.Tier tier = WikiRanges.tier(st.rangeKind(), st.rangeTier());
        WikiRanges.Rarity cell = WikiRanges.cell(st.rangeKind(), st.rangeTier(), rarity);
        String title = (kind == null ? st.rangeKind() : kind.label()) + " · T" + st.rangeTier() + " · " + title(rarity);
        out.add(WikiLine.head(title));
        if (tier == null) {
            out.add(WikiLine.text("§fNo item of this kind, tier and rarity has been seen yet."));
            return;
        }
        if (cell == null) out.add(WikiLine.text("§fNo item of this kind, tier and rarity has been seen yet."));
        else {
            out.add(WikiLine.text("§fDR's own ranges for " + cell.items() + " items seen; they depend on the level."));
            out.add(WikiLine.gap());
            out.add(WikiLine.row("§fLevel", "§f" + tier.firstLevel(), "§f" + tier.lastLevel()));
        }
        for (int s = 0; s < ROLES.length; s++) {
            List<WikiRanges.Stat> stats = new ArrayList<>();
            if (ROLES[s].equals("attribute")) stats.addAll(tier.attributes());
            else if (cell != null)
                for (WikiRanges.Stat x : cell.stats()) if (x.role().equals(ROLES[s])) stats.add(x);
            if (stats.isEmpty()) continue;
            if (!ROLES[s].equals("base")) stats.sort(Comparator.comparing(WikiRanges.Stat::name));
            out.add(WikiLine.gap());
            out.add(WikiLine.head("§e" + SECTIONS[s]));
            boolean oneBracket = ROLES[s].equals("attribute") || ROLES[s].equals("augment");
            if (ROLES[s].equals("attribute")) {
                out.add(WikiLine.text("§fAugment bonus: a share of the roll by the augment's rarity,"));
                out.add(WikiLine.text(
                        "§fCommon 10 %, Uncommon 20 %, Rare 30 %, Epic 40 %, Legendary 50 %, Mythic 25 %."));
            }
            for (WikiRanges.Stat x : stats)
                out.add(
                        oneBracket
                                ? WikiLine.row(
                                        "§f" + x.name(),
                                        value(x.first(), x.firstBasis()),
                                        ROLES[s].equals("attribute") ? topLevel(x, tier) : "")
                                : WikiLine.row(
                                        "§f" + x.name(),
                                        value(x.first(), x.firstBasis()),
                                        value(x.last(), x.lastBasis())));
        }
        if (cell != null) levelTable(out, tier, cell);
        out.add(WikiLine.gap());
        out.add(WikiLine.text("§f" + Lang.get("drtcompanion.wiki.ranges.rounding")));
    }

    /** "(Lv 105: 12-16)": a tier 5 attribute's bracket at the tier's last level, where its min has risen; "" for the other tiers. */
    private static String topLevel(WikiRanges.Stat x, WikiRanges.Tier tier) {
        if (tier.lastLevel() <= WikiLevels.ATTRIBUTE_KNEE) return "";
        List<double[]> top = new ArrayList<>();
        for (double[] p : x.first()) {
            if (p == null) return "";
            top.add(WikiLevels.attributeAt(p, tier.lastLevel()));
        }
        return "§f(Lv " + tier.lastLevel() + ": " + WikiRanges.range(top) + ")";
    }

    /** One row per level of the tier for the base stats that grow with the level (at most two columns). */
    private static void levelTable(List<WikiLine> out, WikiRanges.Tier tier, WikiRanges.Rarity cell) {
        List<WikiRanges.Stat> stats = new ArrayList<>();
        for (WikiRanges.Stat x : cell.stats())
            if (x.role().equals("base") && LEVEL_STATS.contains(x.name())) stats.add(x);
        if (stats.isEmpty()) return;
        List<String> heads = new ArrayList<>();
        List<WikiRanges.Stat> of = new ArrayList<>();
        List<Integer> part = new ArrayList<>();
        for (WikiRanges.Stat x : stats)
            for (int p = 0; p < x.first().size(); p++) {
                heads.add(x.first().size() > 1 ? x.name() + (p == 0 ? " (low roll)" : " (high roll)") : x.name());
                of.add(x);
                part.add(p);
            }
        int cols = Math.min(2, heads.size());
        out.add(WikiLine.gap());
        out.add(WikiLine.head("§eBase stats at every level"));
        out.add(WikiLine.row("§fLevel", "§f" + heads.get(0), cols > 1 ? "§f" + heads.get(1) : ""));
        for (int lv = tier.firstLevel(); lv <= tier.lastLevel(); lv++) {
            String[] cell2 = {"", ""};
            for (int c = 0; c < cols; c++) {
                WikiRanges.Stat x = of.get(c);
                List<double[]> parts = WikiLevels.brackets(tier, x, lv);
                List<double[]> one = List.of(parts.get(part.get(c)) == null ? new double[] {} : parts.get(part.get(c)));
                cell2[c] = levelValue(one, x, tier, lv);
            }
            out.add(WikiLine.row("§f" + lv, cell2[0], cell2[1]));
        }
    }

    private static String levelValue(List<double[]> one, WikiRanges.Stat x, WikiRanges.Tier tier, int lv) {
        if (one.get(0).length == 0) return "§f-";
        if (lv == tier.firstLevel()) return value(one, x.firstBasis());
        if (lv == tier.lastLevel()) return value(one, x.lastBasis());
        return "§f" + WikiRanges.range(one);
    }

    /** One value column: the bracket text, marked by how it was found. */
    static String value(List<double[]> parts, WikiRanges.Basis basis) {
        String r = WikiRanges.range(parts);
        if (r.equals("-")) return "§f-";
        return switch (basis) {
            case OBSERVED -> "§f" + r;
            case DERIVED -> "§f" + r;
            case INTERPOLATED, EXTRAPOLATED -> "§f" + r;
            default -> "§f-";
        };
    }

    private static String title(String rarity) {
        return rarity.charAt(0) + rarity.substring(1).toLowerCase(Locale.ROOT);
    }
}
