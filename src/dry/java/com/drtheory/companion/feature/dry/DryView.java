package com.drtheory.companion.feature.dry;

import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.dry.DryModel;
import com.drtheory.companion.feature.capture.DryElites;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/** What the Dry tab lists (pure): the four groups of rows, each row's label, its dry count, drops seen and the time of its last drop. */
public final class DryView {

    /** The row groups, in the order of the tab's list. */
    public enum Section {
        TIERS("Tiers", "Kills of each tier since your last gear drop of it", DryModel.Group.TIERS),
        RARITIES("Tier and rarity", "Kills of a tier since your last drop of that rarity", DryModel.Group.RARITIES),
        ELITES("Named elites", "Kills of an elite since one of its items dropped", DryModel.Group.ELITES),
        DUNGEONS(
                "Dungeons",
                "Mob kills in completed runs (one mythic roll each) since a mythic",
                DryModel.Group.DUNGEONS);
        private final String title, about;
        private final DryModel.Group group;

        Section(String title, String about, DryModel.Group group) {
            this.title = title;
            this.about = about;
            this.group = group;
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
    static final List<String> RARITIES = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC");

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
        }
        return out;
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
