package com.drtheory.companion.feature.shopping;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;

/**
 * The shop price history as a state machine over {@link ShopRow}s (pure). Identity of a tracked item (D4): a unique item by its
 * {@code dr:dupe} id wherever it is sold; a stackable by owner + item kind + price. {@link #scan} compares what a shop stocks now with
 * the state and says which rows to append: new items and changed price / count / slot / owner. Stock is not tracked (a shop cannot be watched
 * once closed), so nothing is marked gone; old logs may still hold "gone" rows, which are read and ignored.
 * An unchanged item only gets a newer last-seen time (kept in memory and persisted by the log as a compact index).
 */
public final class ShopHistory {

    /** One tracked item: its rows in time order, when it was first / last seen, and whether it is in stock now. */
    public static final class Entry {
        public final String key;
        public final List<ShopRow> rows = new ArrayList<>();
        public long firstSeen, lastSeen;
        /** The latest item row. */
        public ShopRow last;

        Entry(String key) {
            this.key = key;
        }

        public ShopRow latestRow() {
            return rows.isEmpty() ? last : rows.get(rows.size() - 1);
        }
    }

    /** A stocked item seen in a scan; {@code snbt} is only asked for when a row is written. */
    public record Observed(int slot, ShopItem item, Supplier<String> snbt) {}

    private final Map<String, Entry> entries = new LinkedHashMap<>();
    /** Keys the owner leaves out of prices: still recorded and listed, but left out of every price stat (their own included). */
    private final Set<String> ignored = new HashSet<>();

    public synchronized Set<String> ignored() {
        return new HashSet<>(ignored);
    }

    public synchronized void setIgnored(Set<String> keys) {
        ignored.clear();
        ignored.addAll(keys);
    }

    public synchronized boolean isIgnored(String key) {
        return ignored.contains(key);
    }

    /** Ignores or un-ignores {@code key}; the existing rows stay. */
    public synchronized void ignore(String key, boolean on) {
        if (on) ignored.add(key);
        else ignored.remove(key);
    }

    /** The tracking key of a shop item. */
    public static String key(ShopItem it, String owner) {
        return it.uniqueId() != null ? "u:" + it.uniqueId() : "s:" + owner + "|" + it.kindKey() + "|" + it.price();
    }

    public Map<String, Entry> entries() {
        return entries;
    }

    /** Applies a logged row (also used to rebuild the state from the file). */
    public void apply(ShopRow r) {
        if (r.gone()) return; // written by older builds; stock is no longer tracked
        Entry e = entries.computeIfAbsent(r.key(), Entry::new);
        if (e.rows.isEmpty()) e.firstSeen = r.t();
        e.rows.add(r);
        e.lastSeen = Math.max(e.lastSeen, r.t());
        e.last = r;
    }

    /** Raises an entry's last-seen time (from the persisted index). */
    public void seen(String key, long t) {
        Entry e = entries.get(key);
        if (e != null && t > e.lastSeen) e.lastSeen = t;
    }

    public void remove(String key) {
        entries.remove(key);
    }

    /** What a scan changed: the rows to append (already applied to the state) and every key that was seen. */
    public record Result(List<ShopRow> rows, Set<String> seenKeys) {}

    public Result scan(long t, String owner, List<Observed> stock) {
        List<ShopRow> out = new ArrayList<>();
        Map<String, ShopRow> now = new LinkedHashMap<>();
        for (Observed o : stock) {
            ShopItem it = o.item();
            String key = key(it, owner);
            ShopRow prev = now.get(key);
            if (prev != null) { // the same stackable in two slots: one tracked item, counts added
                now.put(key, withCount(prev, prev.count() + it.count()));
                continue;
            }
            now.put(key, row(t, owner, o, key));
        }
        for (ShopRow r : now.values()) {
            Entry e = entries.get(r.key());
            if (e == null || changed(e.last, r)) {
                out.add(r);
                apply(r);
            } else {
                e.lastSeen = t;
            }
        }
        return new Result(out, new HashSet<String>(now.keySet()));
    }

    private static ShopRow withCount(ShopRow r, int count) {
        return new ShopRow(
                r.gone(),
                r.t(),
                r.owner(),
                r.slot(),
                r.name(),
                r.category(),
                r.tier(),
                r.rarity(),
                r.subtype(),
                r.chaotic(),
                r.transcended(),
                r.transmuted(),
                r.cooked(),
                r.elite(),
                r.price(),
                count,
                r.uniqueId(),
                r.kindKey(),
                r.key(),
                r.snbt(),
                r.duplicated(),
                r.level(),
                r.gearKind());
    }

    private static boolean changed(ShopRow a, ShopRow b) {
        return a.price() != b.price()
                || a.count() != b.count()
                || a.slot() != b.slot()
                || !a.owner().equals(b.owner());
    }

    private static ShopRow row(long t, String owner, Observed o, String key) {
        ShopItem it = o.item();
        return new ShopRow(
                false,
                t,
                owner,
                o.slot(),
                it.name(),
                it.category().name(),
                it.tier(),
                it.rarity(),
                it.subtype(),
                it.chaotic(),
                it.transcended(),
                it.transmuted(),
                it.cooked(),
                it.elite(),
                it.price(),
                it.count(),
                it.uniqueId(),
                it.kindKey(),
                key,
                o.snbt() == null ? null : o.snbt().get(),
                it.duplicated(),
                it.level(),
                it.gearKind());
    }

