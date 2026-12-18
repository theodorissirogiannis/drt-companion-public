package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code capture.json} in a capture folder, written at Finish: which world, when it ran (start / end, and the time it was
 * actually running without pauses), how many chunks and tiles it holds, its layers, the block box of the chunks seen, the
 * chunks that unloaded before they were scanned, and the mod version. A folder without it was never finished.
 * Pure (Gson only).
 */
public record CaptureMeta(
        int format,
        String world,
        String startedAt,
        String endedAt,
        long activeMs,
        int chunks,
        int tiles,
        List<String> layers,
        Bounds bounds,
        int missed,
        String modVersion) {

    public static final int FORMAT = 1;

    /** Version 1, the legacy {@code format} 1 written next to it. */
    public static final Schema SCHEMA = Schema.withLegacy(1, "format", FORMAT);

    /** Block box, inclusive. */
    public record Bounds(int minX, int minZ, int maxX, int maxZ) {}

    public String toJson() {
        JsonObject o = new JsonObject();
        o.addProperty(Schema.KEY, SCHEMA.current());
        o.addProperty("format", format);
        o.addProperty("world", world);
        o.addProperty("startedAt", startedAt);
        o.addProperty("endedAt", endedAt);
        o.addProperty("activeMs", activeMs);
        o.addProperty("chunks", chunks);
        o.addProperty("tiles", tiles);
        o.addProperty("missedChunks", missed);
        o.addProperty("modVersion", modVersion);
        JsonArray l = new JsonArray();
        for (String s : layers) l.add(s);
        o.add("layers", l);
        if (bounds != null) {
            JsonObject b = new JsonObject();
            b.addProperty("minX", bounds.minX());
            b.addProperty("minZ", bounds.minZ());
            b.addProperty("maxX", bounds.maxX());
            b.addProperty("maxZ", bounds.maxZ());
            o.add("bounds", b);
        }
        return Gsons.PRETTY.toJson(o);
    }

    /** Parses a capture.json; null when it is not one. */
    public static CaptureMeta fromJson(String text) {
        try {
            JsonObject o = JsonParser.parseString(text).getAsJsonObject();
            if (!o.has("format") || !o.has("world")) return null;
            List<String> layers = new ArrayList<>();
            if (o.has("layers")) for (var e : o.getAsJsonArray("layers")) layers.add(e.getAsString());
            Bounds b = null;
            if (o.has("bounds")) {
                JsonObject j = o.getAsJsonObject("bounds");
                b = new Bounds(
                        j.get("minX").getAsInt(),
                        j.get("minZ").getAsInt(),
                        j.get("maxX").getAsInt(),
                        j.get("maxZ").getAsInt());
            }
            return new CaptureMeta(
                    o.get("format").getAsInt(),
                    o.get("world").getAsString(),
                    str(o, "startedAt"),
                    str(o, "endedAt"),
                    o.has("activeMs") ? o.get("activeMs").getAsLong() : 0,
                    num(o, "chunks"),
                    num(o, "tiles"),
                    layers,
                    b,
                    num(o, "missedChunks"),
                    str(o, "modVersion"));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) ? o.get(k).getAsString() : "";
    }

    private static int num(JsonObject o, String k) {
        return o.has(k) ? o.get(k).getAsInt() : 0;
    }
}
