package com.drtheory.companion.core.rules;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The "any of {@value #SETS} target sets" engine shared by the orb planner and the augment panel (pure): each set maps a
 * row key to a target of type {@code V} (a percent, a rarity) and may mark rows as mandatory (red). A run stops when ANY
 * set is met; a set is met when every red row with a target is met and, if it has other rows, at least one of them is.
 * Empty sets never match. The value type and what "met" means for one row come from the caller.
 */
public final class TargetSets<V> {

    public static final int SETS = 5;

    /** Whether the row {@code key} meets its target {@code target}. */
    @FunctionalInterface
    public interface RowMet<V> {
        boolean test(String key, V target);
    }

    private final List<Map<String, V>> targets = new ArrayList<>(SETS);
    private final List<Set<String>> must = new ArrayList<>(SETS);

    public TargetSets() {
        for (int i = 0; i < SETS; i++) {
            targets.add(new LinkedHashMap<>());
            must.add(new HashSet<>());
        }
    }

    /** The live target map of {@code set}: row key to target, in insertion order. */
    public Map<String, V> targets(int set) {
        return targets.get(set);
    }

    /** The live mandatory row keys of {@code set} (a red box alone is no rule: see {@link #effectiveMust(int)}). */
    public Set<String> must(int set) {
        return must.get(set);
    }

    public boolean hasTargets(int set) {
        return !targets.get(set).isEmpty();
    }

    public boolean anyTargets() {
        for (Map<String, V> t : targets) if (!t.isEmpty()) return true;
        return false;
    }

    /** Empties every set. */
    public void clear() {
        for (int i = 0; i < SETS; i++) {
            targets.get(i).clear();
            must.get(i).clear();
        }
    }

    /** Rows not in {@code keys} are dropped from every set. */
    public void retain(Set<String> keys) {
        for (int i = 0; i < SETS; i++) {
            targets.get(i).keySet().retainAll(keys);
            must.get(i).retainAll(keys);
        }
    }

    /** The mandatory rows of {@code set} that also have a target. */
    public Set<String> effectiveMust(int set) {
        Set<String> s = new HashSet<>(must.get(set));
        s.retainAll(targets.get(set).keySet());
        return s;
    }

    /** Every row's target over all sets; {@code pick} chooses between two targets of one row (e.g. the lowest). */
    public Map<String, V> merged(BinaryOperator<V> pick) {
        Map<String, V> out = new LinkedHashMap<>();
        for (Map<String, V> t : targets)
            for (Map.Entry<String, V> e : t.entrySet()) out.merge(e.getKey(), e.getValue(), pick);
        return out;
    }

    /**
     * The sets as JSON, for the state files: {@code {"t": [{row: target, ...} x SETS], "m": [[row, ...] x SETS]}}. {@code write}
     * turns a target into its JSON value.
     */
    public JsonObject toJson(Function<V, JsonElement> write) {
        JsonObject out = new JsonObject();
        JsonArray t = new JsonArray(), m = new JsonArray();
        for (int i = 0; i < SETS; i++) {
            JsonObject row = new JsonObject();
            targets.get(i).forEach((k, v) -> row.add(k, write.apply(v)));
            t.add(row);
            JsonArray red = new JsonArray();
            for (String k : must.get(i)) red.add(k);
            m.add(red);
        }
        out.add("t", t);
        out.add("m", m);
        return out;
    }

    /**
     * Replaces every set with what {@link #toJson} wrote; a malformed part is skipped (the sets stay as far as they were read).
     * {@code read} gives null for a target it cannot read, which drops that row.
     */
    public void fromJson(JsonObject in, Function<JsonElement, V> read) {
        clear();
        JsonElement t = in.get("t"), m = in.get("m");
        if (t != null && t.isJsonArray())
            for (int i = 0; i < Math.min(SETS, t.getAsJsonArray().size()); i++) {
                JsonElement row = t.getAsJsonArray().get(i);
                if (!row.isJsonObject()) continue;
                for (Map.Entry<String, JsonElement> e : row.getAsJsonObject().entrySet()) {
                    V v;
                    try {
                        v = read.apply(e.getValue());
                    } catch (RuntimeException bad) {
                        continue;
                    }
                    if (v != null) targets.get(i).put(e.getKey(), v);
                }
            }
        if (m != null && m.isJsonArray())
            for (int i = 0; i < Math.min(SETS, m.getAsJsonArray().size()); i++) {
                JsonElement red = m.getAsJsonArray().get(i);
                if (!red.isJsonArray()) continue;
                for (JsonElement k : red.getAsJsonArray())
                    if (k.isJsonPrimitive() && targets.get(i).containsKey(k.getAsString()))
                        must.get(i).add(k.getAsString());
            }
    }

    /** Toggles {@code key} in the mandatory rows of {@code set}. */
    public void toggleMust(int set, String key) {
        if (!must.get(set).remove(key)) must.get(set).add(key);
    }

    /** Removes the target of {@code key} in {@code set} together with its red box. */
    public void remove(int set, String key) {
        targets.get(set).remove(key);
        must.get(set).remove(key);
    }

    /** One set: every red row with a target, plus one of its other rows when it has any; empty sets never match. */
    public static <V> boolean setMet(Map<String, V> targets, Set<String> must, RowMet<V> met) {
        if (targets.isEmpty()) return false;
        boolean anyOther = false, otherHit = false;
        for (Map.Entry<String, V> e : targets.entrySet()) {
            boolean ok = met.test(e.getKey(), e.getValue());
            if (must.contains(e.getKey())) {
                if (!ok) return false;
            } else {
                anyOther = true;
                otherHit |= ok;
            }
        }
        return !anyOther || otherHit;
    }

    /** The first set {@code met} satisfies, or -1. */
    public int metSet(RowMet<V> met) {
        for (int i = 0; i < SETS; i++) if (setMet(targets.get(i), must.get(i), met)) return i;
        return -1;
    }

    /** As {@link #metSet(RowMet)} over the rows {@code skip} does not accept; a set left with no row counts as met. */
    public int metSet(RowMet<V> met, Predicate<String> skip) {
        for (int i = 0; i < SETS; i++) {
            if (!hasTargets(i)) continue;
            Map<String, V> kept = new LinkedHashMap<>();
            for (Map.Entry<String, V> e : targets.get(i).entrySet())
                if (!skip.test(e.getKey())) kept.put(e.getKey(), e.getValue());
            if (kept.isEmpty()) return i;
            Set<String> red = effectiveMust(i);
            red.removeIf(skip);
            if (setMet(kept, red, met)) return i;
        }
        return -1;
    }
}
