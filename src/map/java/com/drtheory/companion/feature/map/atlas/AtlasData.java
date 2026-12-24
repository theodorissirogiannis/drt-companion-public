package com.drtheory.companion.feature.map.atlas;

import com.drtheory.companion.core.domain.world.MapWorld;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The loaded region data, immutable: the items of each layer (regions, sub-regions), split by map world, and the regions' bounds. The
 * coordinates are the overworld's, which Andalucia and Avalon City share (Avalon City is reached by a teleport inside the
 * same {@code minecraft:overworld}, to about (-1100, -3400), inside the region "Avalon"), so an item belongs to
 * {@link MapWorld#AVALON} when its label point lies inside the bounds of the region named "Avalon", else to
 * {@link MapWorld#ANDALUCIA}. Data baked from the development view names its world on every item and region (Andalucia, Avalon City or
 * Weferi Island), and that wins: a stray Avalon patch painted on Andalucia once stretched the Avalon box over Frozen North. Pure.
 */
public final class AtlasData {

    /** Used when the data has no region called Avalon. */
    static final AtlasRegion AVALON_FALLBACK = new AtlasRegion("Avalon", -2200, -3800, -900, -2500, -1550, -3150);

    private final Map<String, Map<AtlasLayer, List<AtlasItem>>> byWorld = new HashMap<>();
    private final Map<AtlasLayer, Integer> counts = new EnumMap<>(AtlasLayer.class);
    private final List<AtlasRegion> regions;
    private final AtlasRegion avalon;
    /** Per world, the named and the major regions, smallest area first, with the zone key of each (see {@link #zoneOf}). */
    private final Map<String, List<AtlasItem>> named = new HashMap<>(), major = new HashMap<>();

    private final Map<AtlasItem, String> zoneKeys = new IdentityHashMap<>();

    public AtlasData(Map<AtlasLayer, List<AtlasItem>> items, List<AtlasRegion> regions) {
        this.regions = List.copyOf(regions);
        AtlasRegion av = AVALON_FALLBACK;
        for (AtlasRegion r : regions)
            if ("avalon".equalsIgnoreCase(r.name()) && (r.world() == null || MapWorld.AVALON.equals(r.world()))) av = r;
        this.avalon = av;
        for (String w : new String[] {MapWorld.ANDALUCIA, MapWorld.AVALON, MapWorld.WEFERI}) {
            Map<AtlasLayer, List<AtlasItem>> m = new EnumMap<>(AtlasLayer.class);
            for (AtlasLayer l : AtlasLayer.values()) m.put(l, new ArrayList<>());
            byWorld.put(w, m);
        }
        for (AtlasLayer l : AtlasLayer.values()) {
            List<AtlasItem> all = items.getOrDefault(l, List.of());
            counts.put(l, all.size());
            for (AtlasItem it : all) byWorld.get(worldOf(it)).get(l).add(it);
        }
        for (String w : byWorld.keySet()) {
            for (AtlasLayer l : new AtlasLayer[] {AtlasLayer.NAMED, AtlasLayer.MAJOR}) {
                List<AtlasItem> sorted = new ArrayList<>(byWorld.get(w).get(l));
                sorted.sort(Comparator.comparingDouble(AtlasItem::area));
                // the polygons of one split sub-region are one zone: they share the key of the first (smallest) of them
                Map<String, String> keyOfName = new HashMap<>();
                for (int i = 0; i < sorted.size(); i++) {
                    AtlasItem it = sorted.get(i);
                    zoneKeys.put(
                            it,
                            keyOfName.computeIfAbsent(
                                    it.name(), n -> (l == AtlasLayer.NAMED ? "n" : "m") + zoneKeys.size() + ":" + n));
                }
                (l == AtlasLayer.NAMED ? named : major).put(w, sorted);
            }
        }
    }

    /**
     * The zone an item at (x, z) belongs to, for grouping icons (never for region lookup): the smallest named region that
     * contains the point ({@code "n<i>:<name>"}), else the smallest major region ({@code "m<i>:<name>"}), else {@code "-"}.
     * Items are only ever in the same zone as others with the same key.
     */
    public String zoneOf(String world, double x, double z) {
        String k = zoneIn(named.get(world), x, z);
        if (k == null) k = zoneIn(major.get(world), x, z);
        return k == null ? NO_ZONE : k;
    }

    /** The name of the region (the "major" layer) that contains the point in a world, or null: which region an x / z is in. */
    public String regionAt(String world, double x, double z) {
        for (AtlasItem it : items(world, AtlasLayer.MAJOR)) {
            if (it.hasShape()
                    && x >= it.minX()
                    && x <= it.maxX()
                    && z >= it.minZ()
                    && z <= it.maxZ()
                    && AtlasGeom.contains(it.px(), it.pz(), x, z)) return it.name();
        }
        return null;
    }

    /** The name of the smallest sub-region outline (not a region-only leftover) that holds the point in a world, or null. */
    public String subRegionAt(String world, double x, double z) {
        AtlasItem it = namedAt(world, x, z, false);
        return it == null ? null : it.name();
    }

    /**
     * The smallest sub-region outline that holds the point, or null; {@code withLeftovers} also takes a region-only leftover outline
     * (which carries the region's name and alignment), for when no sub-region holds the point.
     */
    public AtlasItem namedAt(String world, double x, double z, boolean withLeftovers) {
        List<AtlasItem> sorted = named.get(world);
        if (sorted == null) return null;
        for (AtlasItem it : sorted) {
            if ((withLeftovers || !it.regionOnly())
                    && it.hasShape()
                    && x >= it.minX()
                    && x <= it.maxX()
                    && z >= it.minZ()
                    && z <= it.maxZ()
                    && AtlasGeom.contains(it.px(), it.pz(), x, z)) return it;
        }
        return null;
    }

    /** The zone key of items outside every region (and of every item when no atlas is loaded: "" is used there). */
    public static final String NO_ZONE = "-";

    private String zoneIn(List<AtlasItem> sorted, double x, double z) {
        if (sorted == null) return null;
        for (AtlasItem it : sorted) {
            if (it.hasShape()
                    && x >= it.minX()
                    && x <= it.maxX()
                    && z >= it.minZ()
                    && z <= it.maxZ()
                    && AtlasGeom.contains(it.px(), it.pz(), x, z)) return zoneKeys.get(it);
        }
        return null;
    }

    /** The region name of a zone key ({@link #zoneOf}); empty for no zone. */
    public static String zoneName(String key) {
        int i = key == null ? -1 : key.indexOf(':');
        return i < 0 ? "" : key.substring(i + 1);
    }

    /** The map world an item belongs to. */
    public String worldOf(AtlasItem it) {
        if (it.world() != null && byWorld.containsKey(it.world())) return it.world();
        return it.x() >= avalon.minX() && it.x() <= avalon.maxX() && it.z() >= avalon.minZ() && it.z() <= avalon.maxZ()
                ? MapWorld.AVALON
                : MapWorld.ANDALUCIA;
    }

    /** The layer's items in a map world (empty for a world the atlas does not cover). */
    public List<AtlasItem> items(String world, AtlasLayer layer) {
        Map<AtlasLayer, List<AtlasItem>> m = byWorld.get(world);
        return m == null ? List.of() : m.get(layer);
    }

    /** The layer's item count over all worlds (what the Layers panel shows). */
    public int count(AtlasLayer layer) {
        return counts.getOrDefault(layer, 0);
    }

    /** The major regions that lie in a world (for the Region drop-down). */
    public List<AtlasRegion> regions(String world) {
        List<AtlasRegion> out = new ArrayList<>();
        for (AtlasRegion r : regions) {
            if (r.world() != null) {
                if (r.world().equals(world)) out.add(r);
                continue;
            }
            boolean av = "avalon".equalsIgnoreCase(r.name());
            if (av == MapWorld.AVALON.equals(world) && (av || MapWorld.ANDALUCIA.equals(world))) out.add(r);
        }
        return out;
    }

    /** The item of a layer in a world with that name nearest to (x, z), or null. */
    public AtlasItem find(String world, AtlasLayer layer, String name, double x, double z) {
        AtlasItem best = null;
        double bd = Double.MAX_VALUE;
        for (AtlasItem it : items(world, layer)) {
            if (!it.name().equals(name)) continue;
            double d = Math.hypot(it.x() - x, it.z() - z);
            if (d < bd) {
                bd = d;
                best = it;
            }
        }
        return best;
    }
}
