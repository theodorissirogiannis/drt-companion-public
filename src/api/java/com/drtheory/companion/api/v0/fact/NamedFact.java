package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * A fact with no Java type of its own: an id, a version and named values. A module publishes one when it does not want
 * other modules to compile against its fact class, and a subscriber reads it by id
 * ({@code ModuleContext.Facts.subscribe(Id, String, Consumer)}). The id belongs to the publishing module
 * ({@code drtcompanion:capture/run_ended} from run).
 *
 * <p>Values are {@link String}, {@link Number}, {@link Boolean} or a {@link List} of those (no nulls, no nesting); the
 * constructor copies them, so the fact never changes after it is published and can be read from any subscriber.
 *
 * @param id the stable id of this fact type
 * @param version the version of its fields
 * @param data the named values, copied unmodifiable in insertion order
 */
public record NamedFact(Id id, int version, Map<String, Object> data) implements Fact {

    public NamedFact {
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : data.entrySet()) {
            copy.put(e.getKey(), copyValue(e.getKey(), e.getValue(), true));
        }
        data = Collections.unmodifiableMap(copy);
    }

    private static Object copyValue(String key, Object value, boolean listAllowed) {
        if (value instanceof String || value instanceof Number || value instanceof Boolean) return value;
        if (listAllowed && value instanceof List<?> list) {
            List<Object> out = new ArrayList<>(list.size());
            for (Object o : list) out.add(copyValue(key, o, false));
            return Collections.unmodifiableList(out);
        }
        throw new IllegalArgumentException(
                "fact value '" + key + "' must be a String, Number, Boolean or a List of those: "
                        + (value == null ? "null" : value.getClass().getName()));
    }

    /** The value of {@code key}, or null when absent. */
    public @Nullable Object get(String key) {
        return data.get(key);
    }

    /** The string value of {@code key}, or {@code fallback} when absent or not a string. */
    public String string(String key, String fallback) {
        return data.get(key) instanceof String s ? s : fallback;
    }

    /** The number value of {@code key} as a long, or {@code fallback} when absent or not a number. */
    public long number(String key, long fallback) {
        return data.get(key) instanceof Number n ? n.longValue() : fallback;
    }

    /** The boolean value of {@code key}, or {@code fallback} when absent or not a boolean. */
    public boolean bool(String key, boolean fallback) {
        return data.get(key) instanceof Boolean b ? b : fallback;
    }
}
