package com.drtheory.companion.feature.map.region;

import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.NameIds;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.obs.ObsFiles;
import com.drtheory.companion.feature.map.obs.api.PackLayer;
import com.drtheory.companion.feature.map.obs.api.WorldDocs;
import com.drtheory.companion.platform.session.Session;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * {@code map/observations/<world>/regions-painted.json}: the saved form of a {@link RegionPaint}, and
 * the per-world instances held for the session. A world's file is read (with the map pack's copy underneath) on first use;
 * edits call {@link #changed}, which saves after {@value WorldDocs#DEBOUNCE_MS} ms of quiet on a daemon thread, serialising a copy
 * of the data taken there (the render thread never writes). The unsaved state is also written at shutdown.
 */
public final class RegionPaintStore {

    public static final String FILE = "regions-painted.json";

    /**
     * Version 2, the legacy {@code format} 1 written next to it. Step 1 to 2 (D3.6): every area and sub-region name gets its id next to it
     * ({@code areaId}, {@code subregionId}); the names stay in {@code area} and {@code subregion}, where the file always had them.
     */
    public static final Schema SCHEMA =
            Schema.withLegacy(2, "format", 1, new Schema.Migration(1, 2, RegionPaintStore::addIds));

    /** The step to version 2, for the painted chunks and the dev file's declared names alike. */
    static JsonObject addIds(JsonObject o) {
        if (o.has("chunks") && o.get("chunks").isJsonObject())
            for (Map.Entry<String, JsonElement> c : o.getAsJsonObject("chunks").entrySet()) idsOf(c.getValue());
        if (o.has("names")) idsOf(o.get("names"));
        return o;
    }

    private static void idsOf(JsonElement list) {
        if (!list.isJsonArray()) return;
        for (JsonElement e : list.getAsJsonArray()) {
            if (!e.isJsonObject()) continue;
            NameIds.put(e.getAsJsonObject(), "area", "areaId");
            NameIds.put(e.getAsJsonObject(), "subregion", "subregionId");
        }
    }

    /** Writes {@code area} and {@code subregion} (when there is one) with their ids. */
    static void putName(JsonObject j, String area, String sub) {
        j.addProperty("area", area);
        NameIds.put(j, "area", "areaId");
        if (sub == null) return;
        j.addProperty("subregion", sub);
        NameIds.put(j, "subregion", "subregionId");
    }

    private static final WorldDocs<RegionPaint> DOCS = new WorldDocs<>(
            RegionPaintStore.class,
            "region-paint",
            RegionPaintStore::file,
            SCHEMA,
            RegionPaint::version,
            (world, p) -> toJson(world, p.snapshot()),
            RegionPaintStore::fromJson,
            RegionPaint::new);

    // ------------------------------------------------------------------ format

    /** Chunks sorted by x then z, each {@code "cx,cz": [{area, areaId?, subregion?, subregionId?, ts, yMin?, yMax?}]}. */
    public static String toJson(String world, Map<Long, List<RegionPaint.Entry>> chunks) {
        JsonObject o =
                new JsonObject(); // version first, then the keys where they always were (the legacy format stays after
        // world)
        o.addProperty(Schema.KEY, SCHEMA.current());
        o.addProperty("world", world);
        o.addProperty("format", 1);
        TreeMap<String, JsonArray> sorted = new TreeMap<>((a, b) -> {
            String[] x = a.split(","), y = b.split(",");
            int c = Integer.compare(Integer.parseInt(x[0]), Integer.parseInt(y[0]));
            return c != 0 ? c : Integer.compare(Integer.parseInt(x[1]), Integer.parseInt(y[1]));
        });
        chunks.forEach((pos, list) -> {
            JsonArray arr = new JsonArray();
            for (RegionPaint.Entry e : list) {
                JsonObject j = new JsonObject();
                putName(j, e.area(), e.subregion());
                j.addProperty("ts", e.ts());
                if (!e.allY()) {
                    j.addProperty("yMin", e.yMin());
                    j.addProperty("yMax", e.yMax());
                }
                arr.add(j);
            }
            sorted.put(RegionPaint.cx(pos) + "," + RegionPaint.cz(pos), arr);
        });
        JsonObject c = new JsonObject();
        sorted.forEach(c::add);
        o.add("chunks", c);
        return Gsons.PRETTY.toJson(o);
    }

    /** Parses the file text; entries or chunks that are malformed are skipped. */
    public static RegionPaint fromJson(String json) {
        return parseInto(json, new RegionPaint());
    }

    /** As {@link #fromJson}, into the given painting (a multi one keeps overlapping entries). */
    static RegionPaint parseInto(String json, RegionPaint p) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            JsonObject c = o.has("chunks") ? o.getAsJsonObject("chunks") : new JsonObject();
            for (Map.Entry<String, JsonElement> ce : c.entrySet()) {
                String[] xy = ce.getKey().split(",");
                if (xy.length != 2) continue;
                long pos;
                try {
                    pos = RegionPaint.pack(Integer.parseInt(xy[0].trim()), Integer.parseInt(xy[1].trim()));
                } catch (NumberFormatException e) {
                    continue;
                }
                if (!ce.getValue().isJsonArray()) continue;
                for (JsonElement ee : ce.getValue().getAsJsonArray()) {
                    try {
                        JsonObject j = ee.getAsJsonObject();
                        if (!j.has("area") || j.get("area").isJsonNull()) continue;
                        Integer yMin = j.has("yMin") && !j.get("yMin").isJsonNull()
                                ? j.get("yMin").getAsInt()
                                : null;
                        Integer yMax = j.has("yMax") && !j.get("yMax").isJsonNull()
                                ? j.get("yMax").getAsInt()
                                : null;
                        if (yMin == null || yMax == null) yMin = yMax = null;
                        String sub = j.has("subregion") && !j.get("subregion").isJsonNull()
                                ? j.get("subregion").getAsString()
                                : null;
                        p.paint(
                                pos,
                                new RegionPaint.Entry(
                                        j.get("area").getAsString(), sub, ObsFiles.lng(j, "ts"), yMin, yMax));
                    } catch (RuntimeException err) {
                        Failures.skipped("RegionPaintStore.parseInto", err);
                        // one bad entry does not lose the rest
                    }
                }
            }
        } catch (RuntimeException err) {
            Failures.skipped("RegionPaintStore.parseInto#2", err);
            // a damaged file reads as empty (the next save replaces it)
        }
        return p;
    }

    // ------------------------------------------------------------------ session

    /** The painting in a file: empty when it is missing, or not a JSON object (then kept as {@code .bad-<epoch>}). */
    public static RegionPaint load(File f) {
        return DOCS.read(f);
    }

    /** The world's paint, read from its file (pack copy underneath) the first time. Empty for a null world. */
    public static synchronized RegionPaint get(String world) {
        if (world == null) return new RegionPaint();
        RegionPaint p = DOCS.cached(world);
        if (p == null) p = DOCS.open(world);
        if (PackLayer.stale(PACK_MERGED, world)) { // the pack was attached or replaced since this world was last merged
            String pack = PackLayer.text(world, FILE);
            if (pack != null) {
                p.mergeUnder(fromJson(pack));
                DOCS.markUnsaved(world); // merged pack data is saved with the live file
            }
        }
        return p;
    }

    private static final Map<String, Long> PACK_MERGED = new HashMap<>();

    private static File file(String world) {
        return new File(Session.baseDir(), "map/observations/" + world + "/" + FILE);
    }

    /** Call after an edit: saves in the background once edits pause. */
    public static synchronized void changed(String world) {
        DOCS.changed(world);
    }

    /** Writes every changed world now (disconnect, exit); the background saver and the exit hook stay as they were. */
    public static void saveAll() {
        DOCS.saveAllNow();
    }

    private RegionPaintStore() {}
}
