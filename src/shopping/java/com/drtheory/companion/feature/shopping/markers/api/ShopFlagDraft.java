package com.drtheory.companion.feature.shopping.markers.api;

import com.drtheory.companion.feature.shopping.ShopCatalog;
import com.drtheory.companion.feature.shopping.ShopCategory;
import com.drtheory.companion.feature.shopping.ShopMark;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** The flag being built in the panel's editor (mutable, pure): toggles, subtype search, and the finished {@link ShopFlag}. */
public final class ShopFlagDraft {

    public final ShopCategory category;
    public final Set<Integer> tiers = new TreeSet<>();
    public final Set<String> rarities = new TreeSet<>();
    final Set<String> subtypes = new TreeSet<>();
    public ShopFlag.Variant variant = ShopFlag.Variant.ANY;
    public final Set<ShopFlag.FishVariant> fishVariants = EnumSet.noneOf(ShopFlag.FishVariant.class);
    ShopFlag.Cooking cooking = ShopFlag.Cooking.ANY;
    final Set<String> kinds = new TreeSet<>();
    final Set<ShopMark> marks = EnumSet.noneOf(ShopMark.class);
    /** Level range, 0 = no bound. */
    int minLevel, maxLevel;
    /** Max price in gems, 0 = no limit. */
    public int maxPrice;

    public ShopFlagDraft(ShopCategory category) {
        this.category = category;
    }

    public static ShopFlagDraft of(ShopFlag f) {
        ShopFlagDraft d = new ShopFlagDraft(f.category());
        d.tiers.addAll(f.tiers());
        d.rarities.addAll(f.rarities());
        d.subtypes.addAll(f.subtypes());
        d.variant = f.variant();
        d.kinds.addAll(f.kinds());
        d.marks.addAll(f.marks());
        d.minLevel = f.minLevel();
        d.maxLevel = f.maxLevel();
        // the editor's marks replace the old Chaotic / Transcended variants
        if (f.variant() == ShopFlag.Variant.CHAOTIC || f.variant() == ShopFlag.Variant.TRANSCENDED) {
            d.marks.add(f.variant() == ShopFlag.Variant.CHAOTIC ? ShopMark.CHAOSED : ShopMark.TRANSCENDED);
            d.variant = ShopFlag.Variant.ANY;
        }
        d.fishVariants.addAll(f.fishVariants());
        d.cooking = f.cooking();
        d.maxPrice = f.maxPrice() == null ? 0 : f.maxPrice();
        return d;
    }

    public static <T> void toggle(Set<T> set, T v) {
        if (!set.remove(v)) set.add(v);
    }

    public ShopFlag toFlag() {
        return new ShopFlag(
                category,
                tiers,
                rarities,
                subtypes,
                variant,
                maxPrice > 0 ? maxPrice : null,
                fishVariants,
                cooking,
                kinds,
                minLevel,
                maxLevel,
                marks);
    }

    /** The subtype options whose label contains {@code filter} (case-insensitive; blank = all). */
    public static List<ShopCatalog.Option> filtered(List<ShopCatalog.Option> options, String filter) {
        String q = filter == null ? "" : filter.strip().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return options;
        List<ShopCatalog.Option> out = new ArrayList<>();
        for (ShopCatalog.Option o : options)
            if (o.label().toLowerCase(Locale.ROOT).contains(q)) out.add(o);
        return out;
    }

    public int maxPrice() {
        return maxPrice;
    }

    public void setMaxPrice(int v) {
        maxPrice = v;
    }

    public Set<Integer> tiers() {
        return tiers;
    }

    public Set<String> rarities() {
        return rarities;
    }

    public ShopFlag.Variant variant() {
        return variant;
    }

    public void setVariant(ShopFlag.Variant v) {
        variant = v;
    }

    public Set<ShopFlag.FishVariant> fishVariants() {
        return fishVariants;
    }

    public ShopFlag.Cooking cooking() {
        return cooking;
    }

    public void setCooking(ShopFlag.Cooking v) {
        cooking = v;
    }

    public Set<String> kinds() {
        return kinds;
    }

    public Set<ShopMark> marks() {
        return marks;
    }

    public int minLevel() {
        return minLevel;
    }

    public int maxLevel() {
        return maxLevel;
    }

    public void setMinLevel(int v) {
        minLevel = v;
    }

    public void setMaxLevel(int v) {
        maxLevel = v;
    }

    /** Switches a mark on or off; marks and "Normal" exclude each other. */
    public void toggleMark(ShopMark m) {
        if (variant == ShopFlag.Variant.NORMAL) variant = ShopFlag.Variant.ANY;
        toggle(marks, m);
    }

    /** Switches "Normal" (none of the marks) on or off; it clears the marks. */
    public void toggleNormal() {
        marks.clear();
        variant = variant == ShopFlag.Variant.NORMAL ? ShopFlag.Variant.ANY : ShopFlag.Variant.NORMAL;
    }

    public Set<String> subtypes() {
        return subtypes;
    }
}
