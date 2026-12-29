package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.domain.Ores;
import com.drtheory.companion.feature.map.markers.Marker;
import com.drtheory.companion.feature.map.markers.MarkerFilter;
import com.drtheory.companion.feature.map.obs.ores.api.OreVein;
import com.drtheory.companion.feature.map.obs.ponds.api.Pond;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The map screen's search: what can be found and in which order. Pure (no Minecraft types).
 * <ul>
 * <li>{@link #candidates}: everything of the viewed world that has a name: the markers (outposts, named elites,
 *     dungeons ... as {@link MarkerFilter} lets them show), the fish ponds (one entry per species caught there, the
 *     species being the name) and the ore veins (named "Iron ore vein"). Filtered-out groups are not offered, so a
 *     result is always something the map can show.</li>
 * <li>{@link #rank}: a candidate matches when its name contains the text (ignoring case). Order: name starts with the
 *     text, then a word of the name starts with it, then any other substring; within one tier the nearest to the
 *     reference point first (then by name, so the order is stable).</li>
 * </ul>
 */
public final class MapSearch {

    public static final int MAX_RESULTS = 8;

    /**
     * One thing the search can centre the map on. {@code kind}: "marker", "pond" or "ore"; {@code detail} the small grey
     * text next to the name; {@code underground}: only visible below the surface (an ore vein not near it), so picking it
     * switches the map to the caves layer.
     */
    public record Candidate(String kind, String name, String detail, double x, double z, boolean underground) {}

    public static List<Candidate> candidates(List<Marker> markers, List<Pond> ponds, List<OreVein> veins) {
        List<Candidate> out = new ArrayList<>();
        for (Marker m : markers) {
            if (!MarkerFilter.accepts(m)) continue;
            out.add(new Candidate(
                    "marker",
                    m.name(),
                    m.group().label + (m.tier() > 0 ? " T" + m.tier() : ""),
                    m.x() + 0.5,
                    m.z() + 0.5,
                    false));
        }
        for (Pond p : ponds) {
            String where = "Fish pond, peak " + p.peakFish();
            if (p.catchesBySpecies().isEmpty())
                out.add(new Candidate(
                        "pond", "Fish pond", "no catches yet, peak " + p.peakFish(), p.markerX(), p.markerZ(), false));
            for (Map.Entry<String, Integer> e : p.catchesBySpecies().entrySet())
                out.add(new Candidate(
                        "pond",
                        e.getKey() + " (fish pond)",
                        where + ", " + e.getValue() + " caught",
                        p.markerX(),
                        p.markerZ(),
                        false));
        }
        for (OreVein v : veins) {
            if (!MarkerFilter.acceptsOre(v.type())) continue;
            String detail = v.mined() ? "mined" : v.count() + " block" + (v.count() == 1 ? "" : "s");
            int[] b = v.box();
            detail += ", Y " + (b[2] == b[3] ? b[2] : b[2] + " to " + b[3]);
            out.add(new Candidate(
                    "ore", Ores.label(v.type()) + " ore vein", detail, v.centerX(), v.centerZ(), !v.nearSurface()));
        }
        return out;
    }

    /** 0 = name starts with the text, 1 = a word does, 2 = contains it, -1 = no match. {@code q} is lower case and trimmed. */
    static int tier(String name, String q) {
        String n = name.toLowerCase(Locale.ROOT);
        int at = n.indexOf(q);
        if (at < 0) return -1;
        if (at == 0) return 0;
        for (int i = n.indexOf(q); i >= 0; i = n.indexOf(q, i + 1)) {
            if (!Character.isLetterOrDigit(n.charAt(i - 1))) return 1;
        }
        return 2;
    }

    /** The best {@code max} matches for the text, nearest to ({@code refX}, {@code refZ}) first within a tier. */
    public static List<Candidate> rank(String text, List<Candidate> all, double refX, double refZ, int max) {
        String q = text == null ? "" : text.toLowerCase(Locale.ROOT).trim();
        if (q.isEmpty()) return List.of();
        record Scored(Candidate c, int tier, double dist) {}
        List<Scored> hits = new ArrayList<>();
        for (Candidate c : all) {
            int t = tier(c.name(), q);
            if (t >= 0) hits.add(new Scored(c, t, Math.hypot(c.x() - refX, c.z() - refZ)));
        }
        hits.sort(Comparator.comparingInt(Scored::tier)
                .thenComparingDouble(Scored::dist)
                .thenComparing(s -> s.c().name()));
        List<Candidate> out = new ArrayList<>();
        for (int i = 0; i < hits.size() && i < max; i++) out.add(hits.get(i).c());
        return out;
    }

    private MapSearch() {}
}
