package com.drtheory.companion.core.io;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * The mod's texts by key ({@code assets/drtcompanion/lang/en_us.json}, Minecraft's translation file). In the game a resolver
 * ({@code platform.text.LangBridge}) answers from the selected language; without one (tests, before the game's languages are loaded)
 * the English file in the jar answers. A key neither knows is returned as the key itself, so a missing text shows up on screen
 * and in tests instead of hiding.
 */
public final class Lang {

    private static final String PATH = "/assets/drtcompanion/lang/en_us.json";

    private static volatile Function<String, String> resolver;

    /** Installs the game's language lookup: it returns the text of a key, or null when its language has none. */
    public static void useResolver(Function<String, String> r) {
        resolver = r;
    }

    private static final class English {
        static final Map<String, String> TEXTS = read();

        private static Map<String, String> read() {
            Map<String, String> m = new HashMap<>();
            JsonObject o = BundledJson.object(PATH);
            if (o != null)
                for (Map.Entry<String, JsonElement> e : o.entrySet())
                    if (e.getValue().isJsonPrimitive())
                        m.put(e.getKey(), e.getValue().getAsString());
            return Collections.unmodifiableMap(m);
        }
    }

    /** Every key of the English file with its text. */
    public static Map<String, String> english() {
        return English.TEXTS;
    }

    /** The text of a key, or null when there is none. */
    public static String find(String key) {
        Function<String, String> r = resolver;
        String t = r == null ? null : r.apply(key);
        return t != null ? t : English.TEXTS.get(key);
    }

    /** The text of a key; the key itself when there is none. */
    public static String get(String key) {
        String t = find(key);
        return t != null ? t : key;
    }

    /** The text of a key with {@code %s} arguments filled in (like Minecraft's translations). */
    public static String get(String key, Object... args) {
        return String.format(get(key), args);
    }

    private Lang() {}
}
