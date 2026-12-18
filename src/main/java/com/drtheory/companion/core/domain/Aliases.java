package com.drtheory.companion.core.domain;

import com.drtheory.companion.core.io.BundledJson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Alternative names that stand for one id or spelling, one bundled table per kind ({@code assets/drtcompanion/aliases/}).
 * Regions first: the wiki's area names that differ from DR's region tab.
 */
public final class Aliases {

    static final String REGIONS = "/assets/drtcompanion/aliases/regions.json";

    private static final class Holder {
        static final Map<String, String> REGION_TABLE = BundledJson.read(REGIONS, Aliases::parse, Map.of());
    }

    /** The region alias table: lower-case wiki name to the region tab's spelling. Empty when the resource is missing. */
    public static Map<String, String> regions() {
        return Holder.REGION_TABLE;
    }

    /** The region tab's spelling of an area name (compared trimmed, ignoring case), or the name itself when it has no alias; null stays null. */
    public static String regionTabName(String area) {
        if (area == null) return null;
        return regions().getOrDefault(area.trim().toLowerCase(Locale.ROOT), area);
    }

    /** Whether a region-tab name is Weferi Island ("Weferi Island", also the start of a longer "Weferi Island ..." name). */
    public static boolean isWeferiIsland(String name) {
        return name != null && name.trim().toLowerCase(Locale.ROOT).startsWith("weferi island");
    }

    /** The {@code aliases} object of an alias file ({@code {"version": 1, "aliases": {"alt": "canonical"}}}). */
    static Map<String, String> parse(String text) {
        JsonObject aliases = JsonParser.parseString(text).getAsJsonObject().getAsJsonObject("aliases");
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : aliases.entrySet()) {
            out.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue().getAsString());
        }
        return Map.copyOf(out);
    }

    private Aliases() {}
}
