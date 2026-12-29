package com.drtheory.companion.feature.map.region;

import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.obs.api.ObsSteps;
import com.drtheory.companion.feature.map.obs.api.WorldDocs;
import com.drtheory.companion.platform.session.Session;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.Map;

/**
 * {@code map/observations/<world>/regions-dev.json}: the saved form of the development view ({@link RegionDev}) and the per-world
 * instances held for the session. The file is the painted-chunks format of {@link RegionPaintStore} plus a {@code disabled} list of
 * switched-off range keys. Local only: never merged with the map pack and never exported. Saved in the background after
 * {@value WorldDocs#DEBOUNCE_MS} ms of quiet and at shutdown.
 */
public final class RegionDevStore {

    public static final String FILE = "regions-dev.json";
    /** The computed ranges the bake script reads ({@code scripts/map/bake_region_ranges.py}). */
    public static final String RANGES_FILE = "regions-dev-ranges.json";

    /** The painted-chunks format plus the dev lists: one version space with {@link RegionPaintStore#SCHEMA}. */
    public static final Schema SCHEMA = RegionPaintStore.SCHEMA;

    private static final WorldDocs<RegionDev> DOCS = new WorldDocs<>(
            RegionDevStore.class,
            "region-dev",
            RegionDevStore::file,
            SCHEMA,
            RegionDev::version,
            RegionDevStore::toJson,
            RegionDevStore::fromJson,
            RegionDev::new);

    // ------------------------------------------------------------------ format

    public static String toJson(String world, RegionDev dev) {
        JsonObject o = JsonParser.parseString(
                        RegionPaintStore.toJson(world, dev.paint().snapshot()))
                .getAsJsonObject();
        o.addProperty("dev", true);
        JsonArray off = new JsonArray();
        for (String k : dev.disabledSnapshot()) off.add(k);
        o.add("disabled", off);
        JsonObject at =
                new JsonObject(); // per name (RegionRanges.key): kind, alignment, layer; names with the defaults are
        // left out
        dev.attrSnapshot().forEach((k, a) -> {
            JsonObject j = new JsonObject();
            j.addProperty("kind", a.kind().id);
            if (a.alignment() != null) j.addProperty("alignment", RegionAttr.alignmentId(a.alignment()));
            j.addProperty("layer", a.layer().id);
            at.add(k, j);
        });
        o.add("attrs", at);
        JsonArray names = new JsonArray(); // names added with "+ New" (kept even with no chunk painted)
        for (String[] n : dev.declaredNames()) {
            JsonObject j = new JsonObject();
            RegionPaintStore.putName(j, n[0], n[1]);
            names.add(j);
        }
        o.add("names", names);
        JsonObject rv =
                new JsonObject(); // the review list's verdicts per name: status, the fingerprint reviewed, an optional
        // note
        dev.verdictSnapshot().forEach((k, v) -> {
            JsonObject j = new JsonObject();
            j.addProperty("status", v.status().id);
            if (v.fingerprint() != null) j.addProperty("fingerprint", v.fingerprint());
            if (v.note() != null && !v.note().isBlank()) j.addProperty("note", v.note());
            rv.add(k, j);
        });
        o.add("reviews", rv);
        return Gsons.PRETTY.toJson(o);
    }

    /** Parses the file text; anything malformed is skipped, a damaged file reads as empty. */
    public static RegionDev fromJson(String json) {
        RegionDev dev = new RegionDev();
        RegionPaintStore.parseInto(json, dev.paint()); // older files (one entry per chunk, no attrs) read as they are
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            if (o.has("names") && o.get("names").isJsonArray()) {
                for (JsonElement e : o.getAsJsonArray("names")) {
                    try {
                        JsonObject j = e.getAsJsonObject();
                        dev.loadDeclared(
                                j.get("area").getAsString(),
                                j.has("subregion") ? j.get("subregion").getAsString() : null);
                    } catch (RuntimeException err) {
                        Failures.skipped("RegionDevStore.fromJson", err);
                        // skip
                    }
                }
            }
            if (o.has("attrs") && o.get("attrs").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e :
                        o.getAsJsonObject("attrs").entrySet()) {
                    try {
                        JsonObject j = e.getValue().getAsJsonObject();
                        RegionAttr.Kind k =
                                j.has("kind") ? RegionAttr.Kind.of(j.get("kind").getAsString()) : null;
                        RegionAttr.Layer l = j.has("layer")
                                ? RegionAttr.Layer.of(j.get("layer").getAsString())
                                : null;
                        dev.loadAttr(
                                e.getKey(),
                                new RegionAttr(
                                        k == null ? RegionAttr.Kind.SUB_REGION : k,
                                        j.has("alignment")
                                                ? RegionAttr.alignmentOf(
                                                        j.get("alignment").getAsString())
                                                : null,
                                        l == null ? RegionAttr.Layer.BOTH : l));
                    } catch (RuntimeException err) {
                        Failures.skipped("RegionDevStore.fromJson#2", err);
                        // skip
                    }
                }
            }
            if (o.has("reviews") && o.get("reviews").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e :
                        o.getAsJsonObject("reviews").entrySet()) {
                    try {
                        JsonObject j = e.getValue().getAsJsonObject();
                        RegionReview.Status s =
                                RegionReview.Status.of(j.get("status").getAsString());
                        if (s != null)
                            dev.loadVerdict(
                                    e.getKey(),
                                    new RegionReview.Verdict(
                                            s,
                                            j.has("fingerprint")
                                                    ? j.get("fingerprint").getAsString()
                                                    : null,
                                            j.has("note") ? j.get("note").getAsString() : null));
                    } catch (RuntimeException err) {
                        Failures.skipped("RegionDevStore.fromJson#3", err);
                        // skip
                    }
                }
            }
            if (o.has("disabled") && o.get("disabled").isJsonArray()) {
                for (JsonElement e : o.getAsJsonArray("disabled")) {
                    try {
                        dev.addOffKey(e.getAsString());
                    } catch (RuntimeException err) {
                        Failures.skipped("RegionDevStore.fromJson#4", err);
                        // skip
                    }
                }
            }
        } catch (RuntimeException err) {
            Failures.skipped("RegionDevStore.fromJson#5", err);
            // empty
        }
        return dev;
    }

    // ------------------------------------------------------------------ session

    /** The development view in a file: empty when it is missing, or not a JSON object (then kept as {@code .bad-<epoch>}). */
    public static RegionDev load(File f) {
        return DOCS.read(f);
    }

    /** The world's development view, read from its file the first time (empty when there is none). */
    public static synchronized RegionDev get(String world) {
        if (world == null) return new RegionDev();
        RegionDev d = DOCS.cached(world);
        if (d == null) {
            d = DOCS.open(world);
            int before = d.version();
            d.applyRenames(
                    RegionRenames.bundled(), world); // retired and moved names, declared regions (region_renames.json)
            if (d.version() != before) changed(world);
            ObsSteps.done(file(world).getParentFile(), ObsSteps.REGION_RENAMES);
        }
        return d;
    }

    static File file(String world) {
        return new File(Session.baseDir(), "map/observations/" + world + "/" + FILE);
    }

    static File rangesFile(String world) {
        return new File(Session.baseDir(), "map/observations/" + world + "/" + RANGES_FILE);
    }

    /** Call after an edit: saves in the background once edits pause. */
    public static synchronized void changed(String world) {
        DOCS.changed(world);
    }

    /** Writes every changed world now (disconnect, exit); the background saver and the exit hook stay as they were. */
    public static void saveAll() {
        DOCS.saveAllNow();
    }

    private RegionDevStore() {}
}
