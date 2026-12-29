package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.GearKind;
import com.drtheory.companion.core.domain.ItemTypes;
import com.drtheory.companion.core.domain.StatNames;
import com.drtheory.companion.core.domain.orbing.BonusRules;
import com.drtheory.companion.core.domain.upgrade.ChaosImprovement;
import com.drtheory.companion.core.domain.upgrade.StandardOdds;
import com.drtheory.companion.core.domain.upgrade.UpgradeStats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The text rows of the Orbing tab's Odds and Statistics parts for the Orb of Chaos, as
 * {label, value} pairs (a null value is a heading or free text): the Odds part shows the standard odds ({@link StandardOdds}),
 * the Statistics part the counts from the player's own records. Pure.
 */
final class OrbUpgradeRows {

    private OrbUpgradeRows() {}

    /**
     * The standard odds ({@link StandardOdds}) for the Orb of Chaos: the loss rate and,
     * for an item that survives, each result's share for normal, mythic and red mythic items, below level 100 and from it.
     */
    static List<String[]> odds() {
        List<String[]> out = new ArrayList<>();
        out.add(new String[] {"§lORB OF CHAOS", null});
        out.add(new String[] {"§7Destroyed", "§c" + StandardOdds.CHAOS_DESTROYED + "%"});
        out.add(new String[] {
            "§7If not destroyed §8(below Lv " + StandardOdds.LEVEL_CAP + " · Lv " + StandardOdds.LEVEL_CAP + "+)", null
        });
        for (UpgradeStats.Group g : UpgradeStats.Group.values()) {
            out.add(new String[] {"§l" + title(g).toUpperCase(Locale.ROOT), null});
            for (ChaosImprovement c : ChaosImprovement.values()) {
                double low = StandardOdds.chaosShare(g, false, c), cap = StandardOdds.chaosShare(g, true, c);
                if (low == 0 && cap == 0) continue;
                out.add(new String[] {"§f" + c.label(g), share(low) + " §8· " + share(cap)});
            }
        }
        out.addAll(chaosWantedLine(BonusRules.get()));
        out.addAll(weightsIntro());
        return out;
    }

    /**
     * The chance one Orb of Chaos on a normal item adds one specific line: it survives, the result is one more line, the new
     * line is the wanted one (drawn by weight among the types still open, as an Augmentation does).
     */
    static List<String[]> chaosWantedLine(BonusRules rules) {
        List<String[]> out = new ArrayList<>();
        out.add(new String[] {"§lORB OF CHAOS: ONE SPECIFIC NEW LINE", null});
        out.add(new String[] {
            "§8Normal items only. Chance = survive " + (100 - StandardOdds.CHAOS_DESTROYED)
                    + "% × one more line × the new line is the one you want.",
            null
        });
        double lowShare = StandardOdds.chaosShare(UpgradeStats.Group.NORMAL, false, ChaosImprovement.ONE_MORE_LINE);
        double capShare = StandardOdds.chaosShare(UpgradeStats.Group.NORMAL, true, ChaosImprovement.ONE_MORE_LINE);
        out.add(new String[] {"§7One more line §8(below Lv 100 · Lv 100+)", share(lowShare) + " §8· " + share(capShare)
        });
        out.add(new String[] {"§71 of 4 types left", wantedCell(0.25)});
        List<String> have = List.of("fire_damage", "vs_monsters", "accuracy", "piercing", "cleave");
        double c = rules.drawChance("SWORD", have, "critical_hit");
        if (c > 0) {
            out.add(new String[] {
                "§7Sword with Fire, vs. Monsters, Accuracy, Piercing, Cleave: Critical Hit §8(" + Math.round(c * 100)
                        + "% of the open weight)",
                wantedCell(c)
            });
        }
        return out;
    }

    private static String wantedCell(double lineChance) {
        return "§f" + pct(StandardOdds.chaosWantedLine(false, lineChance * 100), 1) + " §8· §f"
                + pct(StandardOdds.chaosWantedLine(true, lineChance * 100), 1);
    }

