package com.drtheory.companion.core.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * One key of a {@link StateFile} that a feature keeps a live copy of (a helper's remembered setup). The feature writes through
 * {@link #write}; {@link #changed} tells it when the file's value is not what it last wrote or read (a new launch, another
 * character's folder bound), so it reloads instead of holding a stale copy. Pure apart from the file.
 */
public final class StateSlot {

    private final Supplier<StateFile> file;
    private final String key;
    private @Nullable String seen;

    public StateSlot(Supplier<StateFile> file, String key) {
        this.file = file;
        this.key = key;
    }

    /**
     * The file's value when it differs from the last one this slot read or wrote ({@link JsonNull} when the key is gone); null when
     * nothing changed. The first call after construction reports whatever the file holds.
     */
    public synchronized @Nullable JsonElement changed() {
        JsonElement now = file.get().element(key);
        String text = now == null ? "" : now.toString();
        if (text.equals(seen)) return null;
        boolean first = seen == null;
        seen = text;
        if (now == null) return first ? null : JsonNull.INSTANCE;
        return now;
    }

    /** Stores {@code value} and takes it as the copy the feature already has. */
    public synchronized void write(JsonElement value) {
        seen = value.toString();
        file.get().setElement(key, value);
    }

    /** Removes the key. */
    public synchronized void remove() {
        seen = "";
        file.get().remove(key);
    }
}
