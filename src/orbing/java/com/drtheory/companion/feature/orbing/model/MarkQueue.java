package com.drtheory.companion.feature.orbing.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The items marked for the Reforge, Divinity and Planner helpers, worked one at a time (pure). The first entry is the item the
 * helper works on; each is identified by its dupe id (so it is found again after a move) and keeps its name for messages.
 * {@link #advance} decides what happens when the current item is done; the module supplies what it sees in the inventory.
 */
public final class MarkQueue {

    /** The most items a queue holds. */
    public static final int MAX = 20;

    /** A marked item: its dupe id and its name when it was marked. */
    public record Entry(String dupe, String name) {}

    /** What {@link #add} did. */
    public enum Added {
        ADDED,
        DUPLICATE,
        FULL
    }

    /** What the inventory shows of a queued item. */
    public enum Seen {
        READY,
        CHAOSED,
        MISSING
    }

    /** The outcome of {@link #advance}: the item to work on (null when none), the items skipped and why, and the reason to pause. */
    public record Step(Entry next, List<String> notes, String pause) {

        /** The queue ran out: every item was done. */
        public boolean finished() {
            return next == null && pause.isEmpty();
        }
    }

    private final List<Entry> items = new ArrayList<>();

    public List<Entry> items() {
        return List.copyOf(items);
    }

    public int size() {
        return items.size();
    }

    /** The item being worked on, or null. */
    public Entry head() {
        return items.isEmpty() ? null : items.get(0);
    }

    /** Appends an item; the same dupe id twice, or a full queue, refuses. */
    public Added add(String dupe, String name) {
        for (Entry e : items) if (e.dupe().equals(dupe)) return Added.DUPLICATE;
        if (items.size() >= MAX) return Added.FULL;
        items.add(new Entry(dupe, name));
        return Added.ADDED;
    }

    public void remove(int index) {
        if (index >= 0 && index < items.size()) items.remove(index);
    }

    public void clear() {
        items.clear();
    }

    /**
     * The current item is done: drops it and walks on to the next one that can be worked on. A chaosed item (it cannot take orbs) is
     * dropped with a note; an item not in the inventory (moved, gone) or unreadable pauses the queue and stays the current item.
     */
    public Step advance(Function<Entry, Seen> probe) {
        if (!items.isEmpty()) items.remove(0);
        List<String> notes = new ArrayList<>();
        while (!items.isEmpty()) {
            Entry e = items.get(0);
            switch (probe.apply(e)) {
                case READY -> {
                    return new Step(e, notes, "");
                }
                case CHAOSED -> {
                    notes.add(e.name() + " is chaosed (it cannot take orbs), skipped");
                    items.remove(0);
                }
                case MISSING -> {
                    return new Step(e, notes, e.name() + " is not in the inventory");
                }
            }
        }
        return new Step(null, notes, "");
    }

    public JsonArray toJson() {
        JsonArray out = new JsonArray();
        for (Entry e : items) {
            JsonObject o = new JsonObject();
            o.addProperty("d", e.dupe());
            o.addProperty("n", e.name());
            out.add(o);
        }
        return out;
    }

    /** Replaces the queue with what {@link #toJson} wrote; entries that cannot be read are skipped. */
    public void fromJson(JsonElement in) {
        items.clear();
        if (in == null || !in.isJsonArray()) return;
        for (JsonElement el : in.getAsJsonArray()) {
            if (!el.isJsonObject() || items.size() >= MAX) continue;
            JsonObject o = el.getAsJsonObject();
            JsonElement d = o.get("d"), n = o.get("n");
            if (d == null || !d.isJsonPrimitive() || d.getAsString().isEmpty()) continue;
            add(d.getAsString(), n != null && n.isJsonPrimitive() ? n.getAsString() : "");
        }
    }
}
