package com.drtheory.companion.feature.shopping.prices.api;

import com.drtheory.companion.feature.shopping.ShopHistory;
import com.drtheory.companion.feature.shopping.ShopRow;
import com.drtheory.companion.feature.shopping.ShopStats;
import com.drtheory.companion.feature.shopping.ShopTrade;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * The price of one kind of item over a range of local-time steps (pure): for each step the lowest, median and highest price of the
 * listings on sale then, and the trades as points. A listing is on sale from each of its rows until the next row of the same entry or,
 * for its latest row, until the entry's last-seen time (rows are written only when a listing is new, re-priced or moved). A step with
 * no listing is a gap. The range ends with the step that holds {@code now} and never starts before the first row of the history.
 */
public final class ShopPriceSeries {

    /** One step: {@code [from, to)} in epoch ms; {@code n} listings on sale (0 = gap) with their lowest, median and highest price. */
    public record Step(long from, long to, int n, int low, double median, int high) {}

    /** A trade of the kind: when, and the price of one item. */
    public record Dot(long t, double price, boolean sale) {}

    /** The steps, oldest first, the trades inside the range and the step length in hours. */
    public record Series(List<Step> steps, List<Dot> trades, int stepHours, ZoneId zone) {

        /** The number of steps that have listings. */
        public int withData() {
            int c = 0;
            for (Step s : steps) if (s.n() > 0) c++;
            return c;
        }

        /** Whether there is enough to draw a graph: at least two steps with listings. */
        public boolean enough() {
            return withData() >= 2;
        }
    }

    /**
     * The series of {@code ref}'s kind ({@link ShopHistory#similar(ShopRow)}, so left-out items are not in it).
     *
     * @param days the range in days ending with the current step
     * @param stepHours 12 or 24 (steps start at local midnight and, for 12, at local noon)
     * @param trades every trade; only those {@code ofKind} accepts and inside the range are kept
     */
    public static Series of(
            ShopHistory h,
            ShopRow ref,
            List<ShopTrade> trades,
            Predicate<ShopTrade> ofKind,
            long now,
            int days,
            int stepHours,
            ZoneId zone) {
        long wipe = Long.MAX_VALUE;
        for (ShopHistory.Entry e : h.entries().values())
            for (ShopRow r : e.rows) if (!r.gone()) wipe = Math.min(wipe, r.t());
        List<Long> bounds = bounds(now, days, stepHours, zone);
        List<Step> steps = new ArrayList<>();
        List<ShopHistory.Entry> kind = h.similar(ref);
        for (int i = 0; i + 1 < bounds.size(); i++) {
            long from = bounds.get(i), to = bounds.get(i + 1);
            if (to <= wipe) continue; // before the wipe started
            steps.add(step(kind, from, to));
        }
        List<Dot> dots = new ArrayList<>();
        if (!steps.isEmpty()) {
            long lo = steps.get(0).from(), hi = steps.get(steps.size() - 1).to();
            for (ShopTrade t : trades)
                if (t.t() >= lo
                        && t.t() < hi
                        && ofKind.test(t)
                        && !ShopHistory.placeholder(Math.round((double) t.price() / Math.max(1, t.count()))))
                    dots.add(new Dot(t.t(), (double) t.price() / Math.max(1, t.count()), t.sale()));
            dots.sort(Comparator.comparingLong(Dot::t));
        }
        return new Series(steps, dots, stepHours, zone);
    }

    /** The step edges, oldest first: {@code days * 24 / stepHours + 1} local times ending after the step that holds {@code now}. */
    public static List<Long> bounds(long now, int days, int stepHours, ZoneId zone) {
        LocalDate today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        List<Long> out = new ArrayList<>();
        for (int d = days - 1; d >= -1; d--) {
            LocalDate day = today.minusDays(d);
            for (int hour = 0; hour < 24; hour += stepHours) {
                out.add(ZonedDateTime.of(day, LocalTime.of(hour, 0), zone)
                        .toInstant()
                        .toEpochMilli());
                if (d == -1) break; // only the closing edge of today
            }
        }
        return out;
    }

    private static Step step(List<ShopHistory.Entry> kind, long from, long to) {
        List<Integer> prices = new ArrayList<>();
        int listings = 0;
        for (ShopHistory.Entry e : kind) {
            List<ShopRow> rows = new ArrayList<>();
            for (ShopRow r : e.rows) if (!r.gone()) rows.add(r);
            boolean on = false;
            for (int i = 0; i < rows.size(); i++) {
                ShopRow r = rows.get(i);
                boolean last = i == rows.size() - 1;
                long end = last ? Math.max(e.lastSeen, r.t()) : rows.get(i + 1).t();
                boolean overlaps = r.t() < to && (last ? end >= from : end > from);
                if (overlaps && !ShopHistory.placeholder(r.price())) {
                    prices.add(r.price());
                    on = true;
                }
            }
            if (on) listings++;
        }
        if (prices.isEmpty()) return new Step(from, to, 0, 0, 0, 0);
        ShopStats s = ShopStats.of(prices);
        return new Step(from, to, listings, s.min(), s.median(), s.max());
    }

    private ShopPriceSeries() {}
}
