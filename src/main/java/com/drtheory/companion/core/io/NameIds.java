package com.drtheory.companion.core.io;

import com.drtheory.companion.core.domain.Ids;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The id that goes next to a name in a player file (C.3 rule 2): {@link Ids#slug} of the name, in its own field, while the name keeps
 * its field and spelling. A name that has no characters the id rule allows ("" after the slug) gets no id: the name alone says what it
 * is. The id is written from the name every time, so a name edited later (a rename) never leaves a stale id behind; readers go on
 * reading the name.
 */
public final class NameIds {

    /** Adds {@code idField} (the slug of the string in {@code nameField}) right after the name; an existing id is replaced. */
    public static void put(JsonObject o, String nameField, String idField) {
        JsonElement name = o.get(nameField);
        if (name == null
                || !name.isJsonPrimitive()
                || !name.getAsJsonPrimitive().isString()) return;
        String id = Ids.slug(name.getAsString());
        if (id.isEmpty()) o.remove(idField);
        else o.addProperty(idField, id);
    }

    private NameIds() {}
}
