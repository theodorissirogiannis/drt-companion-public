package com.drtheory.companion.core.stats;

import com.drtheory.companion.core.domain.world.OutpostAreas.SubRegionRef;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The bundled base data of the Statistics module ({@code assets/drtcompanion/statistics/base_rates.json}): per table row the trials and
 * hits of the recorded play of one wipe, and the tablets' areas. A file that is missing or does not parse reads as no rows (the module
 * then counts only your own play).
 */
public final class BaseRates {

    /** The resource path of the bundled file. */
    public static final String RESOURCE = "/assets/drtcompanion/statistics/base_rates.json";

    /** One base row: its name ({@link StatsKey}), the fields behind it and its counts. */
    public record Row(
            String table, String key, Map<String, String> fields, long trials, long hits, long ifHits, long gems) {
        public Row(String table, String key, Map<String, String> fields, long trials, long hits, long ifHits) {
            this(table, key, fields, trials, hits, ifHits, -1);
        }
    }

    private static final BaseRates EMPTY = new BaseRates(Map.of(), Map.of(), "", "");

    private static volatile BaseRates bundled;

    private final Map<String, Row> byKey;
    private final Map<String, List<SubRegionRef>> tabletAreas;
    private final String from;
    private final String to;

    private BaseRates(Map<String, Row> byKey, Map<String, List<SubRegionRef>> tabletAreas, String from, String to) {
        this.byKey = byKey;
        this.tabletAreas = tabletAreas;
        this.from = from;
        this.to = to;
    }

    /** No rows: the shape of a missing file. */
    public static BaseRates empty() {
        return EMPTY;
    }

    /** The bundled file, read once; empty when it is missing or bad. */
    public static BaseRates bundled() {
        BaseRates b = bundled;
        if (b == null) {
            try (InputStream in = BaseRates.class.getResourceAsStream(RESOURCE)) {
                b = in == null ? EMPTY : parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                b = EMPTY;
            }
            bundled = b;
        }
        return b;
    }

    /** Parses the file's text; a text that is not the schema reads as no rows. */
    public static BaseRates parse(String text) {
        try {
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            Map<String, Row> rows = new LinkedHashMap<>();
            for (JsonElement e : root.getAsJsonArray("rows")) {
                JsonObject o = e.getAsJsonObject();
                String table = o.get("table").getAsString();
                Map<String, String> fields = new TreeMap<>();
                for (Map.Entry<String, JsonElement> f : o.getAsJsonObject("key").entrySet())
                    fields.put(f.getKey(), f.getValue().getAsString());
                String key = StatsKey.of(table, fields);
                rows.put(
                        key,
                        new Row(
                                table,
                                key,
                                fields,
                                Math.max(0, o.get("trials").getAsLong()),
                                Math.max(0, o.get("hits").getAsLong()),
                                o.has("ifHits") ? Math.max(0, o.get("ifHits").getAsLong()) : 0,
                                o.has("gems") ? Math.max(0, o.get("gems").getAsLong()) : -1));
            }
            Map<String, List<SubRegionRef>> areas = new TreeMap<>();
            if (root.has("tabletAreas"))
                for (Map.Entry<String, JsonElement> a :
                        root.getAsJsonObject("tabletAreas").entrySet()) {
                    List<SubRegionRef> list = new ArrayList<>();
                    for (JsonElement p : (JsonArray) a.getValue()) {
                        JsonArray pair = p.getAsJsonArray();
                        list.add(new SubRegionRef(
                                pair.get(0).getAsString(), pair.get(1).getAsString()));
                    }
                    areas.put(a.getKey(), List.copyOf(list));
                }
            JsonObject period = root.has("period") ? root.getAsJsonObject("period") : new JsonObject();
            return new BaseRates(
                    Map.copyOf(rows),
                    Map.copyOf(areas),
                    period.has("from") ? period.get("from").getAsString() : "",
                    period.has("to") ? period.get("to").getAsString() : "");
        } catch (RuntimeException e) {
            return EMPTY;
        }
    }

    /** Every row, in the file's order (a map by row name). */
    public Map<String, Row> rows() {
        return byKey;
    }

    /** The row with this name, or null. */
    public Row row(String key) {
        return byKey.get(key);
    }

    /** The areas of each tablet, the input of {@code OutpostAreas.tabletsAt}. */
    public Map<String, List<SubRegionRef>> tabletAreas() {
        return tabletAreas;
    }

    /** The tier of a named elite by the T5 rows ({@code fallback} when the data has none). */
    public int namedTier(String elite, int fallback) {
        for (Row r : byKey.values()) {
            if (r.table().equals("T5") && elite.equals(r.fields().get("elite"))) {
                try {
                    return Integer.parseInt(r.fields().get("tier"));
                } catch (NumberFormatException e) {
                    return fallback;
                }
            }
        }
        return fallback;
    }

    /** First day of the recorded play ({@code yyyy-mm-dd}), empty when unknown. */
    public String from() {
        return from;
    }

    /** Last day of the recorded play, empty when unknown. */
    public String to() {
        return to;
    }
}
