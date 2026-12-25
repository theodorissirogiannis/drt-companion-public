package com.drtheory.companion.core.domain.world;

import com.drtheory.companion.core.io.BundledJson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * The Wiki's Item Ranges tab data: for every weapon class, armour slot and the crossbow, per tier and rarity, the min and
 * max of every stat and attribute at the tier's first and last level, as DR's advanced tooltip shows them. Built into the jar
 * (assets/drtcompanion/wiki/item_ranges.json, written by scripts/itemdb/build_item_stats.py from the items the mod recorded).
 * Pure data and its number formatting; {@code WikiRangeLines} writes the tab's text and
 * {@link WikiLevels} works out a base stat's bracket at any level. Attributes do not depend on the rarity or the item level, so a tier
 * holds them once, as one bracket.
 */
public final class WikiRanges {

    /** How a value was found: seen on an item of that level, between two seen levels, past the seen levels, or not at all. */
    public enum Basis {
        OBSERVED('o'),
        INTERPOLATED('i'),
        EXTRAPOLATED('e'),
        /** An augment line: the bracket of the attribute it adds. */
        DERIVED('d'),
        UNKNOWN('u');

        private final char code;

        Basis(char code) {
            this.code = code;
        }

        static Basis of(char c) {
            for (Basis b : values()) if (b.code == c) return b;
            return UNKNOWN;
        }
    }

    /**
     * One stat of a cell. {@code role} is base (DMG, HP, ARMOR, ENERGY REGEN), innate (fixed on the kind), attribute (the
     * random lines) or augment; {@code first} and {@code last} hold one [min, max] pair per part (DMG and ARMOR have two,
     * the lowest and highest roll), a null entry where the value is unknown; {@code items} is how many items it comes from.
     * A base stat that grows with the level (DMG, HP, ENERGY REGEN) also has the {@code decimals} of its values, the inner
     * levels {@code seen} on items and, for the seen levels the level rule misses, the brackets {@code seenAs} they showed.
     * An attribute or augment line is one bracket for the whole tier: {@code first} and {@code last} are the same pair.
     */
    public record Stat(
            String name,
            String role,
            List<double[]> first,
            List<double[]> last,
            Basis firstBasis,
            Basis lastBasis,
            int items,
            int decimals,
            int[] seen,
            Map<Integer, List<double[]>> seenAs) {}

    public record Rarity(String id, int items, List<Stat> stats) {}

    /** {@code knee}: the level where the min/max ratio of the base stats starts to move to the last level's. */
    public record Tier(
            int tier, int firstLevel, int lastLevel, int knee, List<Rarity> rarities, List<Stat> attributes) {}

    public record Kind(String id, String label, String group, List<Tier> tiers) {}

    public record Data(String generated, List<Kind> kinds) {}

    /** The range kind of a vanilla item id ("minecraft:diamond_sword" → SWORD; SHIELD for a shield), null for other items. */
    public static String kindOf(String itemId) {
        if (itemId == null) return null;
        String id = itemId.contains(":") ? itemId.substring(itemId.indexOf(':') + 1) : itemId;
        if (id.equals("crossbow") || id.equals("bow")) return "CROSSBOW";
        if (id.equals("shield")) return "SHIELD";
        if (id.endsWith("_sword")) return "SWORD";
        if (id.endsWith("_axe")) return "AXE";
        if (id.endsWith("_hoe")) return "SCYTHE";
        if (id.endsWith("_shovel") || id.equals("mace")) return "POLEARM";
        if (id.endsWith("_helmet")) return "HELMET";
        if (id.endsWith("_chestplate")) return "CHESTPLATE";
        if (id.endsWith("_leggings")) return "LEGGINGS";
        if (id.endsWith("_boots")) return "BOOTS";
        return null;
    }

    /** The rarities in DR's order. */
    public static final List<String> RARITIES = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY");

    private static Data data;

    public static synchronized Data data() {
        if (data != null) return data;
        // A broken resource leaves the tab empty rather than breaking the game.
        data = BundledJson.read(
                "/assets/drtcompanion/wiki/item_ranges.json", t -> parse(new StringReader(t)), new Data("", List.of()));
        return data;
    }

    public static List<Kind> kinds() {
        return data().kinds();
    }

    /** The kind with this id, or null. */
    public static Kind kind(String id) {
        for (Kind k : kinds()) if (k.id().equals(id)) return k;
        return null;
    }

    /** The cell of a kind, tier and rarity, or null when no item of it was seen. */
    public static Rarity cell(String kind, int tier, String rarity) {
        Kind k = kind(kind);
        if (k == null) return null;
        for (Tier t : k.tiers()) {
            if (t.tier() != tier) continue;
            for (Rarity r : t.rarities()) if (r.id().equals(rarity)) return r;
        }
        return null;
    }

