package com.drtheory.companion.core.wipe;

import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The wipes the player entered, in {@code wipes.json} of the data folder: {@code {"version":1,"wipes":[{"id","date","name",
 * "archived":{"at","from","to","counts"}}]}}. The file goes through {@link JsonStore} and {@link Schema} like the other object files.
 * Every change reads and rewrites the file under one lock, so the screen and a running move never overwrite each other.
 */
public final class Wipes {

    public static final String FILE = "wipes.json";
    public static final Schema SCHEMA = Schema.of(1);
    public static final int MAX_NAME = 48;

    private static final Object LOCK = new Object();

    private static final JsonStore<List<Wipe>> STORE =
            JsonStore.of(Wipes::parse, Wipes::render, ArrayList<Wipe>::new).versioned(SCHEMA);

    /** The outcome of a change that can be refused: the new wipe, or the reason. */
    public record Added(Optional<Wipe> wipe, String error) {}

    private Wipes() {}

    private static File file(File dir) {
        return DataLayout.live(dir, FILE);
    }

    private static List<Wipe> parse(String text) {
        List<Wipe> out = new ArrayList<>();
        JsonObject o = JsonParser.parseString(text).getAsJsonObject();
        if (!o.has("wipes")) return out;
        for (JsonElement e : o.getAsJsonArray("wipes")) {
            JsonObject w = e.getAsJsonObject();
            Wipe.Archived arch = null;
            if (w.has("archived") && w.get("archived").isJsonObject()) {
                JsonObject a = w.getAsJsonObject("archived");
                Map<String, Integer> counts = new LinkedHashMap<>();
                if (a.has("counts"))
                    for (Map.Entry<String, JsonElement> c :
                            a.getAsJsonObject("counts").entrySet())
                        counts.put(c.getKey(), c.getValue().getAsInt());
                long from = a.has("from") ? a.get("from").getAsLong() : Wipe.Archived.NO_BOUND;
                arch = new Wipe.Archived(
                        a.get("at").getAsLong(), from, a.get("to").getAsLong(), counts);
            }
            out.add(new Wipe(
                    w.get("id").getAsString(),
                    LocalDate.parse(w.get("date").getAsString()),
                    w.get("name").getAsString(),
                    arch));
        }
        out.sort(Comparator.comparing(Wipe::date).thenComparing(Wipe::id));
        return out;
    }

    private static String render(List<Wipe> wipes) {
        JsonObject o = SCHEMA.header();
        JsonArray a = new JsonArray();
        for (Wipe w : wipes) {
            JsonObject j = new JsonObject();
            j.addProperty("id", w.id());
            j.addProperty("date", w.date().toString());
            j.addProperty("name", w.name());
            if (w.archived() != null) {
                JsonObject ar = new JsonObject();
                ar.addProperty("at", w.archived().at());
                if (w.archived().from() != Wipe.Archived.NO_BOUND)
                    ar.addProperty("from", w.archived().from());
                ar.addProperty("to", w.archived().to());
                JsonObject counts = new JsonObject();
                new java.util.TreeMap<>(w.archived().counts()).forEach(counts::addProperty);
                ar.add("counts", counts);
                j.add("archived", ar);
            }
            a.add(j);
        }
        o.add("wipes", a);
        return com.drtheory.companion.core.io.Gsons.PRETTY.toJson(o);
    }

    /** Every wipe, oldest start first; empty when there is no file. */
    public static List<Wipe> read(File dir) {
        synchronized (LOCK) {
            return new ArrayList<>(STORE.load(file(dir)));
        }
    }

    private static void write(File dir, List<Wipe> wipes) {
        STORE.save(file(dir), wipes);
    }

    /** The archived wipes, newest start first (the order the lists show them). */
    public static List<Wipe> archived(File dir) {
        List<Wipe> out = new ArrayList<>();
        for (Wipe w : read(dir)) if (w.isArchived()) out.add(w);
        out.sort(Comparator.comparing(Wipe::date).thenComparing(Wipe::id).reversed());
        return out;
    }

    /**
     * Adds a wipe. Refused when the name is blank, when another wipe has that date, or when the date is inside the span of an
     * archived wipe (restore that wipe first): its rows have already been moved, so the new cut-off would split it in two.
     */
    public static Added add(File dir, LocalDate date, String name, ZoneId zone) {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty()) return new Added(Optional.empty(), "Give the wipe a name");
        if (n.length() > MAX_NAME) n = n.substring(0, MAX_NAME);
        synchronized (LOCK) {
            List<Wipe> all = read(dir);
            long at = date.atStartOfDay(zone).toInstant().toEpochMilli();
            for (Wipe w : all) {
                if (w.date().equals(date)) return new Added(Optional.empty(), "A wipe already has the date " + date);
                if (w.isArchived()
                        && at >= w.archived().from()
                        && at < w.archived().to())
                    return new Added(
                            Optional.empty(),
                            "That date is inside the archived wipe \"" + w.name() + "\": restore it first");
            }
            String base = "w" + date.toString().replace("-", "");
            String id = base;
            for (int i = 2; ids(all).contains(id); i++) id = base + "-" + i;
            Wipe added = new Wipe(id, date, n, null);
            all.add(added);
            all.sort(Comparator.comparing(Wipe::date).thenComparing(Wipe::id));
            write(dir, all);
            return new Added(Optional.of(added), "");
        }
    }

    private static List<String> ids(List<Wipe> all) {
        return all.stream().map(Wipe::id).toList();
    }

    /** Deletes a wipe entry that holds no rows; false when it is unknown or still has archived rows (restore it first). */
    public static boolean remove(File dir, String id) {
        synchronized (LOCK) {
            List<Wipe> all = read(dir);
            Wipe w = find(all, id);
            if (w == null || (w.isArchived() && w.archived().total() > 0)) return false;
            all.remove(w);
            write(dir, all);
            return true;
        }
    }

    /** Sets or clears (null) what a wipe has archived; false when the wipe is unknown. */
    static boolean setArchived(File dir, String id, Wipe.Archived archived) {
        synchronized (LOCK) {
            List<Wipe> all = read(dir);
            Wipe w = find(all, id);
            if (w == null) return false;
            all.set(all.indexOf(w), new Wipe(w.id(), w.date(), w.name(), archived));
            write(dir, all);
            return true;
        }
    }

    static Wipe find(List<Wipe> all, String id) {
        for (Wipe w : all) if (w.id().equals(id)) return w;
        return null;
    }

    /**
     * The span {@code [from, to)} (epoch ms) of {@code w} among {@code all}: the rows dated before its date ({@code to}), back to the
     * date of the previous wipe ({@code from}, inclusive; {@link Wipe.Archived#NO_BOUND} for the first wipe). An archived wipe keeps the
     * span it was archived with.
     */
    public static long[] range(List<Wipe> all, Wipe w, ZoneId zone) {
        if (w.archived() != null)
            return new long[] {w.archived().from(), w.archived().to()};
        long to = w.from(zone);
        long from = Wipe.Archived.NO_BOUND;
        for (Wipe o : all) {
            long s = o.from(zone);
            if (s < to && s > from) from = s;
        }
        return new long[] {from, to};
    }
}
