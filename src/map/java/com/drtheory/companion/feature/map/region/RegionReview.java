package com.drtheory.companion.feature.map.region;

import com.drtheory.companion.feature.map.region.api.RegionRanges;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.BiFunction;

/**
 * The paint tool's review list of the development view: every placed region, sub-region and landmark, with the reviewer's verdict on its
 * bounds and attributes. A verdict remembers a fingerprint of what was reviewed (the name's chunks and its kind / alignment / layer), so an
 * approval that no longer matches reads as {@link State#CHANGED}. Pure.
 */
public final class RegionReview {

    /** A saved verdict. */
    public enum Status {
        APPROVED("approved"),
        ISSUE("issue");

        public final String id;

        Status(String id) {
            this.id = id;
        }

        public static Status of(String id) {
            for (Status s : values()) if (s.id.equals(id)) return s;
            return null;
        }
    }

    /** What the list shows for a name. */
    public enum State {
        PENDING,
        APPROVED,
        CHANGED,
        ISSUE
    }

    /** The verdict saved for a name: its status, the fingerprint it was given on and an optional note. */
    public record Verdict(Status status, String fingerprint, String note) {}

    /** One placed name: its chunks' bounds (chunk coordinates, inclusive), the chunk count and fingerprint, and its state. */
    public record Item(
            String area,
            String sub,
            int chunks,
            int minCx,
            int minCz,
            int maxCx,
            int maxCz,
            String fingerprint,
            State state,
            String note) {
        public String key() {
            return RegionRanges.key(area, sub);
        }
    }

    /** A stable fingerprint of a name's chunks and attributes. */
    public static String fingerprint(Iterable<Long> chunks, RegionAttr attr) {
        long h = 1125899906842597L;
        for (long c : new TreeSet<Long>(toList(chunks))) h = 31 * h + c;
        h = 31 * h
                + (attr.kind().id + "|"
                                + (attr.alignment() == null
                                        ? ""
                                        : attr.alignment().name()) + "|" + attr.layer().id)
                        .hashCode();
        return Long.toHexString(h);
    }

    private static List<Long> toList(Iterable<Long> it) {
        List<Long> l = new ArrayList<>();
        for (long c : it) l.add(c);
        return l;
    }

    /** The state a saved verdict gives a name whose fingerprint is now {@code fp}. */
    public static State state(Verdict v, String fp) {
        if (v == null) return State.PENDING;
        if (v.status() == Status.ISSUE) return State.ISSUE;
        return v.fingerprint() != null && v.fingerprint().equals(fp) ? State.APPROVED : State.CHANGED;
    }

    /**
     * Every placed name of {@code chunks} (the dev view's entries): each region (the union of all its entries' chunks) followed by its
     * sub-regions and landmarks, sorted by name.
     */
    public static List<Item> items(
            Map<Long, List<RegionPaint.Entry>> chunks,
            BiFunction<String, String, RegionAttr> attr,
            Map<String, Verdict> verdicts) {
        Map<String, String[]> names = new HashMap<>();
        Map<String, List<Long>> where = new HashMap<>();
        for (Map.Entry<Long, List<RegionPaint.Entry>> c : chunks.entrySet()) {
            for (RegionPaint.Entry e : c.getValue()) {
                if (e.area() == null || e.area().isBlank()) continue;
                String rk = RegionRanges.key(e.area(), null);
                names.putIfAbsent(rk, new String[] {e.area(), null});
                List<Long> rl = where.computeIfAbsent(rk, k -> new ArrayList<>());
                if (rl.isEmpty() || rl.get(rl.size() - 1) != (long) c.getKey())
                    rl.add(c.getKey()); // a chunk once per region
                if (e.subregion() == null || e.subregion().isBlank()) continue;
                String sk = RegionRanges.key(e.area(), e.subregion());
                names.putIfAbsent(sk, new String[] {e.area(), e.subregion()});
                where.computeIfAbsent(sk, k -> new ArrayList<>()).add(c.getKey());
            }
        }
        List<Item> out = new ArrayList<>();
        for (Map.Entry<String, String[]> n : names.entrySet()) {
            List<Long> l = where.get(n.getKey());
            int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
            for (long c : l) {
                x0 = Math.min(x0, RegionPaint.cx(c));
                x1 = Math.max(x1, RegionPaint.cx(c));
                z0 = Math.min(z0, RegionPaint.cz(c));
                z1 = Math.max(z1, RegionPaint.cz(c));
            }
            String[] nm = n.getValue();
            String fp = fingerprint(l, attr.apply(nm[0], nm[1]));
            Verdict v = verdicts.get(n.getKey());
            out.add(new Item(
                    nm[0],
                    nm[1],
                    new TreeSet<>(l).size(),
                    x0,
                    z0,
                    x1,
                    z1,
                    fp,
                    state(v, fp),
                    v == null ? null : v.note()));
        }
        out.sort((a, b) -> {
            int c = a.area().toLowerCase(Locale.ROOT).compareTo(b.area().toLowerCase(Locale.ROOT));
            if (c != 0) return c;
            if (a.sub() == null || b.sub() == null) return a.sub() == null ? (b.sub() == null ? 0 : -1) : 1;
            return a.sub().toLowerCase(Locale.ROOT).compareTo(b.sub().toLowerCase(Locale.ROOT));
        });
        return out;
    }

    /** The index of the next item after {@code from} (wrapping) that is not approved, or -1 when every item is approved. */
    public static int next(List<Item> items, int from) {
        for (int i = 1; i <= items.size(); i++) {
            int j = Math.floorMod(from + i, items.size());
            if (items.get(j).state() != State.APPROVED) return j;
        }
        return -1;
    }

    /** {approved, issues, changed, total}. */
    public static int[] counts(List<Item> items) {
        int[] n = new int[4];
        for (Item it : items) {
            if (it.state() == State.APPROVED) n[0]++;
            else if (it.state() == State.ISSUE) n[1]++;
            else if (it.state() == State.CHANGED) n[2]++;
        }
        n[3] = items.size();
        return n;
    }

    private RegionReview() {}
}
