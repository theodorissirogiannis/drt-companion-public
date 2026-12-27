package com.drtheory.companion.core.config;

import com.drtheory.companion.core.io.BundledJson;
import com.drtheory.companion.core.text.Parse;
import com.drtheory.companion.core.text.Strip;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** The named elites ("Name:tier"), kept in {@code state/named-elites.json}: seeded with the built-in list ({@code data/named_elites.json}) when missing, read into a map. */
public final class NamedElites {

    private static final String BUILT_IN = "/assets/drtcompanion/data/named_elites.json";

    /** The built-in list ({@code data/named_elites.json}) as a JSON array of "Name:tier". */
    static JsonArray defaults() {
        JsonArray a = new JsonArray();
        JsonObject doc = BundledJson.object(BUILT_IN);
        if (doc == null || !doc.has("elites")) return a;
        for (JsonElement e : doc.getAsJsonArray("elites")) {
            JsonObject o = e.getAsJsonObject();
            a.add(o.get("name").getAsString() + ":" + o.get("tier").getAsInt());
        }
        return a;
    }

    /** Fills {@code into} from the state file's {@code elites} ("Name:tier"); a missing list is seeded with the built-in one. */
    static void load(Map<String, Integer> into) {
        into.clear();
        JsonElement list = GameState.namedElites().element("elites");
        if (list == null || !list.isJsonArray()) {
            list = defaults();
            GameState.namedElites().setElement("elites", list);
        }
        for (JsonElement el : list.getAsJsonArray()) {
            if (!el.isJsonPrimitive()) continue; // a hand-edited entry that is not text never counted
            String e = el.getAsString();
            int i = e.lastIndexOf(':');
            if (i <= 0) continue;
            Parse.intOf(e.substring(i + 1).trim())
                    .ifPresent(n -> into.put(e.substring(0, i).trim(), n));
        }
    }

    /** The set's own spelling of {@code name} when it is a named elite (whole name, case-insensitive, colour codes ignored), else null. */
    public static @Nullable String match(@Nullable Map<String, Integer> named, @Nullable String name) {
        if (name == null || named == null || named.isEmpty()) return null;
        String n = Strip.strip(name).trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        if (n.isEmpty()) return null;
        for (String k : named.keySet()) if (k.trim().toLowerCase(Locale.ROOT).equals(n)) return k;
        return null;
    }

    private NamedElites() {}
}
