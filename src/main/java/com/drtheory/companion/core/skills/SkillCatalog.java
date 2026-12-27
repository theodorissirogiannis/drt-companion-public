package com.drtheory.companion.core.skills;

import com.drtheory.companion.core.io.BundledJson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * DR's four class skill trees as a bundled fixed copy ({@code assets/drtcompanion/skills/trees.json}, written by
 * {@code scripts/skills/build_trees.py}): every node's class, kind, maximum level and description. The modules read the shared
 * knowledge from here; nothing is updated from the game. A missing or unreadable file gives an empty catalog. Pure.
 */
public final class SkillCatalog {

    /** The class names, in the order of the game's tabs. */
    public static final List<String> CLASSES = List.of("Rogue", "Reaver", "Warrior", "Paladin");

    private static final String PATH = "/assets/drtcompanion/skills/trees.json";

    /** One node: {@code kind} is "passive" or "modifier"; {@code max} is 1 for a modifier. */
    public record Entry(String name, String cls, String kind, int max, String description) {}

    /** One class ability (kind "ability" in the file): its class, DR's description and its cooldown in seconds. */
    public record AbilityEntry(String name, String cls, String description, int cooldownSeconds) {}

    private static final class Holder {
        static final SkillCatalog CATALOG = BundledJson.read(PATH, SkillCatalog::parse, new SkillCatalog(List.of()));
    }

    private final Map<String, Entry> byName;
    private final List<Entry> all;
    private final Map<String, AbilityEntry> abilities;

    SkillCatalog(List<Entry> entries) {
        this(entries, List.of());
    }

    SkillCatalog(List<Entry> entries, List<AbilityEntry> abilityEntries) {
        Map<String, AbilityEntry> ab = new LinkedHashMap<>();
        for (AbilityEntry a : abilityEntries) ab.putIfAbsent(a.name(), a);
        this.abilities = Collections.unmodifiableMap(ab);
        Map<String, Entry> m = new LinkedHashMap<>();
        for (Entry e : entries) m.putIfAbsent(e.name(), e);
        this.byName = Collections.unmodifiableMap(m);
        this.all = List.copyOf(m.values());
    }

    /** The catalog parsed from the text of a {@code trees.json}. */
    static SkillCatalog parse(String json) {
        JsonObject o = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
        JsonArray nodes = o.getAsJsonArray("nodes");
        List<Entry> out = new ArrayList<>();
        List<AbilityEntry> abilities = new ArrayList<>();
        for (JsonElement el : nodes) {
            JsonObject n = el.getAsJsonObject();
            if ("ability".equals(n.get("kind").getAsString())) {
                abilities.add(new AbilityEntry(
                        n.get("name").getAsString(),
                        n.get("class").getAsString(),
                        n.get("description").getAsString(),
                        n.get("cooldownSeconds").getAsInt()));
                continue;
            }
            out.add(new Entry(
                    n.get("name").getAsString(),
                    n.get("class").getAsString(),
                    n.get("kind").getAsString(),
                    n.get("max").getAsInt(),
                    n.get("description").getAsString()));
        }
        return new SkillCatalog(out, abilities);
    }

    /** The bundled catalog, read on first use. */
    public static SkillCatalog get() {
        return Holder.CATALOG;
    }

    List<Entry> entries() {
        return all;
    }

    /** The node of that name, or null when the catalog has none. */
    public static @Nullable Entry of(String name) {
        return get().byName.get(name);
    }

    /** The class tree of the node ("Rogue", "Reaver", "Warrior", "Paladin"), or null when the catalog has no such node. */
    public static @Nullable String classOf(String name) {
        Entry e = of(name);
        return e == null ? null : e.cls();
    }

    /** The nodes of one class tree, in the catalog's order (passives, then modifiers, by name). */
    public static List<Entry> nodes(String cls) {
        return get().all.stream().filter(e -> e.cls().equals(cls)).toList();
    }

    /** Every node of the four trees. */
    public static List<Entry> all() {
        return get().all;
    }

    /** The four class abilities (kind "ability": The Fast, Death's Grasp, Berserk, Divine Protection), not among {@link #all()}. */
    public static List<AbilityEntry> abilities() {
        return List.copyOf(get().abilities.values());
    }

    /** The class ability of that name (DR's spelling, "Death's Grasp"), or null when the catalog has none. */
    public static @Nullable AbilityEntry ability(String name) {
        return get().abilities.get(name);
    }

    /** The node whose buff-row setting key is {@code key} ({@link #passiveKey}), or null. */
    public static @Nullable Entry ofPassiveKey(String key) {
        for (Entry e : get().all) if (passiveKey(e.name()).equals(key)) return e;
        return null;
    }

    /** The setting key of a node's buff-row toggle: "The Furious" as "passiveTheFurious". */
    public static String passiveKey(String node) {
        StringBuilder b = new StringBuilder("passive");
        for (String w : node.split("[^A-Za-z0-9]+"))
            if (!w.isEmpty()) b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return b.toString();
    }
}
