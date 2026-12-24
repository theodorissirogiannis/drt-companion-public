package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.io.BundledJson;
import com.drtheory.companion.core.io.Failures;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The Andalucia map presets: named areas (a cave system, a ruin, a forest) from the bundled {@code assets/drtcompanion/map/presets.json}. A preset
 * has one or more {@link Area}s, each a polygon on one layer (Ibnir Ruins has two bands, each with its own outline). The map shows only the part
 * inside the active area's polygon and locks the layer ({@link #locked}). A broken preset or area is skipped, never an error; an area whose polygon
 * is missing or null (a band the owner has yet to send) is skipped too, so it can be added to the file later without code. Pure (no Minecraft types).
 */
public final class MapPresets {

    /** One outline on one layer. Polygon in world block coordinates, closed implicitly; the arrays are never modified. */
    public static final class Area {
        private final String layer;
        private final double[] xs, zs;
        private final int minX, minZ, maxX, maxZ;

        public Area(String layer, double[] xs, double[] zs) {
            this.layer = layer;
            this.xs = xs.clone();
            this.zs = zs.clone();
            double x0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
            for (int i = 0; i < xs.length; i++) {
                x0 = Math.min(x0, xs[i]);
                x1 = Math.max(x1, xs[i]);
                z0 = Math.min(z0, zs[i]);
                z1 = Math.max(z1, zs[i]);
            }
            minX = (int) Math.floor(x0);
            minZ = (int) Math.floor(z0);
            maxX = (int) Math.ceil(x1);
            maxZ = (int) Math.ceil(z1);
        }

        public String layer() {
            return layer;
        }

        public int size() {
            return xs.length;
        }

        public double x(int i) {
            return xs[i];
        }

        public double z(int i) {
            return zs[i];
        }

        public int minX() {
            return minX;
        }

        public int minZ() {
            return minZ;
        }

        public int maxX() {
            return maxX;
        }

        public int maxZ() {
            return maxZ;
        }

        /** Even-odd point in polygon (a concave outline is fine). */
        public boolean contains(double x, double z) {
            if (x < minX || x > maxX || z < minZ || z > maxZ) return false;
            boolean in = false;
            for (int i = 0, j = xs.length - 1; i < xs.length; j = i++) {
                if ((zs[i] > z) != (zs[j] > z) && x < (xs[j] - xs[i]) * (z - zs[i]) / (zs[j] - zs[i]) + xs[i]) in = !in;
            }
            return in;
        }
    }

    /** A preset: its areas in the order of the file (the first is the one it opens on). */
    public record Preset(String id, String name, List<Area> areas) {
        public Area first() {
            return areas.get(0);
        }

        /** The box around every area: {minX, minZ, maxX, maxZ}. */
        public int[] bbox() {
            int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            for (Area a : areas) {
                b[0] = Math.min(b[0], a.minX());
                b[1] = Math.min(b[1], a.minZ());
                b[2] = Math.max(b[2], a.maxX());
                b[3] = Math.max(b[3], a.maxZ());
            }
            return b;
        }

        /**
         * The views the band arrows walk through, bottom to top. A preset with two band areas (Ibnir Ruins) has three: the lower band alone, BOTH
         * merged (the default) and the upper band alone; any other preset has one view per area (the arrows have nowhere to go with a single one).
         */
        public List<View> views() {
            List<Area> bands = new ArrayList<>();
            for (Area a : areas) if (MapLayers.isBand(a.layer())) bands.add(a);
            bands.sort(Comparator.comparingInt(a -> MapLayers.bandNumber(a.layer())));
            List<View> out = new ArrayList<>();
            if (bands.size() == 2) {
                out.add(new View(List.of(bands.get(0))));
                out.add(new View(List.of(bands.get(0), bands.get(1))));
                out.add(new View(List.of(bands.get(1))));
            } else {
                for (Area a : areas) out.add(new View(List.of(a)));
            }
            return out;
        }

        /** The view a preset opens on: both bands merged when it has two, else its first area. */
        public View defaultView() {
            List<View> v = views();
            if (v.size() == 3 && areas.size() == 2) return v.get(1);
            for (View x : v) if (x.areas().size() == 1 && x.areas().get(0) == first()) return x;
            return v.get(0);
        }

        /** The view after a band arrow press (up = {@code dir > 0}); null at the end of the walk. */
        public View step(View current, int dir) {
            List<View> v = views();
            int i = v.indexOf(current);
            if (i < 0) return null;
            int n = i + (dir > 0 ? 1 : -1);
            return n < 0 || n >= v.size() ? null : v.get(n);
        }
    }

    /**
     * What the map draws for a preset: one area, or two band areas merged, listed bottom to top. Each area is drawn from its own band's tiles inside its
     * own outline; where the outlines overlap the upper band is drawn on top (the upper band is the view from the higher ceiling, the one a player
     * sees first when looking down on the place).
     */
    public record View(List<Area> areas) {
        public Area top() {
            return areas.get(areas.size() - 1);
        }

