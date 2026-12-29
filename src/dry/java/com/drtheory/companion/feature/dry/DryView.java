package com.drtheory.companion.feature.dry;

import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.dry.DryModel;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/** Rows in the Dry tab with their streak, hits and last seen time. */
public final class DryView {

    /** The row groups, in the order of the tab's list. */
    public enum Section {
        TIERS("Tiers", "Kills of each tier since your last gear drop of it", DryModel.Group.TIERS),
        RARITIES("Tier and rarity", "Kills of a tier since your last drop of that rarity", DryModel.Group.RARITIES),
        ELITES("Named elites", "Kills of an elite since one of its items dropped", DryModel.Group.ELITES),
        DUNGEONS(
                "Dungeons",
                "Mob kills in completed runs (one mythic roll each) since a mythic",
                DryModel.Group.DUNGEONS),
        TRANSCENDENCE(DryModel.Group.TRANSCENDENCE, "Completed dungeons since an Orb of Transcendence"),
        TITANS(DryModel.Group.TITANS, "Known-grade Rift Titans since each grade"),
        TRINKETS(DryModel.Group.TRINKETS, "Headhunter and merchant trinkets since each rarity"),
        SCROLLS(DryModel.Group.SCROLLS, "Eligible kills, ore or catches since a Treasure Scroll"),
        MINING_ORBS(DryModel.Group.MINING_ORBS, "Successful Mining Treasure Finds since each orb"),
        FISHING_TREASURE(DryModel.Group.FISHING_TREASURE, "Successful Fishing Treasure Finds since each reward"),
        SLIME(DryModel.Group.SLIME, "Recorded slime reward rolls since each result");
        private final String title, about;
        private final DryModel.Group group;

        Section(String title, String about, DryModel.Group group) {
            this.title = title;
            this.about = about;
            this.group = group;
        }

        Section(DryModel.Group group, String about) {
            this(lootGroup(group).title(), about, group);
        }

        public String title() {
            return title;
        }

        public String about() {
            return about;
        }

        public DryModel.Group group() {
            return group;
        }
    }

    /** One row: {@code key} is its mark key, {@code label} the text (with colour codes), {@code dry} the count, {@code drops} the drops seen and {@code last} the time of the last (0 = never). */
    public record Row(String key, String label, long dry, long drops, long last) {}

    /** The rarities every tier lists, rarest last; red mythic is listed once a drop of it was seen. */
    static final List<String> RARITIES = Rarity.names(Rarity.LISTED);

    public static List<Row> rows(DryModel m, Section s) {
        List<Row> out = new ArrayList<>();
        switch (s) {
            case TIERS -> {
                for (int t = 1; t <= 5; t++) out.add(row(m, DryModel.tierKey(t), tierLabel(t)));
            }
            case RARITIES -> {
                for (int t = 1; t <= 5; t++) {
                    List<String> rarities = new ArrayList<>(RARITIES);
                    if (m.drops(DryModel.rarityKey(t, "RED_MYTHIC")) > 0) rarities.add("RED_MYTHIC");
                    for (String r : rarities) out.add(row(m, DryModel.rarityKey(t, r), rarityLabel(t, r)));
                }
            }
            case ELITES -> {
                TreeSet<String> extra = new TreeSet<>();
                for (String k : m.markKeys()) if (k.startsWith("E|")) extra.add(k.substring(2));
                for (String k : m.counters().keySet()) if (k.startsWith("E|")) extra.add(k.substring(2));
                for (String name : DryElites.all()) {
                    out.add(row(m, DryModel.eliteKey(name), name));
                    extra.remove(name);
                }
                for (String name : extra) out.add(row(m, DryModel.eliteKey(name), name));
            }
            case DUNGEONS -> {
                out.add(row(m, DryModel.ALL_DUNGEONS, "All dungeons"));
                TreeSet<String> names = new TreeSet<>();
                for (String k : m.counters().keySet())
                    if (k.startsWith("D|") && !k.equals(DryModel.ALL_DUNGEONS)) names.add(k.substring(2));
                for (String k : m.markKeys())
                    if (k.startsWith("D|") && !k.equals(DryModel.ALL_DUNGEONS)) names.add(k.substring(2));
                for (String name : names) out.add(row(m, DryModel.dungeonKey(name), name));
            }
            default -> lootRows(m, s.group(), out);
        }
        return out;
    }

    private static DryModel.LootGroup lootGroup(DryModel.Group group) {
        return DryModel.GROUPS.stream()
                .filter(g -> g.group() == group)
                .findFirst()
                .orElseThrow();
    }

    private static void lootRows(DryModel m, DryModel.Group group, List<Row> out) {
        for (String key : lootGroup(group).keys()) out.add(row(m, key, lootLabel(group, key)));
        if (group == DryModel.Group.TRANSCENDENCE) {
            TreeSet<String> extra = new TreeSet<>(m.counters().keySet());
            extra.addAll(m.markKeys());
            for (String key : extra)
                if (key.startsWith("L|dungeon|") && !key.endsWith("|*")) out.add(row(m, key, lootLabel(group, key)));
        }
    }

    private static String lootLabel(DryModel.Group group, String key) {
        String label = key.substring(key.lastIndexOf('|') + 1);
        return switch (group) {
            case TRANSCENDENCE -> label.equals("*") ? "All dungeons" : label;
            case TRINKETS -> "§" + Rarity.codeOf(label) + Rarity.displayOf(label);
            case SCROLLS -> Character.toUpperCase(label.charAt(0)) + label.substring(1);
            case MINING_ORBS, SLIME -> label.equals("Fated Tablet") ? "Unbounded Fate" : "Orb of " + label;
            default -> label;
        };
    }

    private static Row row(DryModel m, String key, String label) {
        return new Row(key, label, m.dry(key), m.drops(key), m.last(key));
    }

    /** The mark keys every row of a group has, for a reset (also the ones with no mark yet). */
    public static List<String> keys(DryModel m, Section s) {
        return rows(m, s).stream().map(Row::key).toList();
    }

    private static String tierLabel(int t) {
        return "§" + Theme.tierCode(Tier.of(t)) + "T" + t;
    }

    private static String rarityLabel(int t, String rarity) {
        return tierLabel(t) + " §" + Rarity.codeOf(rarity) + Rarity.displayOf(rarity);
    }

    /** The list's second line for a group: its longest dry row. */
    public static String summary(DryModel m, Section s) {
        Row best = null;
        for (Row r : rows(m, s)) if (best == null || r.dry() > best.dry()) best = r;
        if (best == null || best.dry() == 0) return "Nothing counted yet";
        return "Longest: " + strip(best.label()) + ", " + number(best.dry());
    }

    private static String strip(String s) {
        return s.replaceAll("§.", "");
    }

    /** {@code 1,234}. */
    public static String number(long n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    /** "never", "just now", "5 min ago", "3 h ago", "2 days ago". */
    public static String ago(long now, long last) {
        if (last <= 0) return "never";
        long s = Math.max(0, (now - last) / 1000);
        if (s < 60) return "just now";
        if (s < 5400) return s / 60 + " min ago";
        if (s < 172800) return s / 3600 + " h ago";
        return s / 86400 + " days ago";
    }

    private DryView() {}
}
