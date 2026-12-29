package com.drtheory.companion.core.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

/**
 * A typed view over one key of config/drtcompanion.json: {@code (category, key, default, clamp)}. The file's
 * {@link JsonObject} stays the one store; a setting reads from it on {@link #sync} (a missing key is written back with
 * the current value, a malformed value keeps the last good one) and keeps the typed value in a field, so
 * {@link #get()} is a plain read, cheap enough for per-frame HUD code. Keys that no setting names (HUD layout and
 * positions, {@code namedElites}, the map's marker, level and chest key entries) are never touched.
 */
public final class Setting<T> implements com.drtheory.companion.api.v0.SettingRef {

    private final String category;
    private final String key;
    private final T def;
    private final Function<JsonElement, T> read;
    private final Function<T, ? extends JsonElement> write;
    private final UnaryOperator<T> clamp;
    private Setting<Boolean> gate;
    private boolean defaultOnMalformed;
    private volatile T value;
    private @Nullable Consumer<T> listener;

    private Setting(
            String category,
            String key,
            T def,
            Function<JsonElement, T> read,
            Function<T, ? extends JsonElement> write,
            UnaryOperator<T> clamp) {
        this.category = category;
        this.key = key;
        this.def = def;
        this.value = def;
        this.read = read;
        this.write = write;
        this.clamp = clamp;
    }

    public static Setting<Boolean> bool(String category, String key, boolean def) {
        return new Setting<>(category, key, def, JsonElement::getAsBoolean, JsonPrimitive::new, v -> v);
    }

    /**
     * A module switch: {@code modules.<id>.enabled} in the file ({@code id} is {@code drtcompanion:<module>[/<part>]}). A
     * malformed entry falls back to the default.
     */
    public static Setting<Boolean> moduleSwitch(String id, boolean def) {
        return new Setting<>(
                        "modules",
                        id,
                        def,
                        e -> e.getAsJsonObject().get("enabled").getAsBoolean(),
                        v -> {
                            JsonObject o = new JsonObject();
                            o.addProperty("enabled", v);
                            return o;
                        },
                        v -> v)
                .resetOnMalformed();
    }

    public static Setting<Integer> integer(String category, String key, int def) {
        return integer(category, key, def, Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    /** An int clamped to {@code lo..hi} whenever it is read from the file or set. */
    public static Setting<Integer> integer(String category, String key, int def, int lo, int hi) {
        return new Setting<>(
                category, key, def, JsonElement::getAsInt, JsonPrimitive::new, v -> Math.max(lo, Math.min(hi, v)));
    }

    /** A float, stored in the file as a double (widened as it always was). */
    public static Setting<Float> decimal(String category, String key, float def) {
        return new Setting<>(
                category, key, def, e -> (float) e.getAsDouble(), v -> new JsonPrimitive((double) v), v -> v);
    }

    public static Setting<String> string(String category, String key, String def) {
        return new Setting<>(category, key, def, JsonElement::getAsString, JsonPrimitive::new, v -> v);
    }

    /**
     * Module gating: while {@code gate} is off, {@link #get()} answers false and the stored value stays as it is (the
     * settings page shows it through {@link #stored()}). Only for boolean settings.
     */
    public Setting<T> gatedBy(Setting<Boolean> gate) {
        this.gate = gate;
        return this;
    }

    /** Calls {@code l} with the new value whenever the value changes (by {@link #set} or a re-read of the file). */
    public Setting<T> onChange(Consumer<T> l) {
        this.listener = l;
        return this;
    }

    private void changed(T before) {
        if (listener != null && !Objects.equals(before, value)) listener.accept(value);
    }

    /** The setting this one is gated by, or null. */
    public @Nullable Setting<Boolean> gate() {
        return gate;
    }

    /** A malformed value falls back to the default instead of the last good value (the module switches). */
    public Setting<T> resetOnMalformed() {
        this.defaultOnMalformed = true;
        return this;
    }

    @SuppressWarnings("unchecked")
    public T get() {
        if (gate != null && !gate.on()) return (T) Boolean.FALSE;
        return forcedOff() ? (T) Boolean.FALSE : value;
    }

    /** A module switch that is on in the file and not held off for the session (safe mode, a bisect step). */
    private boolean on() {
        return value instanceof Boolean b && b && !forcedOff();
    }

    private boolean forcedOff() {
        return "modules".equals(category) && ModuleOverlay.off(key);
    }

    /** The stored value, before module gating. */
    public T stored() {
        return value;
    }

    /** Sets the value in memory and in the file's JSON (the caller saves). */
    public void set(T v) {
        T c = clamp.apply(v);
        CompanionConfig.cat(category).add(key, write.apply(c));
        T before = value;
        value = c;
        changed(before);
    }

    @Override
    public String category() {
        return category;
    }

    @Override
    public String key() {
        return key;
    }

    /** Re-reads the value from the file; a missing key is written back (with the last good value, as gating left it). */
    void sync() {
        JsonObject o = CompanionConfig.cat(category);
        T last = defaultOnMalformed ? def : get(); // the gated value, as the old static field held it
        if (!o.has(key)) o.add(key, write.apply(last));
        T before = value;
        try {
            value = clamp.apply(read.apply(o.get(key)));
        } catch (Exception e) {
            value = last;
        }
        boolean was = syncing;
        syncing = true;
        try {
            changed(before);
        } finally {
            syncing = was;
        }
    }

    private static boolean syncing;

    /** Whether a {@link #onChange} listener is being called for a re-read of the file (not for a {@link #set}). */
    public static boolean syncing() {
        return syncing;
    }

    /** The value the setting has before any file sets it (tests that need a process-fresh state). */
    T defaultValue() {
        return def;
    }

    /** Puts the in-memory value back without touching the file (tests that load a config). */
    void restore(Object saved) {
        @SuppressWarnings("unchecked")
        T v = (T) saved;
        value = v;
    }
}
