package com.drtheory.companion.feature.map.packs;

import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.TileCoords;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * {@code pack.json} at the root of a map pack ({@code drt-map-pack.zip}): format version, when and by which mod version
 * it was made, the pack's own version (the text the exporter asked for; absent in a pack of an older build), and per world its layers, tile counts and bounds (tile coordinates, inclusive, and the block box they
 * cover). The pack itself holds the tiles as {@code <world>/<layer>/r.<rx>.<rz>.png}. Pure (Gson only).
 */
public record PackMeta(int format, String created, String modVersion, Map<String, World> worlds, String packVersion) {

    public static final int FORMAT = 1;
    /** The longest pack version the export takes. */
    public static final int MAX_VERSION = 32;

    private static final java.util.regex.Pattern VERSION =
            java.util.regex.Pattern.compile("[A-Za-z0-9][A-Za-z0-9._+ -]*");

    /** A pack without a version (every pack of an older build, and a test's). */
    public PackMeta(int format, String created, String modVersion, Map<String, World> worlds) {
        this(format, created, modVersion, worlds, "");
    }

    public PackMeta {
        packVersion = packVersion == null ? "" : packVersion;
    }

    /**
     * The version text the export may write: {@code typed} trimmed, 1 to {@value #MAX_VERSION} characters of letters, digits and
     * {@code . _ + - } and spaces, starting with a letter or digit; null when it is none of that.
     */
    public static String cleanVersion(String typed) {
        if (typed == null) return null;
        String t = typed.trim();
        return t.length() <= MAX_VERSION && VERSION.matcher(t).matches() ? t : null;
    }

    /** The version, or "unknown" for a pack made before packs carried one. */
    public String versionLabel() {
        return packVersion.isEmpty() ? "unknown" : packVersion;
    }

    /** Version 1, the legacy {@code format} 1 written next to it (an exported pack always carries both). */
    public static final Schema SCHEMA = Schema.withLegacy(1, "format", FORMAT);

    /** One world of the pack. {@code layerTiles} counts tiles per layer; {@code tiles} is their sum. */
    public record World(int tiles, Map<String, Integer> layerTiles, int minRx, int minRz, int maxRx, int maxRz) {
        public List<String> layers() {
            return new ArrayList<>(layerTiles.keySet());
        }

        /** Block box covered by the tiles: {minX, minZ, maxX, maxZ}, inclusive. */
        public int[] blockBounds() {
            return new int[] {
                minRx * TileCoords.TILE,
                minRz * TileCoords.TILE,
                (maxRx + 1) * TileCoords.TILE - 1,
                (maxRz + 1) * TileCoords.TILE - 1
            };
        }
    }

    public String toJson() {
        JsonObject o = new JsonObject();
        o.addProperty(Schema.KEY, SCHEMA.current());
        o.addProperty("format", format);
        o.addProperty("created", created);
        o.addProperty("modVersion", modVersion);
        if (!packVersion.isEmpty()) o.addProperty("packVersion", packVersion);
        JsonArray names = new JsonArray();
        JsonObject ws = new JsonObject();
        for (Map.Entry<String, World> e : new TreeMap<>(worlds).entrySet()) {
            names.add(e.getKey());
            World w = e.getValue();
            JsonObject j = new JsonObject();
            j.addProperty("tiles", w.tiles());
            JsonArray layers = new JsonArray();
            JsonObject counts = new JsonObject();
            for (Map.Entry<String, Integer> l : new TreeMap<>(w.layerTiles()).entrySet()) {
                layers.add(l.getKey());
                counts.addProperty(l.getKey(), l.getValue());
            }
            j.add("layers", layers);
            j.add("layerTiles", counts);
            JsonObject b = new JsonObject();
            b.addProperty("minRx", w.minRx());
            b.addProperty("minRz", w.minRz());
            b.addProperty("maxRx", w.maxRx());
            b.addProperty("maxRz", w.maxRz());
            int[] bb = w.blockBounds();
            b.addProperty("minX", bb[0]);
            b.addProperty("minZ", bb[1]);
            b.addProperty("maxX", bb[2]);
            b.addProperty("maxZ", bb[3]);
            j.add("bounds", b);
            ws.add(e.getKey(), j);
        }
        o.add("worlds", names);
        o.add("worldInfo", ws);
        return Gsons.PRETTY.toJson(o);
    }

    /** Parses a pack.json; null when it is not one (not JSON, or no format number). */
    public static PackMeta fromJson(String text) {
        try {
            JsonObject o = JsonParser.parseString(text).getAsJsonObject();
            if (!o.has("format")) return null;
            Map<String, World> worlds = new TreeMap<>();
            JsonObject ws = o.has("worldInfo") ? o.getAsJsonObject("worldInfo") : new JsonObject();
            for (String name : ws.keySet()) {
                JsonObject j = ws.getAsJsonObject(name);
                Map<String, Integer> lt = new TreeMap<>();
                JsonObject counts = j.getAsJsonObject("layerTiles");
                for (String l : counts.keySet()) lt.put(l, counts.get(l).getAsInt());
                JsonObject b = j.getAsJsonObject("bounds");
                worlds.put(
                        name,
                        new World(
                                j.get("tiles").getAsInt(),
                                lt,
                                b.get("minRx").getAsInt(),
                                b.get("minRz").getAsInt(),
                                b.get("maxRx").getAsInt(),
                                b.get("maxRz").getAsInt()));
            }
            return new PackMeta(
                    o.get("format").getAsInt(),
                    o.has("created") ? o.get("created").getAsString() : "",
                    o.has("modVersion") ? o.get("modVersion").getAsString() : "",
                    worlds,
                    o.has("packVersion") && !o.get("packVersion").isJsonNull()
                            ? o.get("packVersion").getAsString()
                            : "");
        } catch (RuntimeException e) {
            return null;
        }
    }
}