    /** A percent with up to {@code dp} decimals, none when whole ("22.5%", "18%"). */
    private static String pct(double v, int dp) {
        java.math.BigDecimal d = java.math.BigDecimal.valueOf(Math.round(v * 1e6) / 1e6)
                .setScale(dp, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros();
        return d.toPlainString() + "%";
    }

    /** The intro rows above the weight tables. */
    static List<String[]> weightsIntro() {
        List<String[]> out = new ArrayList<>();
        out.add(new String[] {"§lBONUS WEIGHTS §7(Alteration and Augmentation)", null});
        out.add(new String[] {
            "§8Each new line is drawn by weight among the types the item can still take, one per family.", null
        });
        return out;
    }

    /** One table of bonus weights: a column per item kind, a row per stat ({@code cells} hold the weight or "—"), and notes under it. */
    record WeightTable(String title, List<String> columns, List<Row> rows, List<String> notes) {
        record Row(String label, List<String> cells) {}
    }

    /**
     * The bonus weights as two tables, weapons (Sword, Axe, Scythe, Polearm, Crossbow) and armour (Helmet, Chestplate,
     * Leggings, Boots). A row per stat any column rolls: the element stats first, then the rest by highest weight; a
     * cell is the kind's relative weight or "—" when it cannot roll the stat. The "only one of" notes of the families
     * whose members exclude each other go under the table. Read from {@code rules}.
     */
    static List<WeightTable> weightTables(BonusRules rules) {
        List<WeightTable> out = new ArrayList<>();
        for (boolean weapons : new boolean[] {true, false}) {
            List<String> kinds = new ArrayList<>();
            for (GearKind g : GearKind.ordered())
                if ((weapons ? g.isWeapon() : g.isArmour()) && rules.kindNames().contains(g.name()))
                    kinds.add(g.name());
            if (kinds.isEmpty()) continue;
            Map<String, Double> best = new LinkedHashMap<>();
            for (String k : kinds)
                for (BonusRules.TypeWeight t : rules.types(k).values()) best.merge(t.id(), t.weight(), Math::max);
            List<String> ids = new ArrayList<>(best.keySet());
            ids.sort(Comparator.comparing((String id) -> !"element".equals(rules.family(id)))
                    .thenComparing(Comparator.comparingDouble((String id) -> best.get(id))
                            .reversed())
                    .thenComparing(id -> id));
            List<WeightTable.Row> rows = new ArrayList<>();
            for (String id : ids) {
                List<String> cells = new ArrayList<>();
                for (String k : kinds) {
                    BonusRules.TypeWeight w = rules.types(k).get(id);
                    cells.add(w == null ? "§8—" : "§f" + Math.round(w.weight()));
                }
                rows.add(new WeightTable.Row("§7" + StatNames.label("dr:" + id), cells));
            }
            List<String> notes = new ArrayList<>();
            if (weapons)
                for (String fam : rules.familyNames()) {
                    if (ItemTypes.familyAffix(fam) != null) continue;
                    List<String> members = new ArrayList<>();
                    for (String m : rules.members(fam))
                        if (best.containsKey(m)) members.add(StatNames.label("dr:" + m));
                    if (members.size() > 1) notes.add("§8Only one of " + String.join(" / ", members));
                }
            List<String> cols = new ArrayList<>();
            for (String k : kinds) cols.add(kindName(k));
            out.add(new WeightTable(weapons ? "WEAPONS" : "ARMOUR", cols, rows, notes));
        }
        return out;
    }

    private static String share(double pct) {
        return pct == 0 ? "§8—" : "§f" + Math.round(pct) + "%";
    }

    private static String title(UpgradeStats.Group g) {
        return switch (g) {
            case NORMAL -> "Normal items";
            case MYTHIC -> "Mythic items";
            case RED_MYTHIC -> "Red mythic items";
        };
    }

    /** The Orb of Chaos uses and results. */
    static List<String[]> stats(UpgradeStats s) {
        List<String[]> out = new ArrayList<>();
        out.add(new String[] {"§lOrb of Chaos", null});
        out.add(new String[] {"§7All uses", "§f" + s.chaosTries()});
        for (UpgradeStats.Group g : UpgradeStats.Group.values()) {
            out.add(new String[] {"§l" + title(g), null});
            out.add(new String[] {"§7Uses", "§f" + s.chaosTries(g)});
            out.add(new String[] {"§7Destroyed", "§c" + s.chaosDestroyed(g)});
            for (ChaosImprovement c : StandardOdds.possible(g))
                out.add(new String[] {"§7" + c.label(g), "§f" + s.improved(g, c)});
        }
        return out;
    }

    /** An item type as a word: "WEAPON" as "Weapon". */
    static String kindName(String itemType) {
        if (itemType == null || itemType.isEmpty()) return "Item";
        String t = itemType.toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }
}