    /** The tier of a kind, or null. */
    public static Tier tier(String kind, int tier) {
        Kind k = kind(kind);
        if (k == null) return null;
        for (Tier t : k.tiers()) if (t.tier() == tier) return t;
        return null;
    }

    public static Data parse(Reader r) {
        JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
        List<Kind> kinds = new ArrayList<>();
        for (JsonElement ke : root.getAsJsonArray("kinds")) {
            JsonObject k = ke.getAsJsonObject();
            List<Tier> tiers = new ArrayList<>();
            for (JsonElement te : k.getAsJsonArray("tiers")) {
                JsonObject t = te.getAsJsonObject();
                List<Rarity> rarities = new ArrayList<>();
                for (JsonElement re : t.getAsJsonArray("rarities")) {
                    JsonObject ro = re.getAsJsonObject();
                    List<Stat> stats = new ArrayList<>();
                    for (JsonElement se : ro.getAsJsonArray("stats")) stats.add(stat(se.getAsJsonObject()));
                    rarities.add(new Rarity(
                            ro.get("id").getAsString(), ro.get("items").getAsInt(), stats));
                }
                List<Stat> attributes = new ArrayList<>();
                for (JsonElement se : t.getAsJsonArray("attributes")) attributes.add(stat(se.getAsJsonObject()));
                tiers.add(new Tier(
                        t.get("tier").getAsInt(),
                        t.get("first").getAsInt(),
                        t.get("last").getAsInt(),
                        t.get("knee").getAsInt(),
                        rarities,
                        attributes));
            }
            kinds.add(new Kind(
                    k.get("id").getAsString(),
                    k.get("label").getAsString(),
                    k.get("group").getAsString(),
                    tiers));
        }
        return new Data(root.get("generated").getAsString(), kinds);
    }

    private static Stat stat(JsonObject s) {
        String b = s.get("b").getAsString();
        if (s.has("v")) {
            // an attribute or augment line: one bracket for the whole tier, held as the same pair at both ends
            List<double[]> v = pairs(s.getAsJsonArray("v"));
            Basis basis = Basis.of(b.charAt(0));
            return new Stat(
                    s.get("n").getAsString(),
                    s.get("r").getAsString(),
                    v,
                    v,
                    basis,
                    basis,
                    s.get("c").getAsInt(),
                    0,
                    new int[0],
                    Map.of());
        }
        return new Stat(
                s.get("n").getAsString(),
                s.get("r").getAsString(),
                pairs(s.getAsJsonArray("f")),
                pairs(s.getAsJsonArray("l")),
                Basis.of(b.charAt(0)),
                Basis.of(b.charAt(1)),
                s.get("c").getAsInt(),
                s.has("d") ? s.get("d").getAsInt() : 0,
                s.has("s") ? ints(s.getAsJsonArray("s")) : new int[0],
                s.has("x") ? seenAs(s.getAsJsonObject("x")) : Map.of());
    }

    private static int[] ints(JsonArray a) {
        int[] out = new int[a.size()];
        for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsInt();
        return out;
    }

    private static Map<Integer, List<double[]>> seenAs(JsonObject o) {
        Map<Integer, List<double[]>> out = new TreeMap<>();
        for (String level : o.keySet()) out.put(Integer.valueOf(level), pairs(o.getAsJsonArray(level)));
        return out;
    }

    private static List<double[]> pairs(JsonArray a) {
        List<double[]> out = new ArrayList<>();
        for (JsonElement e : a) {
            JsonArray p = e.getAsJsonArray();
            out.add(
                    p.get(0).isJsonNull() || p.get(1).isJsonNull()
                            ? null
                            : new double[] {p.get(0).getAsDouble(), p.get(1).getAsDouble()});
        }
        return out;
    }

    /** A number as DR writes it: whole numbers without a decimal point, otherwise up to two decimals ("12.83", "4.5"). */
    public static String num(double v) {
        if (v == Math.rint(v)) return Long.toString((long) v);
        String s = String.format(Locale.ROOT, "%.2f", v);
        return s.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    /** One value as the tooltip's bracket: "5", "515-538" or "16-17, 18-19"; "-" when unknown. */
    public static String range(List<double[]> parts) {
        if (parts.isEmpty()) return "-";
        List<String> out = new ArrayList<>();
        for (double[] p : parts) {
            if (p == null) return "-";
            out.add(p[0] == p[1] ? num(p[0]) : num(p[0]) + "-" + num(p[1]));
        }
        return String.join(", ", out);
    }

    private WikiRanges() {}
}
