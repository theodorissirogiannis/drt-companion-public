package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.domain.Fish;
import com.drtheory.companion.core.domain.ItemTypes;
import com.drtheory.companion.core.domain.Ores;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.core.io.BundledJson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The browse tree of the Shopping panel: per category the filters a flag can set (tiers, rarities, subtypes with display names, whether
 * Normal / Chaotic / Transcended applies). Fixed lists come from the plan (ores, fish, orbs, scrolls, tablet types, gear types); the
 * rest from the bundled wiki (elites, artifacts, trinkets, affixes, foods). Subtype ids are the {@code dr:*_type} values, so they
 * equal {@link ShopItem#subtype()}.
 */
public final class ShopCatalog {

    public record Option(String id, String label) {}

    /**
     * @param subtypeLabel what the subtype filter is called ("Ore", "Elite"…), null when the category has none
     * @param variants     whether Normal / Chaotic / Transcended is meaningful (equipment and artifacts)
     */
    public record Group(
            ShopCategory category,
            List<Integer> tiers,
            List<Option> rarities,
            List<Option> subtypes,
            String subtypeLabel,
            boolean variants) {}

    /** {@code data/shop_catalog.json}, read once: rarities, orb and tablet-reward options. */
    private static final JsonObject DATA = data();

    private static JsonObject data() {
        JsonObject o = BundledJson.object("/assets/drtcompanion/data/shop_catalog.json");
        return o != null ? o : new JsonObject();
    }

    private static List<Option> options(String key) {
        List<Option> out = new ArrayList<>();
        if (DATA.has(key))
            for (JsonElement e : DATA.getAsJsonArray(key)) {
                JsonObject o = e.getAsJsonObject();
                out.add(new Option(o.get("id").getAsString(), o.get("name").getAsString()));
            }
        return List.copyOf(out);
    }

    public static final List<Option> RARITY_OPTIONS = options("rarities");

    private static Map<String, Integer> oreTiers() {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Ores.Ore o : Ores.ORES) out.put(Ores.shopKey(o), o.tier());
        return out;
    }

    private static Map<String, Integer> fishTiers() {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String n : Fish.NAMES) out.put(n.toUpperCase(Locale.ROOT), Fish.tier(n));
        return out;
    }

    private static final List<Integer> T15 = List.of(1, 2, 3, 4, 5);

    /** Shop id → tier, in plan order: the core's ore and fish tables. */
    private static final Map<String, Integer> ORES = oreTiers();

    private static final Map<String, Integer> FISH = fishTiers();

    private static final List<Option> ORBS = options("orbs");
    private static final List<Option> TABLETS = options("tablets");

    private static Map<ShopCategory, Group> tree;

    /** Tier of an ore type when the lore has none; 0 when unknown. */
    public static int oreTier(String oreType) {
        return Ores.tierOfShopKey(oreType);
    }

    public static int fishTier(String fishType) {
        return Fish.tierOfShopKey(fishType);
    }

    /** Every category in panel order with its filters. */
    public static synchronized List<Group> tree() {
        if (tree == null) build();
        return List.copyOf(tree.values());
    }

    public static Group group(ShopCategory c) {
        tree();
        return tree.get(c);
    }

    /** Display name of a subtype id in a category; a prettified id when the catalog does not know it. */
    public static String subtypeLabel(ShopCategory c, String id) {
        Group g = group(c);
        if (g != null) for (Option o : g.subtypes()) if (o.id().equals(id)) return o.label();
        return prettify(id);
    }

    /** "LAPIS_LAZULI" → "Lapis Lazuli". */
    public static String prettify(String id) {
        StringBuilder sb = new StringBuilder();
        for (String w : id.toLowerCase(Locale.ROOT).split("_+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    private static synchronized void build() {
        Map<ShopCategory, Group> t = new EnumMap<>(ShopCategory.class);
        List<Option> five = RARITY_OPTIONS.subList(0, 5);
        List<Option> none = List.of();
        t.put(ShopCategory.ORES, new Group(ShopCategory.ORES, T15, none, tiered(ORES, " (T%d)"), "Ore", false));
        t.put(ShopCategory.FISH, new Group(ShopCategory.FISH, T15, none, tiered(FISH, " (T%d)"), "Fish", false));
        t.put(
                ShopCategory.GEAR,
                new Group(
                        ShopCategory.GEAR,
                        T15,
                        five,
                        List.of(
                                new Option("WEAPON", "Weapon"),
                                new Option("ARMOR", "Armor"),
                                new Option("CROSSBOW", "Crossbow"),
                                new Option("OFFHAND", "Offhand")),
                        "Type",
                        true));
        List<Option> elites = new ArrayList<>();
        for (WorldCatalog.EliteRef e : WorldCatalog.eliteRefs()) elites.add(new Option(e.id(), e.label()));
        t.put(ShopCategory.ELITE_DROPS, new Group(ShopCategory.ELITE_DROPS, T15, none, elites, "Elite", true));
        List<Option> arts = new ArrayList<>();
        for (JsonObject o : WorldCatalog.section("artifacts")) arts.add(new Option(id(name(o)), name(o)));
        t.put(ShopCategory.ARTIFACTS, new Group(ShopCategory.ARTIFACTS, T15, RARITY_OPTIONS, arts, "Ability", true));
        List<Option> tabs = new ArrayList<>();
        tabs.addAll(TABLETS);
        t.put(
                ShopCategory.TABLETS,
                new Group(ShopCategory.TABLETS, T15, RARITY_OPTIONS.subList(1, 6), tabs, "Reward", false));
        t.put(ShopCategory.TRINKETS, new Group(ShopCategory.TRINKETS, List.of(), five, trinkets(), "Effect", false));
        List<Option> orbs = new ArrayList<>();
        orbs.addAll(ORBS);
        t.put(ShopCategory.ORBS, new Group(ShopCategory.ORBS, T15, none, orbs, "Orb", false));
        t.put(
                ShopCategory.SCROLLS,
                new Group(
                        ShopCategory.SCROLLS,
                        T15,
                        none,
                        List.of(
                                new Option("SCROLL_WEAPON", "Enchant weapon"),
                                new Option("SCROLL_ARMOR", "Enchant armor"),
                                new Option("PROTECTION_SCROLL", "Protection")),
                        "Scroll",
                        false));
        t.put(ShopCategory.FOOD_POTIONS, new Group(ShopCategory.FOOD_POTIONS, T15, none, foods(), "Kind", false));
        t.put(
                ShopCategory.PROFESSIONS,
                new Group(
                        ShopCategory.PROFESSIONS,
                        T15,
                        none,
                        List.of(new Option("PICKAXE", "Pickaxe"), new Option("FISHING_SPEAR", "Fishing spear")),
                        "Tool",
                        false));
        t.put(
                ShopCategory.RIFT_INFERNAL,
                new Group(
                        ShopCategory.RIFT_INFERNAL,
                        T15,
                        none,
                        List.of(
                                new Option("RIFT_FRAGMENT", "Rift Fragment"),
                                new Option("RIFT_STONE", "Rift Stone"),
                                new Option("VOID_BEACON", "Void Beacon"),
                                new Option("INFERNAL_BEACON", "Infernal Beacon"),
                                new Option("INFERNAL_AURA", "Infernal Aura")),
                        "Item",
                        false));
        t.put(
                ShopCategory.TREASURE_SCROLLS,
                new Group(ShopCategory.TREASURE_SCROLLS, List.of(), none, none, null, false));
        t.put(ShopCategory.GEM_POUCHES, new Group(ShopCategory.GEM_POUCHES, T15, none, none, null, false));
        t.put(ShopCategory.SCRAPS, new Group(ShopCategory.SCRAPS, T15, none, none, null, false));
        List<Option> affixes = new ArrayList<>();
        for (JsonObject o : WorldCatalog.section("affixes")) {
            String n = name(o);
            affixes.add(new Option(ItemTypes.affixIdOf(n), n));
        }
        t.put(ShopCategory.AFFIXES, new Group(ShopCategory.AFFIXES, T15, none, affixes, "Affix", false));
        tree = t;
    }

    private static List<Option> tiered(Map<String, Integer> m, String fmt) {
        List<Option> out = new ArrayList<>();
        for (Map.Entry<String, Integer> e : m.entrySet())
            out.add(new Option(e.getKey(), prettify(e.getKey()) + String.format(fmt, e.getValue())));
        return out;
    }

    /** Trinket effects the wiki lists by a stat ("SHATTER: +8%") → {@code SHATTER_EPIC}; text-only effects are left to the rarity filter. */
    private static List<Option> trinkets() {
        List<Option> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (JsonObject o : WorldCatalog.section("trinkets")) {
            JsonArray fx = o.has("effects") ? o.getAsJsonArray("effects") : new JsonArray();
            if (fx.isEmpty()) continue;
            String e = fx.get(0).getAsString();
            int c = e.indexOf(':');
            if (c < 0) continue;
            String stat = e.substring(0, c);
            if (!stat.equals(stat.toUpperCase(Locale.ROOT)) || !stat.matches("[A-Z ]+")) continue;
            String rarity = o.has("rarity") ? o.get("rarity").getAsString() : "";
            String id = id(stat) + "_" + rarity.toUpperCase(Locale.ROOT);
            if (seen.add(id)) out.add(new Option(id, prettify(stat.replace(' ', '_')) + " (" + rarity + ")"));
        }
        return out;
    }

    /** Foods by {@code dr:food_type}, lingering potions by {@code dr:potion_type}, plus potions and rations by {@code dr:type}. */
    private static List<Option> foods() {
        List<Option> out = new ArrayList<>();
        out.add(new Option("POTION", "Elixir"));
        out.add(new Option("RATIONS", "Rations"));
        for (JsonObject o : WorldCatalog.section("foods")) {
            String n = name(o);
            if (n.startsWith("Exquisite Elixir") || n.endsWith("Rations")) continue;
            if (n.startsWith("Lingering ") && n.endsWith(" Potion")) {
                String p = n.substring("Lingering ".length(), n.length() - " Potion".length());
                out.add(new Option(id(p), "Lingering " + p));
            } else out.add(new Option(id(n), n));
        }
        return out;
    }

    private static String name(JsonObject o) {
        JsonElement e = o.get("name");
        return e == null ? "" : e.getAsString();
    }

    /** "Fan Of Knives" → "FAN_OF_KNIVES". */
    private static String id(String name) {
        return ItemTypes.idOf(name);
    }

    private ShopCatalog() {}
}
