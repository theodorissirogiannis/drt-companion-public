package com.drtheory.companion.feature.map.waypoints;

import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.core.io.Gsons;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;

/**
 * The text of {@code waypoints.json}, version 2 (pure): a top-level array of {@code {name, tier, x, y?, z, world?, kind?, keep?, hidden?}}. Version 1
 * had no {@code kind}; a waypoint without one is an ordinary waypoint, so version 1 reads unchanged. {@code kind} is written only for
 * the death waypoint ({@code "death"}). The 3.0.0 reader ignores the field, so a rolled-back jar shows the death point as an ordinary
 * waypoint and loses nothing. {@code keep} (true) is written only for a waypoint the player pinned: it is never removed on reaching
 * it; a 3.0.0 jar ignores the field and would remove such a waypoint on reaching it, as it always did. {@code hidden} (true) is written only
 * for a pinned waypoint the player hid (not drawn on the HUD, the minimap or the map, still listed); a 3.0.0 jar ignores it and draws the waypoint. The version itself is recorded in {@code migrations.json}, as for every top-level array.
 */
final class WaypointFile {

    /** The version this jar writes. */
    public static final int VERSION = 2;

    /** The waypoints of a file's text (any version); throws on text that is not an array of waypoints. */
    public static List<WorldCatalog.Place> read(String text) {
        List<WorldCatalog.Place> out = new ArrayList<>();
        JsonArray a = JsonParser.parseString(text).getAsJsonArray();
        for (JsonElement e : a) {
            JsonObject o = e.getAsJsonObject();
            out.add(new WorldCatalog.Place(
                    o.get("name").getAsString(),
                    o.get("tier").getAsInt(),
                    o.get("x").getAsInt(),
                    o.has("y") && !o.get("y").isJsonNull() ? o.get("y").getAsInt() : null,
                    o.get("z").getAsInt(),
                    o.has("world") && !o.get("world").isJsonNull()
                            ? o.get("world").getAsString()
                            : null,
                    0,
                    o.has("kind") && !o.get("kind").isJsonNull() ? o.get("kind").getAsString() : "",
                    o.has("keep")
                            && !o.get("keep").isJsonNull()
                            && o.get("keep").getAsBoolean(),
                    o.has("hidden")
                            && !o.get("hidden").isJsonNull()
                            && o.get("hidden").getAsBoolean()));
        }
        return out;
    }

    /** The file's text for these waypoints. */
    public static String write(List<WorldCatalog.Place> places) {
        JsonArray a = new JsonArray();
        for (WorldCatalog.Place p : places) {
            JsonObject o = new JsonObject();
            o.addProperty("name", p.name());
            o.addProperty("tier", p.tier());
            o.addProperty("x", p.x());
            if (p.y() != null) o.addProperty("y", p.y());
            o.addProperty("z", p.z());
            if (p.world() != null) o.addProperty("world", p.world());
            if (p.isDeath()) o.addProperty("kind", WorldCatalog.Place.DEATH);
            if (p.keep()) o.addProperty("keep", true);
            if (p.hidden()) o.addProperty("hidden", true);
            a.add(o);
        }
        return Gsons.PRETTY.toJson(a);
    }

    /** Longest name a pinned waypoint can be given. */
    public static final int MAX_NAME = 32;

    /**
     * The pinned waypoint {@code p} under the name {@code typed} (trimmed, cut to {@value #MAX_NAME}), or null when nothing changes: a
     * blank name, the same name, or a waypoint that is not pinned.
     */
    public static WorldCatalog.Place renamed(WorldCatalog.Place p, String typed) {
        String n = typed == null ? "" : typed.strip();
        if (n.length() > MAX_NAME) n = n.substring(0, MAX_NAME);
        if (n.isEmpty() || !p.keep() || p.isDeath() || p.name().equals(n)) return null;
        return p.withName(n);
    }

    /** {@code p} hidden or shown; only a pinned waypoint can be hidden (any other is returned as it is). */
    public static WorldCatalog.Place hidden(WorldCatalog.Place p, boolean hidden) {
        return p.keep() && !p.isDeath() ? p.withHidden(hidden) : p;
    }

    private WaypointFile() {}
}
