package com.drtheory.companion.feature.map.atlas;

import com.drtheory.companion.core.io.Failures;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Parses the bundled region data ({@code assets/drtcompanion/map/subregions.json}, written by scripts/map/gen_subregions.py):
 * {@code regions[]} ({name, x, z, box, polys}), {@code subregions[]} ({name, region, alignment, tiers, x, z, box, outpost, banner, polys, and
 * {@code kind: "landmark"} for a landmark, which the Sub-regions view draws dashed and unfilled})
 * and {@code areas[]} (region-only leftover outlines {region, alignment, tiers, polys}). A polygon is a list of {@code [x, z]}. A broken
 * entry is skipped, never an error. Pure.
 */
public final class AtlasParser {

    public static AtlasData parse(String json) {
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        Map<AtlasLayer, List<AtlasItem>> items = new EnumMap<>(AtlasLayer.class);
        List<AtlasItem> major = new ArrayList<>(), named = new ArrayList<>();
        List<AtlasRegion> regions = new ArrayList<>();
        for (JsonObject r : objects(o, "regions")) {
            try {
                String name = r.get("name").getAsString();
                double x = r.get("x").getAsDouble(), z = r.get("z").getAsDouble();
                JsonArray box = r.getAsJsonArray("box");
                regions.add(new AtlasRegion(
                        name,
                        box.get(0).getAsDouble(),
                        box.get(2).getAsDouble(),
                        box.get(1).getAsDouble(),
                        box.get(3).getAsDouble(),
                        x,
                        z,
                        str(r, "world", null)));
                boolean first = true;
                for (double[][] p : polys(r)) {
                    major.add(item(
                            AtlasLayer.MAJOR,
                            name,
                            name,
                            x,
                            z,
                            0,
                            null,
                            "",
                            null,
                            null,
                            p,
                            first,
                            false,
                            false,
                            null,
                            str(r, "world", null)));
                    first = false;
                }
            } catch (RuntimeException err) {
                Failures.skipped("AtlasParser.parse", err);
                // skip the entry
            }
        }
        for (JsonObject s : objects(o, "subregions")) {
            try {
                String name = s.get("name").getAsString();
                String tiers = str(s, "tiers", "");
                double x = s.get("x").getAsDouble(), z = s.get("z").getAsDouble();
                double[] banner = null;
                if (s.has("banner") && s.get("banner").isJsonArray()) {
                    JsonArray b = s.getAsJsonArray("banner");
                    banner = new double[] {b.get(0).getAsDouble(), b.get(1).getAsDouble()};
                }
                List<double[][]> polys = polys(s);
                int main = 0;
                double best = -1;
                for (int i = 0; i < polys.size(); i++) {
                    double a = AtlasGeom.area(polys.get(i)[0], polys.get(i)[1]);
                    if (a > best) {
                        best = a;
                        main = i;
                    }
                }
                for (int i = 0; i < polys.size(); i++) {
                    named.add(item(
                            AtlasLayer.NAMED,
                            name,
                            str(s, "region", ""),
                            x,
                            z,
                            SubRegions.highestTier(tiers),
                            str(s, "alignment", null),
                            tiers,
                            str(s, "outpost", null),
                            banner,
                            polys.get(i),
                            i == main,
                            false,
                            "landmark".equals(str(s, "kind", null)),
                            str(s, "layer", null),
                            str(s, "world", null)));
                }
            } catch (RuntimeException err) {
                Failures.skipped("AtlasParser.parse#2", err);
                // skip the entry
            }
        }
        for (JsonObject a : objects(o, "areas")) {
            try {
                String region = a.get("region").getAsString(), tiers = str(a, "tiers", "");
                boolean first = true;
                for (double[][] p : polys(a)) {
                    named.add(item(
                            AtlasLayer.NAMED,
                            region,
                            region,
                            0,
                            0,
                            SubRegions.highestTier(tiers),
                            str(a, "alignment", null),
                            tiers,
                            null,
                            null,
                            p,
                            first,
                            true,
                            false,
                            null,
                            str(a, "world", null)));
                    first = false;
                }
            } catch (RuntimeException err) {
                Failures.skipped("AtlasParser.parse#3", err);
                // skip the entry
            }
        }
        items.put(AtlasLayer.MAJOR, List.copyOf(major));
        items.put(AtlasLayer.NAMED, List.copyOf(named));
        return new AtlasData(items, regions);
    }

    /** One polygon as an item; a zero label point (a region-only outline) becomes the middle of the polygon's box. */
    private static AtlasItem item(
            AtlasLayer layer,
            String name,
            String region,
            double x,
            double z,
            int tier,
            String alignment,
            String tiers,
            String outpost,
            double[] banner,
            double[][] poly,
            boolean primary,
            boolean regionOnly,
            boolean landmark,
            String mapLayer,
            String world) {
        double[] px = poly[0], pz = poly[1];
        double minX = px[0], maxX = px[0], minZ = pz[0], maxZ = pz[0];
        for (int i = 1; i < px.length; i++) {
            minX = Math.min(minX, px[i]);
            maxX = Math.max(maxX, px[i]);
            minZ = Math.min(minZ, pz[i]);
            maxZ = Math.max(maxZ, pz[i]);
        }
        if (regionOnly || !primary && layer == AtlasLayer.NAMED) {
            x = (minX + maxX) / 2;
            z = (minZ + maxZ) / 2;
        }
        return new AtlasItem(
                layer,
                name,
                region,
                x,
                z,
                tier,
                alignment,
                tiers,
                outpost,
                banner,
                px,
                pz,
                minX,
                minZ,
                maxX,
                maxZ,
                AtlasGeom.area(px, pz),
                primary,
                regionOnly,
                landmark,
                mapLayer,
                world);
    }

    private static List<double[][]> polys(JsonObject o) {
        List<double[][]> out = new ArrayList<>();
        for (JsonElement pe : o.getAsJsonArray("polys")) {
            JsonArray pts = pe.getAsJsonArray();
            if (pts.size() < 3) continue;
            double[] xs = new double[pts.size()], zs = new double[pts.size()];
            for (int i = 0; i < xs.length; i++) {
                xs[i] = pts.get(i).getAsJsonArray().get(0).getAsDouble();
                zs[i] = pts.get(i).getAsJsonArray().get(1).getAsDouble();
            }
            out.add(new double[][] {xs, zs});
        }
        if (out.isEmpty()) throw new IllegalArgumentException("no polygon");
        return out;
    }

    private static List<JsonObject> objects(JsonObject o, String key) {
        List<JsonObject> out = new ArrayList<>();
        if (o.has(key) && o.get(key).isJsonArray()) {
            for (JsonElement e : o.getAsJsonArray(key)) if (e.isJsonObject()) out.add(e.getAsJsonObject());
        }
        return out;
    }

    private static String str(JsonObject o, String k, String def) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : def;
    }

    private AtlasParser() {}
}
