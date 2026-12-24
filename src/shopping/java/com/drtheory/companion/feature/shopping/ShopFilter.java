package com.drtheory.companion.feature.shopping;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/**
 * The Shops tab's filters (pure): name search, optional category / tier / rarity / shop owner (null or 0 = any), the kind (a gear kind
 * for gear and elite drops, the subtype for the other types), a level range (0 = no bound), the marks the item must carry (all of
 * them), how recently it was seen, and whether ignored entries are listed too (see {@link ShopHistory#list}).
 */
public record ShopFilter(
        String query,
        String category,
        int tier,
        String rarity,
        String owner,
        boolean showIgnored,
        String kind,
        int minLevel,
        int maxLevel,
        Set<ShopMark> marks,
        ShopPeriod period) {

    public static final ShopFilter NONE =
            new ShopFilter("", null, 0, null, null, false, null, 0, 0, Set.of(), ShopPeriod.ANY);

    public ShopFilter {
        marks = marks == null || marks.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(marks));
        period = period == null ? ShopPeriod.ANY : period;
    }

    /** A filter without kind, level, marks and period. */
    /** Whether an item of rarity {@code have} passes the rarity filter {@code want}: the Mythic filter holds red mythic (Transcended) too. */
    static boolean rarityMatches(String want, String have) {
        if (want.equalsIgnoreCase(have)) return true;
        return "MYTHIC".equalsIgnoreCase(want) && "RED_MYTHIC".equalsIgnoreCase(have);
    }

    public ShopFilter(String query, String category, int tier, String rarity, String owner, boolean showIgnored) {
        this(query, category, tier, rarity, owner, showIgnored, null, 0, 0, Set.of(), ShopPeriod.ANY);
    }

    public boolean matches(ShopHistory.Entry e) {
        return matches(e, System.currentTimeMillis());
    }

    /** Whether the entry's last row passes every filter at time {@code now} (the period counts back from it). */
    public boolean matches(ShopHistory.Entry e, long now) {
        ShopRow r = e.last;
        if (r == null) return false;
        if (query != null
                && !query.isBlank()
                && !r.name().toLowerCase(Locale.ROOT).contains(query.strip().toLowerCase(Locale.ROOT))) return false;
        if (category != null && !inCategory(category, r.category())) return false;
        if (tier > 0 && r.tier() != tier) return false;
        if (rarity != null && !rarityMatches(rarity, r.rarity())) return false;
        if (owner != null && !owner.equalsIgnoreCase(r.owner())) return false;
        if (kind != null && !kind.equals(kindOf(r))) return false;
        if (minLevel > 0 && r.level() < minLevel) return false;
        if (maxLevel > 0 && (r.level() == 0 || r.level() > maxLevel)) return false;
        for (ShopMark m : marks) if (!m.on(r)) return false;
        return period == ShopPeriod.ANY || e.lastSeen >= period.since(now);
    }

    /**
     * Whether an item of {@code actual} is listed under the chosen type: Gear holds the named elite drops too (they are gear, and the
     * transcended ones are all named elite drops), while "Named elite drops" holds only those.
     */
    static boolean inCategory(String chosen, String actual) {
        return chosen.equals(actual)
                || (ShopCategory.GEAR.name().equals(chosen)
                        && ShopCategory.ELITE_DROPS.name().equals(actual));
    }

    /** What the Kind filter compares: the gear kind of gear and elite drops, the subtype of every other type. */
    public static String kindOf(ShopRow r) {
        ShopCategory c = ShopCategory.byName(r.category());
        return c != null && ShopKinds.hasGearKind(c) ? r.gearKind() : r.subtype();
    }

    public ShopFilter withQuery(String q) {
        return new ShopFilter(q, category, tier, rarity, owner, showIgnored, kind, minLevel, maxLevel, marks, period);
    }

    /** A new type clears the kind: kinds belong to a type. */
    public ShopFilter withCategory(String c) {
        return new ShopFilter(query, c, tier, rarity, owner, showIgnored, null, minLevel, maxLevel, marks, period);
    }

    public ShopFilter withTier(int t) {
        return new ShopFilter(query, category, t, rarity, owner, showIgnored, kind, minLevel, maxLevel, marks, period);
    }

    public ShopFilter withRarity(String r) {
        return new ShopFilter(query, category, tier, r, owner, showIgnored, kind, minLevel, maxLevel, marks, period);
    }

    public ShopFilter withShowIgnored(boolean on) {
        return new ShopFilter(query, category, tier, rarity, owner, on, kind, minLevel, maxLevel, marks, period);
    }

    public ShopFilter withOwner(String o) {
        return new ShopFilter(query, category, tier, rarity, o, showIgnored, kind, minLevel, maxLevel, marks, period);
    }

    public ShopFilter withKind(String k) {
        return new ShopFilter(query, category, tier, rarity, owner, showIgnored, k, minLevel, maxLevel, marks, period);
    }

    public ShopFilter withLevels(int min, int max) {
        return new ShopFilter(query, category, tier, rarity, owner, showIgnored, kind, min, max, marks, period);
    }

    public ShopFilter withMarks(Set<ShopMark> m) {
        return new ShopFilter(query, category, tier, rarity, owner, showIgnored, kind, minLevel, maxLevel, m, period);
    }

    /** The filter with {@code m} switched on or off. */
    public ShopFilter toggled(ShopMark m) {
        Set<ShopMark> next = marks.isEmpty() ? EnumSet.noneOf(ShopMark.class) : EnumSet.copyOf(marks);
        if (!next.remove(m)) next.add(m);
        return withMarks(next);
    }

    public ShopFilter withPeriod(ShopPeriod p) {
        return new ShopFilter(query, category, tier, rarity, owner, showIgnored, kind, minLevel, maxLevel, marks, p);
    }
}