    // ------------------------------------------------------------------ views

    /** The prices seen for {@code e}: its own history, one sample per distinct (item, price). */
    public List<Integer> ownPrices(Entry e) {
        return ownPrices(e, 0);
    }

    /** {@link #ownPrices(Entry)} counting only what was seen at or after {@code since} (0 = all). */
    public List<Integer> ownPrices(Entry e, long since) {
        return prices(history(e), since); // an ignored entry's own prices drop out here too
    }

    /** The entries similar to {@code e} across all shops (itself included): see {@link #sameKind}. */
    public List<Entry> similar(Entry e) {
        return e.last == null ? new ArrayList<>() : similar(e.last);
    }

    /** The entries of every shop whose item is the same kind as {@code ref} (not ignored). */
    public List<Entry> similar(ShopRow ref) {
        List<Entry> out = new ArrayList<>();
        for (Entry o : entries.values()) {
            ShopRow b = o.last;
            if (b != null && !isIgnored(o.key) && sameKind(ref, b)) out.add(o);
        }
        return out;
    }

    /**
     * Whether two rows are the same kind for prices. Stackables: the same item whatever the price, amount or shop. Unique items: the same
     * category, tier and rarity, and for gear the same gear kind (sword, axe, helmet...), so neither the name, the plus, the marks (chaos...)
     * nor the level matter; named elite drops are told apart by their name without the plus; the other types by their subtype.
     */
    public static boolean sameKind(ShopRow a, ShopRow b) {
        if (a.uniqueId() == null) return b.uniqueId() == null && a.kindKey().equals(b.kindKey());
        if (b.uniqueId() == null
                || !Objects.equals(a.category(), b.category())
                || a.tier() != b.tier()
                || !Objects.equals(a.rarity(), b.rarity())) return false;
        if ("ELITE_DROPS".equals(a.category()))
            return Objects.equals(a.subtype(), b.subtype())
                    && ShopTrades.bare(a.name()).equals(ShopTrades.bare(b.name()));
        if ("GEAR".equals(a.category()) && a.gearKind() != null && b.gearKind() != null)
            return a.gearKind().equals(b.gearKind());
        return Objects.equals(a.subtype(), b.subtype());
    }

    /** A listing used for a price: the item's name, its price and where and when it was seen. */
    public record Sample(String name, int price, String owner, long t, String snbt) {
        /** A sample without the item's stack (nothing to show a tooltip of). */
        public Sample(String name, int price, String owner, long t) {
            this(name, price, owner, t, null);
        }
    }

    /**
     * The samples of {@link #sameKind} items seen at or after {@code since}: one per distinct (item, price), lowest price first. A row
     * for {@code ref}'s own kind built from an item (see {@link #probe}) finds the same samples as a stored entry would.
     */
    public List<Sample> similarSamples(ShopRow ref, long since) {
        List<ShopRow> rows = new ArrayList<>();
        for (Entry o : similar(ref)) rows.addAll(o.rows);
        List<Sample> out = new ArrayList<>();
        for (ShopRow r : samples(rows, since)) out.add(new Sample(r.name(), r.price(), r.owner(), r.t(), r.snbt()));
        out.sort(Comparator.comparingInt(Sample::price).thenComparing(Sample::name));
        return out;
    }

    /**
     * The prices seen from {@code since} of every listing whose item matches {@code match} (tested on each item's latest row), counted like
     * {@link #similarPrices(Entry, long)}: ignored items and placeholder prices left out.
     */
    public List<Integer> pricesWhere(java.util.function.Predicate<ShopRow> match, long since) {
        List<ShopRow> rows = new ArrayList<>();
        for (Entry o : entries.values())
            if (o.last != null && !isIgnored(o.key) && match.test(o.last)) rows.addAll(o.rows);
        return prices(rows, since);
    }

    /** A row describing what {@code it} is (no owner, no slot) to look its kind up with {@link #similarSamples}. */
    public static ShopRow probe(ShopItem it) {
        return row(0, "", new Observed(0, it, null), "");
    }

    /**
     * The kind of {@code r} in a few words ("T5 Legendary Crossbow"): unique items match on tier, rarity and subtype (the name for
     * named elite drops), stackables on the item itself whatever the price, amount or shop.
     */
    public static String kindText(ShopRow r) {
        if (r.uniqueId() == null || "ELITE_DROPS".equals(r.category())) return r.name();
        ShopCategory c = ShopCategory.byName(r.category());
        StringBuilder b = new StringBuilder();
        if (r.tier() > 0) b.append('T').append(r.tier()).append(' ');
        if (r.rarity() != null) b.append(ShopCatalog.prettify(r.rarity())).append(' ');
        if (r.gearKind() != null && c == ShopCategory.GEAR)
            return b.append(ShopKinds.gearLabel(r.gearKind())).toString();
        return b.append(
                        r.subtype() != null && c != null
                                ? ShopCatalog.subtypeLabel(c, r.subtype())
                                : c != null ? c.label : "item")
                .toString();
    }

