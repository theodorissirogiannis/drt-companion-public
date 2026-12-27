package com.drtheory.companion.core.domain.orbing;

import com.drtheory.companion.core.domain.ItemTypes;
import com.drtheory.companion.core.io.BundledJson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * DR's bonus modifier rules (the lines in {@code dr:temp_modifiers}) as the orbing planner needs them, from the bundled
 * {@code orbing/planner.json}: the exclusive families (one element, one vs., one defence, one find per item, and at most one
 * of crushing/execute and of chain/impale; attributes stack), the line cap per rarity (Orbs of Alteration and Augmentation never go past it; only an Orb of Chaos adds one more),
 * the baseline weight and share of every type per item kind, and default orb and ore prices per tier. Pure; a missing or
 * broken file gives empty tables.
 */
public final class BonusRules {

    private static final String RESOURCE = "/assets/drtcompanion/orbing/planner.json";

    /** A modifier type of a kind: its relative integer draw weight (only ratios matter) and the chance it is on a legendary Alteration roll. */
    public record TypeWeight(String id, double weight, double share) {}

    private static volatile BonusRules loaded;

    private final Map<String, String> familyOf;
    private final Map<String, List<String>> families;
    private final Set<String> attributes;
    private final Map<String, Integer> caps;
    private final Map<String, Map<String, TypeWeight>> kinds;
    private final Map<String, Map<Integer, Double>> prices;

    private BonusRules(
            Map<String, List<String>> families,
            Set<String> attributes,
            Map<String, Integer> caps,
            Map<String, Map<String, TypeWeight>> kinds,
            Map<String, Map<Integer, Double>> prices) {
        this.families = families;
        this.attributes = attributes;
        this.caps = caps;
        this.kinds = kinds;
        this.prices = prices;
        Map<String, String> f = new HashMap<>();
        for (Map.Entry<String, List<String>> e : families.entrySet())
            for (String t : e.getValue()) f.put(t, e.getKey());
        this.familyOf = f;
    }

    /** The bundled rules (read once). */
    public static BonusRules get() {
        BonusRules r = loaded;
        if (r == null) {
            JsonObject o = BundledJson.object(RESOURCE);
            r = o == null ? empty() : parse(o);
            loaded = r;
        }
        return r;
    }

    static BonusRules empty() {
        return new BonusRules(Map.of(), Set.of(), Map.of(), Map.of(), Map.of());
    }

    /** The rules in a planner.json object. */
    public static BonusRules parse(JsonObject o) {
        Map<String, List<String>> fam = new LinkedHashMap<>();
        if (o.has("families"))
            for (Map.Entry<String, JsonElement> e :
                    o.getAsJsonObject("families").entrySet()) fam.put(e.getKey(), strings(e.getValue()));
        Set<String> attrs = new TreeSet<>(o.has("attributes") ? strings(o.get("attributes")) : List.of());
        Map<String, Integer> caps = new HashMap<>();
        if (o.has("caps"))
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("caps").entrySet())
                caps.put(e.getKey(), e.getValue().getAsInt());
        Map<String, Map<String, TypeWeight>> kinds = new LinkedHashMap<>();
        if (o.has("kinds"))
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("kinds").entrySet()) {
                Map<String, TypeWeight> ts = new LinkedHashMap<>();
                for (JsonElement te : e.getValue().getAsJsonObject().getAsJsonArray("types")) {
                    JsonObject t = te.getAsJsonObject();
                    String id = t.get("id").getAsString();
                    ts.put(
                            id,
                            new TypeWeight(
                                    id,
                                    t.get("weight").getAsDouble(),
                                    t.get("share").getAsDouble()));
                }
                kinds.put(e.getKey(), Collections.unmodifiableMap(ts));
            }
        Map<String, Map<Integer, Double>> prices = new HashMap<>();
        if (o.has("prices"))
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("prices").entrySet()) {
                Map<Integer, Double> byTier = new HashMap<>();
                for (Map.Entry<String, JsonElement> t :
                        e.getValue().getAsJsonObject().entrySet())
                    byTier.put(Integer.parseInt(t.getKey()), t.getValue().getAsDouble());
                prices.put(e.getKey(), byTier);
            }
        return new BonusRules(fam, attrs, caps, kinds, prices);
    }

    private static List<String> strings(JsonElement a) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : a.getAsJsonArray()) out.add(e.getAsString());
        return List.copyOf(out);
    }

    /** The exclusive family of a type ("element", "vs", "defence", "find"), or null (attributes and the rest stack freely). */
    public String family(String type) {
        return familyOf.get(type);
    }

    /**
     * The family of a type whose members a family affix can convert (element, vs., defence, find), or null: attributes, types
     * outside every family and the families without an affix (crushing/execute, chain/impale).
     */
    public String affixFamily(String type) {
        String fam = familyOf.get(type);
        return ItemTypes.familyAffix(fam) == null ? null : fam;
    }

    /** The exclusive families in file order. */
    public List<String> familyNames() {
        return List.copyOf(families.keySet());
    }

    /** The members of a family, empty for an unknown one. */
    public List<String> members(String family) {
        return families.getOrDefault(family, List.of());
    }

    /** Whether the type is one of the four attributes (they stack; a Proficient affix turns one into another). */
    public boolean attribute(String type) {
        return attributes.contains(type);
    }

    /** The four attributes. */
    public Set<String> attributes() {
        return attributes;
    }

    /** The most bonus lines Alteration rolls and Augmentation allows on a rarity; 0 for a mythic or an unknown rarity. */
    public int cap(String rarity) {
        return rarity == null ? 0 : caps.getOrDefault(rarity.toUpperCase(Locale.ROOT), 0);
    }

    /** The item kinds with baseline weights (SWORD, ...), in file order. */
    public List<String> kindNames() {
        return List.copyOf(kinds.keySet());
    }

    /** The baseline types of an item kind (SWORD, CHESTPLATE, ...) in weight order; empty for an unknown kind. */
    public Map<String, TypeWeight> types(String kind) {
        return kind == null ? Map.of() : kinds.getOrDefault(kind, Map.of());
    }

    /**
     * The chance (0 to 1) that the next line drawn on an item of {@code kind} that has the types {@code have} is {@code wanted}:
     * its weight over the weights of every type of the kind the item can still take (not one it has, and none of a family it
     * already has a member of); 0 when {@code wanted} cannot be drawn.
     */
    public double drawChance(String kind, Collection<String> have, String wanted) {
        Set<String> taken = new HashSet<>();
        for (String h : have) {
            taken.add(h);
            String f = familyOf.get(h);
            if (f != null) taken.addAll(families.get(f));
        }
        double total = 0, w = 0;
        for (TypeWeight t : types(kind).values()) {
            if (taken.contains(t.id())) continue;
            total += t.weight();
            if (t.id().equals(wanted)) w = t.weight();
        }
        return total == 0 ? 0 : w / total;
    }

    /** A default price per tier ("alteration", "augmentation", "nullification", "ore"); NaN when there is none. */
    public double price(String what, int tier) {
        Map<Integer, Double> m = prices.get(what);
        Double v = m == null ? null : m.get(tier);
        return v == null ? Double.NaN : v;
    }
}
