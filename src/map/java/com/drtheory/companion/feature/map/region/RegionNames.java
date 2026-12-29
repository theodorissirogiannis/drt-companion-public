package com.drtheory.companion.feature.map.region;

import com.drtheory.companion.core.domain.Aliases;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * The paint tool's list of areas and their sub-regions: the wiki's names for the world merged with every name seen in
 * the world's region samples or already painted, deduplicated ignoring case, sorted by name. Pure.
 */
public final class RegionNames {

    /** The region-tab spelling of a wiki area name ("Plains of Cyrene" is "Cyrene"), so painted chunks compare equal to samples. */
    public static String tabArea(String wikiArea) {
        return Aliases.regionTabName(wikiArea);
    }

    /**
     * The wiki's areas that belong to a world: Avalon City has the one area "Avalon" (its sub-regions are the districts, mines and
     * quarters of the city), every other world has all the areas but that one. A world the wiki knows nothing of gets none, so its
     * list holds only the names seen in its region samples.
     *
     * @param all wiki area name -> (sub-region -> tier)
     */
    public static Map<String, Map<String, Integer>> wikiFor(String world, Map<String, Map<String, Integer>> all) {
        Map<String, Map<String, Integer>> out = new LinkedHashMap<>();
        boolean avalon = "avalon-city".equals(world), andalucia = "andalucia".equals(world);
        if (!avalon && !andalucia) return out;
        all.forEach((area, subs) -> {
            if ("avalon".equalsIgnoreCase(area.trim()) == avalon) out.put(tabArea(area), subs);
        });
        return out;
    }

    /** One list row: an area header ({@code sub} null) or one of its sub-regions; {@code tier} 0 = unknown. */
    public record Row(String area, String sub, int tier) {}

    /**
     * @param wiki   area -> (sub-region -> tier), may be empty
     * @param seen   {area, sub-region or null} pairs from samples and painted chunks
     */
    /** The built-in "Dungeon" region of the paint list, like DR's "Conquest": one sub-region per dungeon, as the region tab spells them, with its tier. */
    public static final String DUNGEON_AREA = "Dungeon";

    private static final String[] DUNGEONS = {
        "The Bandit Trove",
        "The Conjurer's Chapel",
        "Varenglade",
        "The Infernal Abyss",
        "Towers of the Crystalline Void"
    };

    /** {@code wiki} plus the "Dungeon" region and its five dungeons (tiers 1-5); a "Dungeon" area already there keeps its own sub-regions. */
    public static Map<String, Map<String, Integer>> withDungeons(Map<String, Map<String, Integer>> wiki) {
        Map<String, Map<String, Integer>> out = new LinkedHashMap<>(wiki);
        Map<String, Integer> subs = new LinkedHashMap<>(out.getOrDefault(DUNGEON_AREA, Map.of()));
        for (int i = 0; i < DUNGEONS.length; i++) subs.putIfAbsent(DUNGEONS[i], i + 1);
        out.put(DUNGEON_AREA, subs);
        return out;
    }

    public static List<Row> rows(Map<String, Map<String, Integer>> wiki, Collection<String[]> seen) {
        // lower-case area -> {display name, sub-regions (lower-case -> display, tier)}
        Map<String, String> areaName = new TreeMap<>();
        Map<String, Map<String, String>> subName = new TreeMap<>();
        Map<String, Integer> tiers = new LinkedHashMap<>();
        wiki.forEach((a, subs) -> {
            add(areaName, subName, a, null);
            subs.forEach((s, t) -> {
                add(areaName, subName, a, s);
                tiers.put(a.toLowerCase(Locale.ROOT) + "|" + s.toLowerCase(Locale.ROOT), t);
            });
        });
        for (String[] p : seen) add(areaName, subName, p[0], p.length > 1 ? p[1] : null);
        List<Row> out = new ArrayList<>();
        areaName.forEach((ak, an) -> {
            out.add(new Row(an, null, 0));
            for (Map.Entry<String, String> s :
                    subName.getOrDefault(ak, Map.of()).entrySet())
                out.add(new Row(an, s.getValue(), tiers.getOrDefault(ak + "|" + s.getKey(), 0)));
        });
        return out;
    }

    private static void add(
            Map<String, String> areaName, Map<String, Map<String, String>> subName, String area, String sub) {
        if (area == null || area.isBlank()) return;
        String ak = area.trim().toLowerCase(Locale.ROOT);
        areaName.putIfAbsent(ak, area.trim());
        if (sub != null && !sub.isBlank())
            subName.computeIfAbsent(ak, k -> new TreeMap<>())
                    .putIfAbsent(sub.trim().toLowerCase(Locale.ROOT), sub.trim());
    }

    /** Rows matching a filter (case-insensitive substring): an area shows with all its sub-regions when its own name matches, else with the matching ones only. */
    public static List<Row> filter(List<Row> rows, String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return rows;
        List<Row> out = new ArrayList<>();
        int i = 0;
        while (i < rows.size()) {
            int j = i + 1;
            while (j < rows.size() && rows.get(j).sub() != null) j++;
            boolean areaHit = rows.get(i).area().toLowerCase(Locale.ROOT).contains(q);
            List<Row> group = new ArrayList<>();
            for (int k = i + 1; k < j; k++)
                if (areaHit || rows.get(k).sub().toLowerCase(Locale.ROOT).contains(q)) group.add(rows.get(k));
            if (areaHit || !group.isEmpty()) {
                out.add(rows.get(i));
                out.addAll(group);
            }
            i = j;
        }
        return out;
    }

    private RegionNames() {}
}