    /** The grey line under "THIS LISTING": what the first price block is made of. */
    public static String listingNote(ShopRow r) {
        return r.uniqueId() == null
                ? "Prices of this kind in " + r.owner() + "'s shop."
                : "Prices this exact item was listed at.";
    }

    /** The grey line under "SAME KIND, ALL SHOPS": what the second price block is made of. */
    public static String kindNote(ShopRow r) {
        return "Every listing of " + kindText(r) + " in any shop you have opened"
                + (r.uniqueId() == null ? ", at any amount." : ".");
    }

    /** The prices seen for the similar items: one sample per distinct (item, price). */
    public List<Integer> similarPrices(Entry e) {
        return similarPrices(e, 0);
    }

    /** {@link #similarPrices(Entry)} counting only what was seen at or after {@code since} (0 = all). */
    public List<Integer> similarPrices(Entry e, long since) {
        List<ShopRow> rows = new ArrayList<>();
        for (Entry o : similar(e)) rows.addAll(o.rows);
        return prices(rows, since);
    }

    /**
     * One sample per distinct (item, price), leaving out ignored items: a listing priced at 9m so it never sells must not skew min /
     * median / max. With {@code since} only prices seen from then on count: a row written then, or the item's latest row while it was
     * last seen then (rows are written only when something changed).
     */
    private List<Integer> prices(List<ShopRow> rows, long since) {
        List<Integer> out = new ArrayList<>();
        for (ShopRow r : samples(rows, since)) out.add(r.price());
        return out;
    }

    private List<ShopRow> samples(List<ShopRow> rows, long since) {
        Set<String> seen = new HashSet<>();
        List<ShopRow> out = new ArrayList<>();
        for (ShopRow r : rows)
            if (!r.gone()
                    && !placeholder(r.price())
                    && !isIgnored(r.key())
                    && inPeriod(r, since)
                    && seen.add(r.key() + "|" + r.price())) out.add(r);
        return out;
    }

    private boolean inPeriod(ShopRow r, long since) {
        if (since <= 0 || r.t() >= since) return true;
        Entry e = entries.get(r.key());
        return e != null && e.lastSeen >= since && e.last == r;
    }

    /**
     * Whether a listing price is a placeholder: all nines with at least six digits (999,999, 9,999,999...). Sellers list an item at one so
     * nobody can buy it (buyers ask for a quote), so it is left out of prices and graphs like an item left out by hand.
     */
    public static boolean placeholder(long price) {
        if (price < 999_999) return false;
        for (long p = price; p > 0; p /= 10) if (p % 10 != 9) return false;
        return true;
    }

    /** The rows that make up an entry's price history: a unique item's own, a stackable's together with the other prices of the same kind in the same shop. Oldest first. */
    public List<ShopRow> history(Entry e) {
        List<ShopRow> out = new ArrayList<>();
        if (e.last == null || e.last.uniqueId() != null) {
            for (ShopRow r : e.rows) if (!placeholder(r.price())) out.add(r);
            return out;
        }
        for (Entry o : entries.values()) {
            if (o != e && isIgnored(o.key)) continue;
            if (o.last != null
                    && o.last.uniqueId() == null
                    && o.last.owner().equals(e.last.owner())
                    && o.last.kindKey().equals(e.last.kindKey()))
                for (ShopRow r : o.rows) if (!placeholder(r.price())) out.add(r);
        }
        out.sort(Comparator.comparingLong(ShopRow::t));
        return out;
    }

    /** The entries matching {@code f}, last seen first: all of them, or only the ones left out of prices under the Left out of prices filter. */
    public List<Entry> list(ShopFilter f) {
        return list(f, System.currentTimeMillis());
    }

    /** {@link #list(ShopFilter)} at time {@code now}. */
    public List<Entry> list(ShopFilter f, long now) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries.values())
            if (e.last != null && f.matches(e, now) && (!f.showIgnored() || isIgnored(e.key))) out.add(e);
        out.sort((a, b) -> Long.compare(b.lastSeen, a.lastSeen));
        return out;
    }

    public List<String> owners() {
        Set<String> s = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Entry e : entries.values()) if (e.last != null) s.add(e.last.owner());
        return new ArrayList<>(s);
    }

    /** Rebuilds the state from rows in file order and the last-seen index. */
    public static ShopHistory build(List<ShopRow> rows, Map<String, Long> lastSeen) {
        ShopHistory h = new ShopHistory();
        for (ShopRow r : rows) h.apply(r);
        if (lastSeen != null) for (Map.Entry<String, Long> e : lastSeen.entrySet()) h.seen(e.getKey(), e.getValue());
        return h;
    }

    /** The last-seen times of the entries in stock whose last seen is later than their last row (what the index file has to hold). */
    public Map<String, Long> seenIndex() {
        Map<String, Long> m = new HashMap<>();
        for (Entry e : entries.values()) if (e.lastSeen > e.latestRow().t()) m.put(e.key, e.lastSeen);
        return m;
    }
}
