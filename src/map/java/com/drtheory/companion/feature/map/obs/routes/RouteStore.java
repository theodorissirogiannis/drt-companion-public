package com.drtheory.companion.feature.map.obs.routes;

import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.obs.api.WorldDocs;
import com.drtheory.companion.platform.session.Session;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code map/observations/<world>/routes.json}: the routes the player drew ({@link Routes}), {@code {"version":1,"world":...,"routes":
 * [{"name", "hidden"?, "points":[{"x","z"}]}]}}. Held per world for the session, saved on a daemon thread after
 * {@value WorldDocs#DEBOUNCE_MS} ms without an edit ({@link #changed}) and at shutdown. The file is not in {@code PackStore.OBSERVATION_FILES}
 * (a map pack never carries it) and a capture leaves it out; a 3.0.0 jar does not know the file and ignores it.
 */
public final class RouteStore {

    public static final String FILE = "routes.json";

    /** Version 1. */
    public static final Schema SCHEMA = Schema.of(1);

    private static final WorldDocs<Routes> DOCS = new WorldDocs<>(
            RouteStore.class,
            "routes",
            RouteStore::file,
            SCHEMA,
            Routes::version,
            (world, r) -> toJson(world, r.snapshot()),
            RouteStore::fromJson,
            Routes::new);

    // ------------------------------------------------------------------ format

    public static String toJson(String world, List<Routes.View> routes) {
        JsonObject o = SCHEMA.header();
        o.addProperty("world", world);
        JsonArray arr = new JsonArray();
        for (Routes.View v : routes) {
            JsonObject j = new JsonObject();
            j.addProperty("name", v.name());
            if (v.hidden()) j.addProperty("hidden", true);
            JsonArray pts = new JsonArray();
            for (Routes.Point p : v.points()) {
                JsonObject q = new JsonObject();
                q.addProperty("x", p.x());
                q.addProperty("z", p.z());
                pts.add(q);
            }
            j.add("points", pts);
            arr.add(j);
        }
        o.add("routes", arr);
        return Gsons.PRETTY.toJson(o);
    }

    /** Parses a file's text; a route or point that is malformed is skipped, the rest is kept. */
    public static Routes fromJson(String text) {
        Routes r = new Routes();
        JsonObject o = JsonParser.parseString(text).getAsJsonObject();
        if (!o.has("routes") || !o.get("routes").isJsonArray()) return r;
        for (JsonElement e : o.getAsJsonArray("routes")) {
            try {
                JsonObject j = e.getAsJsonObject();
                List<Routes.Point> pts = new ArrayList<>();
                if (j.has("points") && j.get("points").isJsonArray())
                    for (JsonElement pe : j.getAsJsonArray("points")) {
                        try {
                            JsonObject q = pe.getAsJsonObject();
                            pts.add(new Routes.Point(
                                    q.get("x").getAsInt(), q.get("z").getAsInt()));
                        } catch (RuntimeException bad) {
                            Failures.skipped("RouteStore.fromJson#point", bad);
                        }
                    }
                r.addLoaded(
                        j.has("name") ? j.get("name").getAsString() : "",
                        j.has("hidden") && j.get("hidden").getAsBoolean(),
                        pts);
            } catch (RuntimeException bad) {
                Failures.skipped("RouteStore.fromJson", bad);
            }
        }
        return r;
    }

    // ------------------------------------------------------------------ session

    /** The routes in a file: empty when it is missing, or not a JSON object (then kept as {@code .bad-<epoch>}). */
    static Routes load(File f) {
        return DOCS.read(f);
    }

    /** The world's routes, read from its file the first time. Empty (and never saved) for a null world. */
    public static synchronized Routes get(String world) {
        if (world == null || Session.baseDir() == null) return new Routes();
        Routes r = DOCS.cached(world);
        return r != null ? r : DOCS.open(world);
    }

    private static File file(String world) {
        return new File(Session.baseDir(), "map/observations/" + world + "/" + FILE);
    }

    /** Call after an edit: saves in the background once edits pause. */
    public static synchronized void changed(String world) {
        if (world != null) DOCS.changed(world);
    }

    /** Writes every changed world now. */
    public static void saveAll() {
        DOCS.saveAllNow();
    }

    private RouteStore() {}
}