        public Area bottom() {
            return areas.get(0);
        }

        public boolean merged() {
            return areas.size() > 1;
        }

        public boolean contains(double x, double z) {
            for (Area a : areas) if (a.contains(x, z)) return true;
            return false;
        }

        /** The layer name that wins at a point: the top area's if its outline holds the point, else the one below's; null outside both. */
        public String layerAt(double x, double z) {
            for (int i = areas.size() - 1; i >= 0; i--)
                if (areas.get(i).contains(x, z)) return areas.get(i).layer();
            return null;
        }

        /** "Y 64–79", or "Y 48–79 (both)" for two merged bands, else the layer's label. */
        public String label() {
            if (!merged()) return MapLayers.label(top().layer());
            Integer lo = MapLayers.bandNumber(bottom().layer()), hi = MapLayers.bandNumber(top().layer());
            return lo == null || hi == null
                    ? MapLayers.label(top().layer())
                    : "Y " + MapLayers.bandMinY(lo) + "–" + MapLayers.bandMaxY(hi) + " (both)";
        }
    }

    /** The layer controls a preset can lock. */
    public enum Control {
        AUTO,
        SURFACE,
        CAVES,
        BAND_STEP
    }

    /**
     * The layer lock: while a preset is shown ({@code active} not null) Surface / Caves / Auto are disabled, and the band arrows only when the preset
     * has no second band to step to. No preset: nothing is locked.
     */
    public static boolean locked(Preset active, Control c) {
        if (active == null) return false;
        return c != Control.BAND_STEP
                || bandAreas(active) < 2; // the arrows work only when the preset has more than one view
    }

    private static int bandAreas(Preset p) {
        return p.views().size();
    }

    // ------------------------------------------------------------------ loading

    public record Table(String world, List<Preset> presets) {
        public static final Table EMPTY = new Table(MapWorld.ANDALUCIA, List.of());

        public Preset find(String id) {
            for (Preset p : presets) if (p.id().equals(id)) return p;
            return null;
        }
    }

    private static volatile Table bundled;

    /** The bundled table (read once). */
    public static Table bundled() {
        Table t = bundled;
        if (t == null) {
            t = BundledJson.read("/assets/drtcompanion/map/presets.json", MapPresets::parse, Table.EMPTY);
            bundled = t;
        }
        return t;
    }

    /** The presets of a world: the bundled ones for Andalucia, none elsewhere. */
    public static List<Preset> of(String world) {
        Table t = bundled();
        return t.world().equals(world) ? t.presets() : List.of();
    }

    public static Table parse(String json) {
        String world = MapWorld.ANDALUCIA;
        List<Preset> out = new ArrayList<>();
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            if (o.has("world") && o.get("world").isJsonPrimitive())
                world = o.get("world").getAsString();
            if (o.has("presets"))
                for (JsonElement e : o.getAsJsonArray("presets")) {
                    try {
                        Preset p = preset(e.getAsJsonObject());
                        if (p != null) out.add(p);
                    } catch (RuntimeException err) {
                        Failures.skipped("MapPresets.parse", err);
                        // a broken preset is skipped
                    }
                }
        } catch (RuntimeException err) {
            Failures.skipped("MapPresets.parse#2", err);
            // an unreadable file: no presets
        }
        return new Table(world, List.copyOf(out));
    }

    private static Preset preset(JsonObject o) {
        String id = o.get("id").getAsString(), name = o.get("name").getAsString();
        List<Area> areas = new ArrayList<>();
        if (o.has("areas"))
            for (JsonElement e : o.getAsJsonArray("areas")) {
                try {
                    Area a = area(e.getAsJsonObject());
                    if (a != null) areas.add(a);
                } catch (RuntimeException err) {
                    Failures.skipped("MapPresets.preset", err);
                    // a broken area is skipped
                }
            }
        return areas.isEmpty() ? null : new Preset(id, name, List.copyOf(areas));
    }

    private static Area area(JsonObject o) {
        if (!o.has("polygon") || !o.get("polygon").isJsonArray()) return null; // a band still to be located
        String layer = o.get("layer").getAsString();
        if (!MapLayers.SURFACE.equals(layer) && !MapLayers.CAVE.equals(layer) && !MapLayers.isBand(layer)) return null;
        JsonArray poly = o.getAsJsonArray("polygon");
        if (poly.size() < 3) return null;
        double[] xs = new double[poly.size()], zs = new double[poly.size()];
        for (int i = 0; i < xs.length; i++) {
            JsonArray p = poly.get(i).getAsJsonArray();
            xs[i] = p.get(0).getAsDouble();
            zs[i] = p.get(1).getAsDouble();
        }
        return new Area(layer, xs, zs);
    }

    private MapPresets() {}
}
