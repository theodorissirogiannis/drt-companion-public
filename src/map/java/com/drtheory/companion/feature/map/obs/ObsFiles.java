package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Small helpers shared by the observation stores ({@code spawns.json}, {@code elites.json}): pretty Gson, crash-safe write, tolerant reads. */
public final class ObsFiles {

    /** Whether the text is a JSON object: the stores whose readers skip what they cannot parse use it to tell an unreadable file from an empty one. */
    public static boolean isJsonObject(String text) {
        try {
            return JsonParser.parseString(text).isJsonObject();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The file's text, or null when it is missing or unreadable. */
    public static String read(File f) {
        try {
            return f.isFile() ? Files.readString(f.toPath(), StandardCharsets.UTF_8) : null;
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * The store of one observation file: async writes go to the file's {@link ObsIo} thread and are timed as {@code obs_save}. The
     * JSON building and the file write of a big world cost tens of ms that must not land on a frame, so {@code capture} copies what
     * it needs on the main thread and returns what prints it on the IO thread.
     */
    public static <T> JsonStore<T> store(
            Function<String, T> parse, Function<T, Supplier<String>> capture, Supplier<T> empty) {
        return new JsonStore<>(parse, capture, empty).async(ObsIo::submit, task -> () -> {
            long t = Perf.start();
            task.run();
            Perf.end(MapPerfKeys.OBS_SAVE, t);
        });
    }

    /** {@code " (<world>)"} for a log line, empty when the object names none. */
    public static String worldOf(JsonObject o) {
        String w = str(o, "world");
        return w == null ? "" : " (" + w + ")";
    }

    public static JsonObject counts(Map<?, Integer> m) {
        JsonObject o = new JsonObject();
        m.forEach((k, v) -> o.addProperty(String.valueOf(k), v));
        return o;
    }

    public static int num(JsonObject j, String k) {
        return j.has(k) && !j.get(k).isJsonNull() ? j.get(k).getAsInt() : 0;
    }

    public static long lng(JsonObject j, String k) {
        return j.has(k) && !j.get(k).isJsonNull() ? j.get(k).getAsLong() : 0L;
    }

    public static double dbl(JsonObject j, String k) {
        return j.has(k) && !j.get(k).isJsonNull() ? j.get(k).getAsDouble() : 0.0;
    }

    public static String str(JsonObject j, String k) {
        return j.has(k) && !j.get(k).isJsonNull() ? j.get(k).getAsString() : null;
    }

    public static void readCounts(JsonObject j, String key, BiConsumer<String, Integer> into) {
        if (!j.has(key)) return;
        for (Map.Entry<String, JsonElement> e : j.getAsJsonObject(key).entrySet())
            into.accept(e.getKey(), e.getValue().getAsInt());
    }

    private ObsFiles() {}
}
