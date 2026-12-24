package com.drtheory.companion.feature.map.markers;

import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Markers the mod already knows from its wiki data: every region's outposts, and every named elite with a sighting
 * (its median spawn place; the database's spots live in markers.json). The region "Avalon" belongs to Avalon City, every other region to Andalucia (the same
 * split the website generator uses). Takes the wiki's records, not the wiki itself, so it is testable without the game.
 */
public final class WikiMarkers {

    private static final String AVALON_REGION = "Avalon";

    /** The conquest entrances on Andalucia name, x, z. Each conquest has its own map under Conquest ▾. */
    private static final Object[][] CONQUESTS = {{"Cyrennica Sewers", 432, 417}, {"Frostspire Peak", -564, -836}};

    public static String worldOfRegion(String region) {
        return AVALON_REGION.equalsIgnoreCase(region == null ? "" : region.trim())
                ? MapWorld.AVALON
                : MapWorld.ANDALUCIA;
    }

    public static Map<String, List<Marker>> build(List<WorldCatalog.Region> regions, List<WorldCatalog.Elite> elites) {
        Map<String, List<Marker>> out = new LinkedHashMap<>();
        out.put(MapWorld.ANDALUCIA, new ArrayList<>());
        out.put(MapWorld.AVALON, new ArrayList<>());
        for (WorldCatalog.Region r : regions) {
            String region = r.place().name();
            for (WorldCatalog.Outpost o : r.outposts()) {
                WorldCatalog.Place p = o.place();
                Map<String, String> extra = new LinkedHashMap<>();
                if (o.size() != null && !o.size().isEmpty()) extra.put("Size", o.size());
                if (!o.tablets().isEmpty()) extra.put("Tablets", String.join(", ", o.tablets()));
                out.get(worldOfRegion(region))
                        .add(new Marker(
                                MarkerGroup.OUTPOSTS,
                                p.name(),
                                p.tier(),
                                p.x(),
                                p.y(),
                                p.z(),
                                region,
                                blankToNull(o.subregion()),
                                MarkerSet.WIKI,
                                extra));
            }
        }
        for (WorldCatalog.Elite e : elites) {
            WorldCatalog.Place p = e.place();
            // A database spot is already in markers.json (with its own source); the wiki only adds what was seen. A
            // dungeon
            // boss is not a world marker (it is listed in its dungeon's tooltip).
            if (p == null || !WorldCatalog.SEEN.equals(e.source())) continue;
            Map<String, String> extra = new LinkedHashMap<>();
            if (e.sightings() > 0) extra.put("Sightings", Integer.toString(e.sightings()));
            out.get(worldOfRegion(e.region()))
                    .add(new Marker(
                            MarkerGroup.NAMED_ELITES,
                            e.name(),
                            e.tier(),
                            p.x(),
                            p.y(),
                            p.z(),
                            e.region(),
                            e.subregion(),
                            MarkerSet.SIGHTING,
                            extra));
        }
        return out;
    }

    /** {@code markers} (world -> list, as {@link #build} returns) plus the conquest entrances on Andalucia. */
    public static Map<String, List<Marker>> withConquests(Map<String, List<Marker>> markers) {
        Map<String, List<Marker>> out = new LinkedHashMap<>();
        markers.forEach((w, l) -> out.put(w, new ArrayList<>(l)));
        List<Marker> a = out.computeIfAbsent(MapWorld.ANDALUCIA, k -> new ArrayList<>());
        for (Object[] c : CONQUESTS)
            a.add(new Marker(
                    MarkerGroup.CONQUESTS,
                    (String) c[0],
                    0,
                    (Integer) c[1],
                    null,
                    (Integer) c[2],
                    null,
                    null,
                    MarkerSet.WIKI,
                    Map.of("Map", "Conquest ▾ " + c[0])));
        return out;
    }

    private static String blankToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    private WikiMarkers() {}
}
