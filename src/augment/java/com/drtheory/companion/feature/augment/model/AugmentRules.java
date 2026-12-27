package com.drtheory.companion.feature.augment.model;

import com.drtheory.companion.core.domain.StatNames;
import com.drtheory.companion.core.rules.TargetSets;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The target rule sets of the Augment panel (pure). Up to {@value #SETS} sets ("Set 1" ... "Set 5"), each with a target
 * rarity per bonus-stat key ("dr:execute" -> 3 = rare or better) and the mandatory ones (red). A run stops when ANY set
 * is satisfied, e.g. Set 1 ACC + CRIT, Set 2 ACC + PIERCING. One set is being edited at a time.
 */
public final class AugmentRules {

    public static final int SETS = TargetSets.SETS;

    private final TargetSets<Integer> sets = new TargetSets<>();
    private int active;

    /** The set being edited (the panel's tab). */
    public int active() {
        return active;
    }

    /** The edited set's targets: stat key to the lowest rarity that counts. */
    public Map<String, Integer> targets() {
        return sets.targets(active);
    }

    /** The edited set's mandatory stat keys. */
    public Set<String> must() {
        return sets.must(active);
    }

    public Map<String, Integer> targets(int set) {
        return sets.targets(set);
    }

    public Set<String> must(int set) {
        return sets.must(set);
    }

    /** Switches the edited set. */
    public void select(int i) {
        active = i;
    }

    /** The sets and the edited one as JSON (the remembered setup of an item). */
    public JsonObject toJson() {
        JsonObject o = sets.toJson(JsonPrimitive::new);
        o.addProperty("active", active);
        return o;
    }

    /** Replaces the sets with what {@link #toJson()} wrote; a rarity outside 1..6 is dropped. */
    public void fromJson(JsonObject in) {
        sets.fromJson(in, e -> {
            int v = e.getAsInt();
            return v >= 1 && v <= 6 ? v : null;
        });
        JsonElement a = in.get("active");
        active = 0;
        if (a != null && a.isJsonPrimitive()) {
            try {
                active = Math.max(0, Math.min(SETS - 1, a.getAsInt()));
            } catch (NumberFormatException e) {
                // a hand-edited value: the first set stays
            }
        }
    }

    /** Empties every set and goes back to the first (another item came into the smith). */
    public void clear() {
        sets.clear();
        select(0);
    }

    /**
     * One set: every red target, plus one of its other targets when it has any ("vs. MONSTERS, and ACCURACY or
     * PIERCING"); without red rows, any one target. Empty sets never match.
     */
    public static boolean setMet(Map<String, Integer> targets, Set<String> must, Map<String, Integer> a) {
        return TargetSets.setMet(targets, must, (key, rarity) -> a.getOrDefault(key, 0) >= rarity);
    }

    /** The first rule set the augments {@code a} satisfy, or -1. */
    public int metSet(Map<String, Integer> a) {
        return sets.metSet((key, rarity) -> a.getOrDefault(key, 0) >= rarity);
    }

    /** Whether any set has a target. */
    public boolean anyTargets() {
        return sets.anyTargets();
    }

    /** Every set's targets merged (lowest rarity per stat): the log's "targets", what the Augments tab counts. */
    public Map<String, Integer> allTargets() {
        return sets.merged(Math::min);
    }

    /** Mandatory rows that also have a rarity picked, over all sets: a red box alone is not a rule. */
    public List<String> effectiveMust() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < SETS; i++)
            for (String k : sets.must(i)) if (sets.targets(i).containsKey(k) && !out.contains(k)) out.add(k);
        return out;
    }

    /** "Set 1: ACCURACY Rare + CRITICAL HIT Rare | Set 2: ..." for the log / Augments tab. */
    public String describe() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < SETS; i++) {
            if (sets.targets(i).isEmpty()) continue;
            if (b.length() > 0) b.append(" | ");
            b.append("Set ").append(i + 1).append(": ");
            boolean first = true;
            for (Map.Entry<String, Integer> e : sets.targets(i).entrySet()) {
                if (!first) b.append(" + ");
                first = false;
                int r = AugmentRarity.clamp(e.getValue());
                b.append(sets.must(i).contains(e.getKey()) ? "!" : "")
                        .append(StatNames.label(e.getKey()))
                        .append(' ')
                        .append(AugmentRarity.name(r));
            }
        }
        return b.toString();
    }

    /** The red box of {@code key} in the edited set was clicked. */
    public void toggleMust(String key) {
        if (!must().remove(key)) must().add(key); // only counts once that row also has a rarity picked
    }

    /** Rarity {@code rar} of {@code key} was clicked in the edited set: a selected one clears (and its red box too). */
    public void toggleTarget(String key, int rar) {
        if (targets().getOrDefault(key, 0) == rar) {
            targets().remove(key);
            must().remove(key);
        } else targets().put(key, rar);
    }

    /** The hit key {@code t:<stat key>:<rarity>} (the stat key holds a colon itself) of a rarity radio was clicked. */
    public void clickTarget(String hitKey) {
        String[] p = hitKey.split(":");
        toggleTarget(p[1] + ":" + p[2], Integer.parseInt(p[3]));
    }

    /** Every set's targets (for the odds of any set). */
    public List<Map<String, Integer>> allTargetSets() {
        List<Map<String, Integer>> out = new ArrayList<>(SETS);
        for (int i = 0; i < SETS; i++) out.add(sets.targets(i));
        return out;
    }

    /** Every set's mandatory keys. */
    public List<Set<String>> allMustSets() {
        List<Set<String>> out = new ArrayList<>(SETS);
        for (int i = 0; i < SETS; i++) out.add(sets.must(i));
        return out;
    }
}
