package com.drtheory.companion.core.io;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Map;

/** The two Gson configurations the mod writes with; one shared instance each (a {@link Gson} is thread-safe), and the two layouts of a {@code .json} file. */
public final class Gsons {

    /** Pretty printed (two-space indent), the default for player files. */
    public static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().create();

    /** Compact, one line. */
    public static final Gson COMPACT = new Gson();

    /** JSON text laid out as {@link #PRETTY} does (a file written by hand-built text is rendered through this). */
    public static String pretty(String json) {
        return PRETTY.toJson(JsonParser.parseString(json));
    }

    /**
     * A big file's layout: the top level is indented like {@link #PRETTY}, but each element of a top-level array of objects (the rows of
     * {@code ores.json}, {@code npcs.json}) is one compact line, so the file stays readable without doubling its size. Everything else is
     * printed as {@link #PRETTY} does.
     */
    public static String prettyRows(JsonObject root) {
        StringBuilder out = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, JsonElement> e : root.entrySet()) {
            out.append(first ? "\n  " : ",\n  ")
                    .append(COMPACT.toJson(e.getKey()))
                    .append(": ");
            first = false;
            JsonElement v = e.getValue();
            if (v instanceof JsonArray a && !a.isEmpty() && allObjects(a)) {
                out.append("[");
                for (int i = 0; i < a.size(); i++)
                    out.append(i == 0 ? "\n    " : ",\n    ").append(COMPACT.toJson(a.get(i)));
                out.append("\n  ]");
            } else out.append(PRETTY.toJson(v).replace("\n", "\n  "));
        }
        return out.append(first ? "}" : "\n}").toString();
    }

    private static boolean allObjects(JsonArray a) {
        for (JsonElement e : a) if (!e.isJsonObject()) return false;
        return true;
    }

    private Gsons() {}
}
