package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.io.RowUpcasters;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/**
 * One line of {@code shops.jsonl}: an item seen in a shop at a new price / count / slot or a mark that it left the
 * shop ({@link #GONE}, no snbt). {@code key} is the tracking identity (see {@link ShopHistory#key}); {@code snbt} is the full stack so the
 * Shops tab can draw the icon and tooltip.
 */
public record ShopRow(
        boolean gone,
        long t,
        String owner,
        int slot,
        String name,
        String category,
        int tier,
        String rarity,
        String subtype,
        boolean chaotic,
        boolean transcended,
        boolean transmuted,
        boolean cooked,
        String elite,
        int price,
        int count,
        String uniqueId,
        String kindKey,
        String key,
        String snbt,
        boolean duplicated,
        int level,
        String gearKind) {

    /** A row without the duplicated mark, level and gear kind (they are read from the stored SNBT when it has them). */
    public ShopRow(
            boolean gone,
            long t,
            String owner,
            int slot,
            String name,
            String category,
            int tier,
            String rarity,
            String subtype,
            boolean chaotic,
            boolean transcended,
            boolean transmuted,
            boolean cooked,
            String elite,
            int price,
            int count,
            String uniqueId,
            String kindKey,
            String key,
            String snbt) {
        this(
                gone,
                t,
                owner,
                slot,
                name,
                category,
                tier,
                rarity,
                subtype,
                chaotic,
                transcended,
                transmuted,
                cooked,
                elite,
                price,
                count,
                uniqueId,
                kindKey,
                key,
                snbt,
                ShopKinds.duplicatedIn(snbt),
                ShopKinds.levelOf(snbt),
                gearKindOf(category, snbt));
    }

    private static String gearKindOf(String category, String snbt) {
        ShopCategory c = ShopCategory.byName(category);
        return c != null && ShopKinds.hasGearKind(c) ? ShopKinds.gearKind(ShopKinds.itemIdOf(snbt)) : null;
    }

    /** The marks the row's item carries, in badge order. */
    public List<ShopMark> marks() {
        List<ShopMark> out = new ArrayList<>();
        for (ShopMark m : ShopMark.values()) if (m.on(this)) out.add(m);
        return out;
    }

    /** "Chaosed", "Duplicated", "Transmuted", "Transcended", "Cooked" joined, or "". */
    public String variants() {
        StringBuilder b = new StringBuilder();
        for (ShopMark m : marks()) b.append(m.label).append(' ');
        if (cooked) b.append("Cooked ");
        return b.toString().trim();
    }

    /** The version of a row (key {@code v}, written first; a row without it is version 0). Version 0 and 1 have the same rows. */
    public static final RowUpcasters ROWS = new RowUpcasters("v", 1, 0, 0, List.of(o -> o));

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("v", ROWS.current());
        o.addProperty("e", gone ? "gone" : "item");
        o.addProperty("t", t);
        o.addProperty("owner", owner);
        o.addProperty("slot", slot);
        o.addProperty("name", name);
        o.addProperty("cat", category);
        o.addProperty("tier", tier);
        if (rarity != null) o.addProperty("rarity", rarity);
        if (subtype != null) o.addProperty("sub", subtype);
        if (chaotic) o.addProperty("chaotic", true);
        if (transcended) o.addProperty("transcended", true);
        if (transmuted) o.addProperty("transmuted", true);
        if (cooked) o.addProperty("cooked", true);
        if (elite != null) o.addProperty("elite", elite);
        o.addProperty("price", price);
        o.addProperty("count", count);
        if (uniqueId != null) o.addProperty("uid", uniqueId);
        o.addProperty("kind", kindKey);
        o.addProperty("key", key);
        if (snbt != null) o.addProperty("snbt", snbt);
        if (duplicated) o.addProperty("dup", true);
        if (level > 0) o.addProperty("lvl", level);
        if (gearKind != null) o.addProperty("gkind", gearKind);
        return o;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : null;
    }

    private static int num(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsInt() : 0;
    }

    private static boolean flag(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsBoolean();
    }

    /** Null when the object is not a row. */
    public static ShopRow fromJson(JsonObject o) {
        try {
            String e = str(o, "e");
            if (e == null || !o.has("t") || str(o, "key") == null || str(o, "owner") == null) return null;
            return new ShopRow(
                    "gone".equals(e),
                    o.get("t").getAsLong(),
                    str(o, "owner"),
                    num(o, "slot"),
                    str(o, "name") == null ? "" : str(o, "name"),
                    str(o, "cat"),
                    num(o, "tier"),
                    str(o, "rarity"),
                    ShopKinds.current(str(o, "sub")),
                    flag(o, "chaotic"),
                    flag(o, "transcended"),
                    flag(o, "transmuted"),
                    flag(o, "cooked"),
                    str(o, "elite"),
                    num(o, "price"),
                    num(o, "count"),
                    str(o, "uid"),
                    str(o, "kind") == null ? "" : str(o, "kind"),
                    str(o, "key"),
                    str(o, "snbt"),
                    o.has("dup") ? flag(o, "dup") : ShopKinds.duplicatedIn(str(o, "snbt")),
                    o.has("lvl") ? num(o, "lvl") : ShopKinds.levelOf(str(o, "snbt")),
                    o.has("gkind") ? ShopKinds.current(str(o, "gkind")) : gearKindOf(str(o, "cat"), str(o, "snbt")));
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
