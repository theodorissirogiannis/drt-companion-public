package com.drtheory.companion.core.diag;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/**
 * Finding the module that causes a problem by halving, like VS Code's extension bisect. The suspects are the switched-on
 * modules in dependency order (a module after what it {@code requires} and its parent). Each step holds the last half of the
 * suspects off, a suffix that nothing outside it depends on, so the rest still has what it needs. "The problem is still there"
 * clears the held-off half (it stays off); "gone" makes that half the suspects. One suspect left is the answer, after at most
 * {@code ceil(log2 n)} questions. Pure: the graph comes in as arguments; nothing is switched here.
 *
 * @param suspects the modules still under suspicion, requirements first
 * @param keptOff modules already cleared that stay off while the search goes on
 * @param held the modules held off in the step being tested (keptOff and the last half of the suspects)
 * @param step the number of the question being asked, from 1
 */
public record Bisect(List<String> suspects, List<String> keptOff, List<String> held, int step) {

    /** Starts on the modules {@code on}; {@code deps} lists what each requires (its parent included). */
    public static Bisect start(Collection<String> on, Map<String, List<String>> deps) {
        List<String> order = order(on, deps);
        return next(order, List.of(), 0);
    }

    private static Bisect next(List<String> suspects, List<String> keptOff, int step) {
        if (suspects.size() <= 1) return new Bisect(suspects, keptOff, List.of(), step);
        List<String> held = new ArrayList<>(keptOff);
        held.addAll(suspects.subList(suspects.size() - suspects.size() / 2, suspects.size()));
        return new Bisect(suspects, keptOff, held, step + 1);
    }

    /** Whether the search has its answer (one suspect, or none when nothing was on). */
    public boolean done() {
        return suspects.size() <= 1;
    }

    /** The module found, or null when nothing was on. Only when {@link #done}. */
    public @Nullable String culprit() {
        return done() && !suspects.isEmpty() ? suspects.get(0) : null;
    }

    /** The modules the session holds off now: the step's, and none once the search is done or stopped. */
    public Set<String> off() {
        return done() ? Set.of() : new LinkedHashSet<>(held);
    }

    /** The next state after the player's answer to "is the problem still there?" in the current step. */
    public Bisect answer(boolean stillThere) {
        if (done()) return this;
        int half = suspects.size() / 2;
        List<String> prefix = suspects.subList(0, suspects.size() - half);
        List<String> suffix = suspects.subList(suspects.size() - half, suspects.size());
        if (stillThere) {
            List<String> kept = new ArrayList<>(keptOff);
            kept.addAll(suffix);
            return next(new ArrayList<>(prefix), kept, step);
        }
        return next(new ArrayList<>(suffix), keptOff, step);
    }

    /** {@code ids} sorted so every module comes after those it depends on among {@code ids} (ties and cycles broken by name). */
    static List<String> order(Collection<String> ids, Map<String, List<String>> deps) {
        Set<String> all = new TreeSet<>(ids);
        List<String> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String id : all) visit(id, all, deps, seen, out);
        return out;
    }

    private static void visit(
            String id, Set<String> all, Map<String, List<String>> deps, Set<String> seen, List<String> out) {
        if (!seen.add(id)) return;
        for (String d : new TreeSet<>(deps.getOrDefault(id, List.of())))
            if (all.contains(d)) visit(d, all, deps, seen, out);
        out.add(id);
    }

    /** The state as the small JSON file keeps it. */
    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("v", 1);
        o.addProperty("step", step);
        o.add("suspects", array(suspects));
        o.add("keptOff", array(keptOff));
        o.add("held", array(held));
        return o;
    }

    /** The state of a file; null when it is not one. */
    public static @Nullable Bisect fromJson(JsonElement e) {
        try {
            JsonObject o = e.getAsJsonObject();
            return new Bisect(
                    list(o.getAsJsonArray("suspects")),
                    list(o.getAsJsonArray("keptOff")),
                    list(o.getAsJsonArray("held")),
                    o.get("step").getAsInt());
        } catch (RuntimeException bad) {
            return null;
        }
    }

    private static JsonArray array(List<String> l) {
        JsonArray a = new JsonArray();
        l.forEach(a::add);
        return a;
    }

    private static List<String> list(JsonArray a) {
        List<String> l = new ArrayList<>();
        a.forEach(x -> l.add(x.getAsString()));
        return List.copyOf(l);
    }
}
