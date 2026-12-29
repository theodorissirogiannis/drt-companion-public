package com.drtheory.companion.feature.map.region;

import com.drtheory.companion.core.io.BundledJson;
import com.drtheory.companion.feature.map.region.api.RegionRanges;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Names the owner retired or moved ({@code assets/drtcompanion/map/region_renames.json}): removed names leave the paint list and the
 * development view, renamed ones move there (chunks merge into the target), and some regions are declared per world. Keys are
 * {@link RegionRanges#key}. Pure apart from {@link #bundled}.
 */
public final class RegionRenames {

    private final Set<String> removed = new HashSet<>();
    private final Map<String, String[]> renamed = new HashMap<>(); // key -> {area, sub or null}
    private final Map<String, List<String>> regions = new HashMap<>();

    public static final RegionRenames NONE = new RegionRenames();
    private static volatile RegionRenames bundled;

    /** The bundled table (empty when the resource is missing or damaged). */
    public static RegionRenames bundled() {
        RegionRenames b = bundled;
        if (b == null) {
            b = BundledJson.read("/assets/drtcompanion/map/region_renames.json", RegionRenames::parse, NONE);
            bundled = b;
        }
        return b;
    }

    public static RegionRenames parse(String json) {
        RegionRenames r = new RegionRenames();
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        if (o.has("remove"))
            for (JsonElement e : o.getAsJsonArray("remove")) {
                String[] n = name(e.getAsJsonObject());
                r.removed.add(RegionRanges.key(n[0], n[1]));
            }
        if (o.has("rename"))
            for (JsonElement e : o.getAsJsonArray("rename")) {
                JsonObject j = e.getAsJsonObject();
                String[] f = name(j.getAsJsonObject("from"));
                r.renamed.put(RegionRanges.key(f[0], f[1]), name(j.getAsJsonObject("to")));
            }
        if (o.has("regions"))
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("regions").entrySet()) {
                List<String> l = new ArrayList<>();
                for (JsonElement a : e.getValue().getAsJsonArray()) l.add(a.getAsString());
                r.regions.put(e.getKey(), List.copyOf(l));
            }
        return r;
    }

    private static String[] name(JsonObject j) {
        return new String[] {
            j.get("area").getAsString(),
            j.has("subregion") && !j.get("subregion").isJsonNull()
                    ? j.get("subregion").getAsString()
                    : null
        };
    }

    /** What a name becomes: itself, its new {area, sub or null}, or null when it was removed. */
    public String[] map(String area, String sub) {
        if (area == null) return new String[] {null, sub};
        String key = RegionRanges.key(area, sub == null || sub.isBlank() ? null : sub);
        if (removed.contains(key)) return null;
        String[] to = renamed.get(key);
        return to != null ? to.clone() : new String[] {area, sub};
    }

    /** Whether a key is removed or renamed away. */
    public boolean retired(String key) {
        return removed.contains(key) || renamed.containsKey(key);
    }

    /** The regions declared for a world. */
    public List<String> regionsFor(String world) {
        return regions.getOrDefault(world, List.of());
    }

    /** The wiki names of a world with removed names dropped and renamed ones moved (tiers kept). */
    public Map<String, Map<String, Integer>> applyToWiki(Map<String, Map<String, Integer>> wiki) {
        Map<String, Map<String, Integer>> out = new LinkedHashMap<>();
        wiki.forEach((area, subs) -> {
            String[] a = map(area, null);
            if (a == null) return;
            Map<String, Integer> o = out.computeIfAbsent(a[0], k -> new LinkedHashMap<>());
            subs.forEach((s, t) -> {
                String[] m = map(area, s);
                if (m == null) return;
                if (m[1] == null) out.computeIfAbsent(m[0], k -> new LinkedHashMap<>());
                else out.computeIfAbsent(m[0], k -> new LinkedHashMap<>()).putIfAbsent(m[1], t);
            });
            if (o.isEmpty() && subs.isEmpty()) out.putIfAbsent(a[0], o);
        });
        return out;
    }

    /** {area, sub} pairs with removed names dropped and renamed ones moved. */
    public List<String[]> applyToPairs(List<String[]> pairs) {
        List<String[]> out = new ArrayList<>();
        for (String[] p : pairs) {
            String[] m = map(p[0], p.length > 1 ? p[1] : null);
            if (m != null) out.add(m);
        }
        return out;
    }
}
