package com.drtheory.companion.feature.shopping.markers.api;

import com.drtheory.companion.core.text.Parse;
import com.drtheory.companion.feature.shopping.ShopCatalog;
import com.drtheory.companion.feature.shopping.ShopCategory;
import com.drtheory.companion.feature.shopping.ShopItem;
import com.drtheory.companion.feature.shopping.ShopKinds;
import com.drtheory.companion.feature.shopping.ShopMark;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * A flag (D3): a category plus optional filters. An empty set means "any"; a null {@code maxPrice} means no limit (an item with no
 * price then never matches a price limit). {@code kinds} are gear kinds ({@link ShopKinds#GEAR}); {@code minLevel} / {@code maxLevel} bound
 * {@code dr:level} (0 = no bound; an item without a level then never matches); {@code marks} are all required. Immutable; persisted as JSON
 * ({@link #toJson} / {@link #fromJson}).
 */
public record ShopFlag(
        ShopCategory category,
        Set<Integer> tiers,
        Set<String> rarities,
        Set<String> subtypes,
        Variant variant,
        Integer maxPrice,
        Set<FishVariant> fishVariants,
        Cooking cooking,
        Set<String> kinds,
        int minLevel,
        int maxLevel,
        Set<ShopMark> marks) {

    /** A fish comes Plain, "of Agility" (speed) or "of Luck" (loot): {@code dr:fish_buff} absent / AGILITY / LUCK. */
    public enum FishVariant {
        PLAIN("Plain"),
        AGILITY("Agility"),
        LUCK("Luck");

        public final String label;

        FishVariant(String label) {
            this.label = label;
        }

        /** The variant of a {@code dr:fish_buff} value; null for a buff this version does not know. */
        public static FishVariant of(String buff) {
            if (buff == null || buff.isEmpty()) return PLAIN;
            for (FishVariant v : values()) if (v.name().equalsIgnoreCase(buff)) return v;
            return null;
        }
    }

    /** Raw or cooked fish ({@code dr:fish_cooked}). */
    public enum Cooking {
        ANY("Any"),
        RAW("Raw"),
        COOKED("Cooked");

        public final String label;

        Cooking(String label) {
            this.label = label;
        }

        public boolean matches(ShopItem it) {
            return this == ANY || (this == COOKED) == it.cooked();
        }
    }

    /** Normal = neither chaotic nor transcended; Chaotic and Transcended each match the items that carry the flag. */
    public enum Variant {
        ANY("Any"),
        NORMAL("Normal"),
        CHAOTIC("Chaotic"),
        TRANSCENDED("Transcended");

        public final String label;

        Variant(String label) {
            this.label = label;
        }

        public boolean matches(ShopItem it) {
            return switch (this) {
                case ANY -> true;
                case NORMAL -> it.normal();
                case CHAOTIC -> it.chaotic();
                case TRANSCENDED -> it.transcended();
            };
        }
    }

    public ShopFlag {
        tiers = tiers == null ? Set.of() : Set.copyOf(new TreeSet<Integer>(tiers));
        rarities = rarities == null ? Set.of() : Set.copyOf(rarities);
        subtypes = subtypes == null ? Set.of() : Set.copyOf(subtypes);
        variant = variant == null ? Variant.ANY : variant;
        fishVariants =
                fishVariants == null || fishVariants.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(fishVariants));
        cooking = cooking == null ? Cooking.ANY : cooking;
        kinds = kinds == null ? Set.of() : Set.copyOf(kinds);
        marks = marks == null || marks.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(marks));
    }

    /** A flag without the kind, level and mark filters. */
    public ShopFlag(
            ShopCategory category,
            Set<Integer> tiers,
            Set<String> rarities,
            Set<String> subtypes,
            Variant variant,
            Integer maxPrice,
            Set<FishVariant> fishVariants,
            Cooking cooking) {
        this(category, tiers, rarities, subtypes, variant, maxPrice, fishVariants, cooking, null, 0, 0, null);
    }

    /** A flag without the fish filters. */
    public ShopFlag(
            ShopCategory category,
            Set<Integer> tiers,
            Set<String> rarities,
            Set<String> subtypes,
            Variant variant,
            Integer maxPrice) {
        this(category, tiers, rarities, subtypes, variant, maxPrice, null, null);
    }

    /** A flag for a whole category, no filters. */
    public static ShopFlag of(ShopCategory category) {
        return new ShopFlag(category, null, null, null, Variant.ANY, null, null, null);
    }

    /** Whether an item of {@code actual} is under this flag's type: a Gear flag holds the named elite drops too, as the Shops tab's Gear does. */
    private boolean inCategory(ShopCategory actual) {
        return actual == category || (category == ShopCategory.GEAR && actual == ShopCategory.ELITE_DROPS);
    }

    public boolean matches(ShopItem it) {
        if (it == null || !inCategory(it.category())) return false;
        if (!tiers.isEmpty() && !tiers.contains(it.tier())) return false;
        if (!rarities.isEmpty() && (it.rarity() == null || !rarities.contains(it.rarity()))) return false;
        if (!subtypes.isEmpty() && (it.subtype() == null || !subtypes.contains(it.subtype()))) return false;
        if (!variant.matches(it)) return false;
        if (!fishVariants.isEmpty()) {
            FishVariant fv = FishVariant.of(it.buff());
            if (fv == null || !fishVariants.contains(fv)) return false;
        }
        if (!cooking.matches(it)) return false;
        if (!kinds.isEmpty() && (it.gearKind() == null || !kinds.contains(it.gearKind()))) return false;
        if (minLevel > 0 && it.level() < minLevel) return false;
        if (maxLevel > 0 && (it.level() == 0 || it.level() > maxLevel)) return false;
        for (ShopMark m : marks) if (!m.on(it)) return false;
        return maxPrice == null || (it.hasPrice() && it.price() <= maxPrice);
    }

    /** "Gear T5 Legendary · Chaotic · ≤ 50,000g". */
    public String label() {
        StringBuilder sb = new StringBuilder(category.label);
        if (!subtypes.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (String s : new TreeSet<String>(subtypes)) names.add(ShopCatalog.subtypeLabel(category, s));
            sb.append(' ').append(String.join("/", names));
        }
        if (!kinds.isEmpty()) {
            List<String> k = new ArrayList<>();
            for (ShopCatalog.Option o : ShopKinds.GEAR) if (kinds.contains(o.id())) k.add(o.label());
            sb.append(' ').append(String.join("/", k));
        }
        if (!tiers.isEmpty()) {
            List<String> t = new ArrayList<>();
            for (int i : new TreeSet<Integer>(tiers)) t.add("T" + i);
            sb.append(' ').append(String.join("/", t));
        }
        if (!rarities.isEmpty()) {
            List<String> r = new ArrayList<>();
            for (ShopCatalog.Option o : ShopCatalog.RARITY_OPTIONS) if (rarities.contains(o.id())) r.add(o.label());
            sb.append(' ').append(String.join("/", r));
        }
        if (!fishVariants.isEmpty()) {
            List<String> f = new ArrayList<>();
            for (FishVariant v : FishVariant.values()) if (fishVariants.contains(v)) f.add(v.label);
            sb.append(' ').append(String.join("/", f));
        }
        if (cooking != Cooking.ANY) sb.append(" · ").append(cooking.label);
        if (minLevel > 0 || maxLevel > 0)
            sb.append(" · Lv ")
                    .append(
                            minLevel > 0 && maxLevel > 0
                                    ? minLevel + "-" + maxLevel
                                    : minLevel > 0 ? "≥ " + minLevel : "≤ " + maxLevel);
        for (ShopMark m : ShopMark.values())
            if (marks.contains(m)) sb.append(" · ").append(m.label);
        if (variant != Variant.ANY) sb.append(" · ").append(variant.label);
        if (maxPrice != null)
            sb.append(" · ≤ ")
                    .append(NumberFormat.getIntegerInstance(Locale.US).format(maxPrice))
                    .append('g');
        return sb.toString();
    }

    /** {@link #label} with the max price's gem amount in green; the rest keeps {@code base}, a colour code to return to ("§f"). */
    public String coloured(String base) {
        String l = label();
        int i = l.lastIndexOf(" · ≤ ");
        return i < 0 || maxPrice == null ? base + l : base + l.substring(0, i) + " · §a≤ " + l.substring(i + 5) + base;
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("category", category.name());
        if (!tiers.isEmpty()) {
            JsonArray a = new JsonArray();
            for (int t : new TreeSet<Integer>(tiers)) a.add(t);
            o.add("tiers", a);
        }
        strings(o, "rarities", rarities);
        strings(o, "subtypes", subtypes);
        if (variant != Variant.ANY) o.addProperty("variant", variant.name());
        if (!fishVariants.isEmpty()) {
            JsonArray a = new JsonArray();
            for (FishVariant v : FishVariant.values()) if (fishVariants.contains(v)) a.add(v.name());
            o.add("fishVariants", a);
        }
        if (cooking != Cooking.ANY) o.addProperty("cooking", cooking.name());
        strings(o, "kinds", kinds);
        if (minLevel > 0) o.addProperty("minLevel", minLevel);
        if (maxLevel > 0) o.addProperty("maxLevel", maxLevel);
        if (!marks.isEmpty()) {
            JsonArray a = new JsonArray();
            for (ShopMark m : ShopMark.values()) if (marks.contains(m)) a.add(m.name());
            o.add("marks", a);
        }
        if (maxPrice != null) o.addProperty("maxPrice", maxPrice);
        return o;
    }

    private static void strings(JsonObject o, String key, Set<String> v) {
        if (v.isEmpty()) return;
        JsonArray a = new JsonArray();
        for (String s : new TreeSet<String>(v)) a.add(s);
        o.add(key, a);
    }

    /** Null when the category is unknown (a flag from a newer version). Unknown variants read as Any, unknown fish variants are dropped. */
    public static ShopFlag fromJson(JsonObject o) {
        if (o == null || !o.has("category")) return null;
        ShopCategory c = ShopCategory.byName(o.get("category").getAsString());
        if (c == null) return null;
        Set<Integer> tiers = new TreeSet<>();
        if (o.has("tiers")) for (JsonElement e : o.getAsJsonArray("tiers")) tiers.add(e.getAsInt());
        Variant v = Variant.ANY;
        if (o.has("variant")) {
            v = Parse.enumOf(Variant.class, o.get("variant").getAsString()).orElse(v);
        }
        Set<FishVariant> fish = EnumSet.noneOf(FishVariant.class);
        for (String n : readStrings(o, "fishVariants")) {
            Parse.enumOf(FishVariant.class, n).ifPresent(fish::add);
        }
        Cooking cook = Cooking.ANY;
        if (o.has("cooking")) {
            cook = Parse.enumOf(Cooking.class, o.get("cooking").getAsString()).orElse(cook);
        }
        return new ShopFlag(
                c,
                tiers,
                readStrings(o, "rarities"),
                readStrings(o, "subtypes"),
                v,
                o.has("maxPrice") && !o.get("maxPrice").isJsonNull()
                        ? o.get("maxPrice").getAsInt()
                        : null,
                fish,
                cook,
                readStrings(o, "kinds"),
                o.has("minLevel") ? o.get("minLevel").getAsInt() : 0,
                o.has("maxLevel") ? o.get("maxLevel").getAsInt() : 0,
                readMarks(o));
    }

    private static Set<ShopMark> readMarks(JsonObject o) {
        Set<ShopMark> out = EnumSet.noneOf(ShopMark.class);
        for (String n : readStrings(o, "marks")) Parse.enumOf(ShopMark.class, n).ifPresent(out::add);
        return out;
    }

    private static Set<String> readStrings(JsonObject o, String key) {
        Set<String> out = new TreeSet<>();
        if (o.has(key)) for (JsonElement e : o.getAsJsonArray(key)) out.add(ShopKinds.current(e.getAsString()));
        return out;
    }
}
