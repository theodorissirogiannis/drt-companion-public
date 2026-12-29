package com.drtheory.companion.core.stats;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The eight groups of the Statistics screen and the drop tables that fill them. Every table of the bundled base data belongs to one group
 * ({@link #of}); T8 (parchments) is split by its {@code source} field. Pure.
 */
public enum StatsGroups {
    MOBS("Mobs", "Gear, artifacts, keys, gems and parchments from normal and elite mobs"),
    NAMED_ELITES("Named elites", "What the named elites drop"),
    TABLETS("Tablets", "Tablets dropped inside their outpost areas"),
    SLIMES("Slimes", "Loot slimes"),
    REALMBINDERS("Realmbinders", "Realmbinder spawns and drops"),
    DUNGEONS("Dungeons", "Dungeon drops"),
    TITANS("Titans", "Titan drops"),
    MINING("Mining", "Ore, gems and parchments from mining"),
    FISHING("Fishing", "Catches, treasure and parchments from fishing"),
    CHESTS("Chests", "What normal, elite and food chests hold"),
    TREASURE_SCROLLS("Treasure Scrolls", "Treasure scrolls by source"),
    TRINKETS("Trinkets", "Headhunter purchases and merchant exchanges");

    private final String title;
    private final String about;

    StatsGroups(String title, String about) {
        this.title = title;
        this.about = about;
    }

    /** The group's name in the list. */
    public String title() {
        return title;
    }

    /** One line saying what the group holds. */
    public String about() {
        return about;
    }

    /** The group of a row: its table (and, for T8, its {@code source}); an unknown table lands in {@link #MOBS}. */
    public static StatsGroups of(String table, Map<String, String> fields) {
        return switch (table) {
            case "T5" -> NAMED_ELITES;
            case "T9" -> TABLETS;
            case "T3" -> SLIMES;
            case "T4" -> REALMBINDERS;
            case "T10" -> TITANS;
            case "T11", "T15" -> DUNGEONS;
            case "T12" -> MINING;
            case "T13" -> FISHING;
            case "T14" -> CHESTS;
            case "T8" -> TREASURE_SCROLLS;
            case "T16" -> TRINKETS;
            default -> MOBS;
        };
    }

    /** The rows of {@link StatsView#rows} by group, each group's rows in table and key order; every group is present. */
    public static Map<StatsGroups, List<StatsView.Row>> group(Map<String, List<StatsView.Row>> byTable) {
        Map<StatsGroups, List<StatsView.Row>> out = new EnumMap<>(StatsGroups.class);
        for (StatsGroups g : values()) out.put(g, new ArrayList<>());
        for (List<StatsView.Row> rows : byTable.values())
            for (StatsView.Row r : rows) {
                if (r.table().equals("T15")
                        || (r.table().equals("T12")
                                && "gem_find_amount".equals(r.fields().get("kind")))) continue;
                out.get(of(r.table(), r.fields())).add(r);
            }
        return out;
    }
}
