package com.drtheory.companion.feature.map.markers;

import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.Failures;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The markers of each world: the generated markers.json ones (a database backup baseline, see scripts/map/gen_markers.py;
 * what is seen in game wins) plus the
 * wiki-derived ones (outposts, named-elite sightings). A wiki sighting replaces the website's spot for the same elite
 * (name compared ignoring case). Avalon City has no dungeons and no altars: the loader drops
 * them from that world whatever the file says ({@link #existsIn}). A dungeon marker's {@code bosses} array is kept in
 * {@link Marker#extra} under {@link Marker#BOSSES} (names joined by a newline; see {@link Marker#bosses}).
 * markers.json may be missing, empty or have empty groups: that yields no website
 * markers and the groups listed in its {@code pending} array stay greyed out in the filter panel. Pure (no Minecraft types).
 */
public final class MarkerSet {

    /** Marker sources: markers.json rows carry their own ("db-2026-10-23"; WEBSITE when they have none). */
    public static final String WEBSITE = "website", WIKI = "wiki", SIGHTING = "wiki sighting";

    private final Map<String, List<Marker>> byWorld;
    private final Set<String> pending;

    public MarkerSet(Map<String, List<Marker>> byWorld, Set<String> pending) {
        this.byWorld = byWorld;
        this.pending = pending;
    }

    public static MarkerSet empty() {
        return new MarkerSet(Collections.emptyMap(), Collections.emptySet());
    }

    /** The markers of a world (never null). */
    public List<Marker> of(String world) {
        List<Marker> l = byWorld.get(world);
        return l == null ? Collections.emptyList() : l;
    }

    /** Whether a group's data is still to come: a website group that is listed as pending and has no markers at all. */
    public boolean pending(MarkerGroup g) {
        if (!g.website || !pending.contains(g.id)) return false;
        for (List<Marker> l : byWorld.values()) for (Marker m : l) if (m.group() == g) return false;
        return true;
    }

    /** First marker whose name contains the text (ignoring case) in the world, or null; for map search. */
    public Marker find(String world, String text) {
        String t = text.toLowerCase(Locale.ROOT).trim();
        if (t.isEmpty()) return null;
        for (Marker m : of(world)) if (m.name().toLowerCase(Locale.ROOT).contains(t)) return m;
        return null;
    }

    // ------------------------------------------------------------------ building

    /**
     * Combines the website markers with the wiki's.
     * @param website   parsed markers.json (world → markers)
     * @param wiki      wiki-derived markers (world → outposts and elite sightings); their elites replace website ones
     * @param pending   groups markers.json lists as pending
     */
    public static MarkerSet merge(
            Map<String, List<Marker>> website, Map<String, List<Marker>> wiki, Set<String> pending) {
        Map<String, List<Marker>> out = new LinkedHashMap<>();
        Set<String> worlds = new LinkedHashSet<>(website.keySet());
        worlds.addAll(wiki.keySet());
        for (String w : worlds) {
            List<Marker> wk = wiki.getOrDefault(w, Collections.emptyList());
            Set<String> sighted = new LinkedHashSet<>();
            for (Marker m : wk)
                if (m.group() == MarkerGroup.NAMED_ELITES) sighted.add(m.name().toLowerCase(Locale.ROOT));
            List<Marker> l = new ArrayList<>();
            for (Marker m : website.getOrDefault(w, Collections.emptyList())) {
                if (m.group() == MarkerGroup.NAMED_ELITES
                        && sighted.contains(m.name().toLowerCase(Locale.ROOT))) continue;
                l.add(m);
            }
            l.addAll(wk);
            out.put(w, Collections.unmodifiableList(l));
        }
        return new MarkerSet(out, pending);
    }

    // ------------------------------------------------------------------ markers.json

    /** Result of {@link #parseWebsite}: the markers by world and the pending list. */
    public record Website(Map<String, List<Marker>> byWorld, Set<String> pending) {}

    /** Parses markers.json; a broken file, unknown groups and rows without coordinates are skipped, never thrown. */
    public static Website parseWebsite(Reader in) {
        Map<String, List<Marker>> out = new LinkedHashMap<>();
        Set<String> pending = new LinkedHashSet<>();
        try {
            JsonObject root = JsonParser.parseReader(in).getAsJsonObject();
            if (root.has("pending") && root.get("pending").isJsonArray())
                for (JsonElement e : root.getAsJsonArray("pending")) pending.add(e.getAsString());
            JsonObject worlds = root.has("worlds") && root.get("worlds").isJsonObject()
                    ? root.getAsJsonObject("worlds")
                    : new JsonObject();
            for (Map.Entry<String, JsonElement> w : worlds.entrySet()) {
                List<Marker> l = new ArrayList<>();
                if (w.getValue().isJsonArray())
                    for (JsonElement e : w.getValue().getAsJsonArray()) {
                        Marker m = parseMarker(e);
                        if (m != null && existsIn(w.getKey(), m.group())) l.add(m);
                    }
                out.put(w.getKey(), l);
            }
        } catch (Exception err) {
            Failures.skipped("MarkerSet.parseWebsite", err);
            // A missing or broken file means no website markers.
        }
        return new Website(out, pending);
    }

    /** Whether a marker group exists in a world: Avalon City has no dungeons and no altars. */
    public static boolean existsIn(String world, MarkerGroup g) {
        return !(MapWorld.AVALON.equals(world) && (g == MarkerGroup.DUNGEONS || g == MarkerGroup.ALTARS));
    }

    private static Marker parseMarker(JsonElement e) {
        try {
            JsonObject o = e.getAsJsonObject();
            MarkerGroup g = MarkerGroup.of(o.get("group").getAsString());
            if (g == null || !o.has("x") || !o.has("z")) return null;
            String src = str(o, "source") != null ? str(o, "source") : WEBSITE;
            Map<String, String> extra = new LinkedHashMap<>();
            if (o.has("extra") && o.get("extra").isJsonObject())
                for (Map.Entry<String, JsonElement> x :
                        o.getAsJsonObject("extra").entrySet())
                    extra.put(x.getKey(), x.getValue().getAsString());
            if (o.has("bosses") && o.get("bosses").isJsonArray()) {
                List<String> names = new ArrayList<>();
                for (JsonElement b : o.getAsJsonArray("bosses")) names.add(b.getAsString());
                if (!names.isEmpty()) extra.put(Marker.BOSSES, String.join("\n", names));
            }
            return new Marker(
                    g,
                    o.get("name").getAsString(),
                    o.has("tier") ? o.get("tier").getAsInt() : 0,
                    o.get("x").getAsInt(),
                    o.has("y") && !o.get("y").isJsonNull() ? o.get("y").getAsInt() : null,
                    o.get("z").getAsInt(),
                    str(o, "region"),
                    str(o, "subRegion"),
                    src,
                    extra);
        } catch (Exception ex) {
            return null;
        }
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
    }
}
