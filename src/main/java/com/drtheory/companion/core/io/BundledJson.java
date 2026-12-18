package com.drtheory.companion.core.io;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Function;

/**
 * Reads the data bundled in the jar ({@code /assets/drtcompanion/...}). A resource that is missing, unreadable or does not parse gives the
 * caller's default and nothing is logged: the features that use bundled data work (emptier) without it.
 */
public final class BundledJson {

    /** The resource's text (UTF-8), or {@code missing} when it is absent or cannot be read. */
    public static String text(String path, String missing) {
        try (InputStream in = BundledJson.class.getResourceAsStream(path)) {
            return in == null ? missing : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return missing;
        }
    }

    /** {@code parse} of the resource's text; {@code fallback} when the resource is absent or unreadable, or {@code parse} throws. */
    public static <T> T read(String path, Function<String, T> parse, T fallback) {
        String text = text(path, null);
        if (text == null) return fallback;
        try {
            return parse.apply(text);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    /** The resource as a JSON object, or null when it is absent, unreadable or not an object. */
    public static JsonObject object(String path) {
        return read(path, t -> JsonParser.parseString(t).getAsJsonObject(), null);
    }

    private BundledJson() {}
}
