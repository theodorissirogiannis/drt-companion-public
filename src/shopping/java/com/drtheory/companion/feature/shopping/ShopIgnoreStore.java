package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The ignored history keys, kept in {@code drt-companion/shops_ignored.json}. {@link #read} / {@link #write} are pure (tested). The file
 * goes through {@link JsonStore} and {@link Schema}: an older or unstamped file is read and kept once as {@code .v<N>.bak}, a newer one
 * is read as far as it goes and then left alone for the session, an unreadable one is kept as {@code .bad-<epoch>}.
 */
public final class ShopIgnoreStore {

    /** {@code shops_ignored.json}: {@code {"version":1,"keys":[...]}}. */
    public static final Schema SCHEMA = Schema.of(1);

    private static final JsonStore<Set<String>> STORE = JsonStore.of(
                    text -> {
                        Set<String> out = new LinkedHashSet<>();
                        JsonObject o = JsonParser.parseString(text).getAsJsonObject();
                        if (o.has("keys")) for (JsonElement e : o.getAsJsonArray("keys")) out.add(e.getAsString());
                        return out;
                    },
                    (Set<String> keys) -> {
                        JsonArray a = new JsonArray();
                        for (String k : keys) a.add(k);
                        JsonObject o = SCHEMA.header();
                        o.add("keys", a);
                        return o.toString();
                    },
                    () -> new LinkedHashSet<String>())
            .versioned(SCHEMA);

    public static Set<String> read(File f) {
        return f == null ? new LinkedHashSet<>() : STORE.load(f);
    }

    public static void write(File f, Set<String> keys) {
        try {
            STORE.save(f, keys);
        } catch (Exception err) {
            Failures.skipped("ShopIgnoreStore.write", err);
            // best effort, like the other logs
        }
    }

    private ShopIgnoreStore() {}
}
