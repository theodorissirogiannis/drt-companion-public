package com.drtheory.companion.core.theme;

import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.core.id.Id;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Reads a theme file: {@code {"id", "name", "dark", "roles": {"bg": "#AARRGGBB", ...}, "tokens": {"ns:module/name": "#AARRGGBB"}}}.
 * A colour is {@code #RRGGBB} (opaque) or {@code #AARRGGBB}. {@code roles} and {@code tokens} may be partial or absent;
 * {@code dark} defaults to true.
 */
public final class ThemeParser {

    private static final Pattern ID = Pattern.compile("[a-z0-9_]+");
    private static final Pattern COLOUR = Pattern.compile("#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})");

    private ThemeParser() {}

    /** The theme in {@code json}; throws {@link IllegalArgumentException} with the reason when the file is not a valid theme. */
    public static ThemeDef parse(String json) {
        JsonObject o;
        try {
            JsonElement e = JsonParser.parseString(json);
            if (!e.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
            o = e.getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(
                    e instanceof IllegalArgumentException ? e.getMessage() : "not valid JSON");
        }
        String id = string(o, "id");
        if (!ID.matcher(id).matches()) throw new IllegalArgumentException("bad id '" + id + "' (use a-z, 0-9, _)");
        String name = string(o, "name");
        boolean dark = true;
        if (o.has("dark")) {
            JsonElement d = o.get("dark");
            if (!d.isJsonPrimitive() || !d.getAsJsonPrimitive().isBoolean()) {
                throw new IllegalArgumentException("'dark' must be true or false");
            }
            dark = d.getAsBoolean();
        }
        Map<ThemeRole, Integer> roles = new EnumMap<>(ThemeRole.class);
        for (Map.Entry<String, JsonElement> e : object(o, "roles").entrySet()) {
            ThemeRole r = ThemeRole.ofKey(e.getKey());
            if (r == null) throw new IllegalArgumentException("unknown role '" + e.getKey() + "'");
            roles.put(r, colour(e.getKey(), e.getValue()));
        }
        Map<String, Integer> tokens = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : object(o, "tokens").entrySet()) {
            try {
                Id.parse(e.getKey());
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("bad token id '" + e.getKey() + "'");
            }
            tokens.put(e.getKey(), colour(e.getKey(), e.getValue()));
        }
        String hudPair = "";
        if (o.has("hudPair")) {
            hudPair = string(o, "hudPair");
            if (!ID.matcher(hudPair).matches()) throw new IllegalArgumentException("bad hudPair '" + hudPair + "'");
        }
        return new ThemeDef(id, name, dark, roles, tokens, hudPair);
    }

    private static String string(JsonObject o, String key) {
        JsonElement e = o.get(key);
        if (e == null
                || !e.isJsonPrimitive()
                || !e.getAsJsonPrimitive().isString()
                || e.getAsString().isBlank()) {
            throw new IllegalArgumentException("'" + key + "' must be a non-empty text");
        }
        return e.getAsString();
    }

    private static JsonObject object(JsonObject o, String key) {
        JsonElement e = o.get(key);
        if (e == null) return new JsonObject();
        if (!e.isJsonObject()) throw new IllegalArgumentException("'" + key + "' must be an object");
        return e.getAsJsonObject();
    }

    private static int colour(String what, JsonElement e) {
        if (!e.isJsonPrimitive()
                || !e.getAsJsonPrimitive().isString()
                || !COLOUR.matcher(e.getAsString()).matches()) {
            throw new IllegalArgumentException("'" + what + "' is not a colour (#RRGGBB or #AARRGGBB)");
        }
        String hex = e.getAsString().substring(1);
        long v = Long.parseLong(hex, 16);
        return hex.length() == 6 ? (int) (0xFF000000L | v) : (int) v;
    }
}
