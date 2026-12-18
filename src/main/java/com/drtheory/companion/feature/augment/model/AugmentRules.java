package com.drtheory.companion.feature.augment.model;

import com.drtheory.companion.feature.augment.StatNames;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The target rule sets of the Augment panel (pure). Up to {@value #SETS} sets ("Set 1" ... "Set 5"), each with a target
 * rarity per bonus-stat key ("dr:execute" -> 3 = rare or better) and the mandatory ones (red). A run stops when ANY set
 * is satisfied, e.g. Set 1 ACC + CRIT, Set 2 ACC + PIERCING. One set is being edited at a time.
 */
public final class AugmentRules {

    public static final int SETS = 5;

    private final List<Map<String, Integer>> targets = new ArrayList<>();
    private final List<Set<String>> must = new ArrayList<>();
    private int active;

    public AugmentRules() {
        for (int i = 0; i < SETS; i++) {
            targets.add(new LinkedHashMap<>());
            must.add(new HashSet<>());
        }
    }

    /** The set being edited (the panel's tab). */
    public int active() {
        return active;
    }

    /** The edited set's targets: stat key to the lowest rarity that counts. */
    public Map<String, Integer> targets() {
        return targets.get(active);
    }

    /** The edited set's mandatory stat keys. */
    public Set<String> must() {
        return must.get(active);
    }

    public Map<String, Integer> targets(int set) {
        return targets.get(set);
    }

    public Set<String> must(int set) {
        return must.get(set);
    }

    /** Switches the edited set. */
    public void select(int i) {
        active = i;
    }

    /** Empties every set and goes back to the first (another item came into the smith). */
    public void clear() {
        for (int i = 0; i < SETS; i++) {
            targets.get(i).clear();
            must.get(i).clear();
        }
        select(0);
    }

    /**
     * One set: every red target, plus one of its other targets when it has any ("vs. MONSTERS, and ACCURACY or
     * PIERCING"); without red rows, any one target. Empty sets never match.
     */
    public static boolean setMet(Map<String, Integer> targets, Set<String> must, Map<String, Integer> a) {
        if (targets.isEmpty()) return false;
        boolean anyOther = false, otherHit = false;
        for (Map.Entry<String, Integer> e : targets.entrySet()) {
            boolean ok = a.getOrDefault(e.getKey(), 0) >= e.getValue();
            if (must.contains(e.getKey())) {
                if (!ok) return false;
            } // (targets only hold rows with a rarity)
            else {
                anyOther = true;
                otherHit |= ok;
            }
        }
        return !anyOther || otherHit;
    }

    /** The first rule set the augments {@code a} satisfy, or -1. */
    public int metSet(Map<String, Integer> a) {
        for (int i = 0; i < SETS; i++) if (setMet(targets.get(i), must.get(i), a)) return i;
        return -1;
    }

    /** Whether any set has a target. */
    public boolean anyTargets() {
        for (Map<String, Integer> t : targets) if (!t.isEmpty()) return true;
        return false;
    }

    /** Every set's targets merged (lowest rarity per stat): the log's "targets", what the Augments tab counts. */
    public Map<String, Integer> allTargets() {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map<String, Integer> t : targets)
            for (Map.Entry<String, Integer> e : t.entrySet()) out.merge(e.getKey(), e.getValue(), Math::min);
        return out;
    }

    /** Mandatory rows that also have a rarity picked, over all sets: a red box alone is not a rule. */
    public List<String> effectiveMust() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < SETS; i++)
            for (String k : must.get(i)) if (targets.get(i).containsKey(k) && !out.contains(k)) out.add(k);
        return out;
    }

    /** "Set 1: ACCURACY Rare + CRITICAL HIT Rare | Set 2: ..." for the log / Augments tab. */
    public String describe() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < SETS; i++) {
            if (targets.get(i).isEmpty()) continue;
            if (b.length() > 0) b.append(" | ");
            b.append("Set ").append(i + 1).append(": ");
            boolean first = true;
            for (Map.Entry<String, Integer> e : targets.get(i).entrySet()) {
                if (!first) b.append(" + ");
                first = false;
                int r = AugmentRarity.clamp(e.getValue());
                b.append(must.get(i).contains(e.getKey()) ? "!" : "")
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
        return List.copyOf(targets);
    }

    /** Every set's mandatory keys. */
    public List<Set<String>> allMustSets() {
        return List.copyOf(must);
    }
}
