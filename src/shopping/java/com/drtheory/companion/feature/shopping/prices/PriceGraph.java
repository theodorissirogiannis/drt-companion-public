package com.drtheory.companion.feature.shopping.prices;

import com.drtheory.companion.api.v0.ui.CanvasDraw;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.feature.shopping.ShopStats;
import com.drtheory.companion.feature.shopping.ShoppingTokens;
import com.drtheory.companion.feature.shopping.prices.api.ShopPriceSeries;
import com.drtheory.companion.ui.CoreTokens;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;

/**
 * The price graph of a {@link ShopPriceSeries.Series}: the lowest-highest band of each step shaded, the median as a line, the trades
 * as dots, the y axis log-scaled when the highest is more than ten times the lowest, two to five round prices at the left and the
 * first and last date under it. Hovering a column shows its numbers. With fewer than two steps with listings it is one line of text.
 */
public final class PriceGraph {

    static final String NOT_ENOUGH = "§8Not enough history yet";
    /** Width of the label column at the left, the plot's smallest height and the date row under it. */
    static final int MARGIN = 28, PLOT_H = 36, DATES_H = 10;
    /** Px per axis label the plot needs (the font is 8 px high). */
    static final int LABEL_PX = 10;
    /** The fewest and most labels on the left axis. */
    static final int MIN_LABELS = 2, MAX_LABELS = 5;
    /** Total height of the canvas with the smallest plot. */
    static final int HEIGHT = PLOT_H + DATES_H;

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

    /** The graph as a node {@code width} px wide: a canvas, or the "Not enough history yet" line. */
    public static UiNode node(String key, ShopPriceSeries.Series s, int width) {
        if (!s.enough()) return UiNode.Line.of(NOT_ENOUGH, "");
        return new UiNode.Canvas(
                key, width, heightOf(s, 0), CanvasDraw.hover((p, w, h, pt, mx, my) -> draw(p, s, w, mx, my)));
    }

    /** The height the node takes, in px. */
    static int heightOf(ShopPriceSeries.Series s, int lineHeight) {
        return s.enough() ? plotHeight(labelCount(s)) + DATES_H : lineHeight;
    }

    /** The plot's height for {@code labels} axis labels: {@link #PLOT_H}, more when five labels need the room. */
    static int plotHeight(int labels) {
        return Math.max(PLOT_H, labels * LABEL_PX + 4);
    }

    /** How many labels the axis gets: the most listings on sale in a step, from {@link #MIN_LABELS} to {@link #MAX_LABELS}. */
    static int labelCount(ShopPriceSeries.Series s) {
        int n = 0;
        for (ShopPriceSeries.Step st : s.steps()) n = Math.max(n, st.n());
        return Math.max(MIN_LABELS, Math.min(MAX_LABELS, n));
    }

    /**
     * Round values for the axis of {@code [lo, hi]}: up to {@code count} of 1, 2, 2.5, 5 and 7.5 times a power of ten that lie inside
     * the range, as evenly spread as possible (in log space on a log axis), none closer than {@code minGapPx} on a plot {@code plotPx}
     * high. Lowest first. A range without two such values gets {@code lo} and {@code hi} themselves; a single value only itself.
     */
    static List<Long> axisLabels(double lo, double hi, int count, int plotPx, int minGapPx) {
        if (hi <= lo) return List.of(Math.round(lo));
        List<Long> cands = new ArrayList<>();
        double[] mult = {1, 2, 2.5, 5, 7.5};
        for (double base = 1; base <= hi * 10; base *= 10)
            for (double m : mult) {
                long v = Math.round(base * m);
                if (v >= lo && v <= hi && !cands.contains(v)) cands.add(v);
            }
        if (cands.size() < 2) return List.of(Math.round(lo), Math.round(hi));
        List<Long> picked = new ArrayList<>();
        for (int j = 0; j < count; j++) {
            double target = count == 1 ? 0.5 : j / (double) (count - 1);
            Long best = null;
            for (long c : cands)
                if (!picked.contains(c)
                        && (best == null
                                || Math.abs(fraction(c, lo, hi) - target) < Math.abs(fraction(best, lo, hi) - target)))
                    best = c;
            if (best != null) picked.add(best);
        }
        picked.sort(null);
        List<Long> out = new ArrayList<>();
        int lastY = Integer.MAX_VALUE;
        for (int i = picked.size() - 1; i >= 0; i--) { // from the top down
            int y = y(picked.get(i), lo, hi, plotPx);
            if (lastY == Integer.MAX_VALUE || y - lastY >= minGapPx) {
                out.add(0, picked.get(i));
                lastY = y;
            } else if (i == 0 && out.size() > 1) { // the lowest price stays: it takes the place of the label above it
                out.set(0, picked.get(0));
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ scale

    /** {@code {min, max}} of the plotted prices: the steps' lowest and highest and the trades. */
    static double[] range(ShopPriceSeries.Series s) {
        double lo = Double.MAX_VALUE, hi = 0;
        for (ShopPriceSeries.Step st : s.steps())
            if (st.n() > 0) {
                lo = Math.min(lo, st.low());
                hi = Math.max(hi, st.high());
            }
        for (ShopPriceSeries.Dot d : s.trades()) {
            lo = Math.min(lo, d.price());
            hi = Math.max(hi, d.price());
        }
        return new double[] {lo, hi};
    }

    /** Whether the y axis is logarithmic for this range. */
    static boolean logScale(double lo, double hi) {
        return lo > 0 && hi / lo > 10;
    }

    /** 0 (bottom) to 1 (top) for {@code v} in {@code [lo, hi]}; 0.5 when the range is a single value. */
    static double fraction(double v, double lo, double hi) {
        if (hi <= lo) return 0.5;
        if (logScale(lo, hi)) return (Math.log(v) - Math.log(lo)) / (Math.log(hi) - Math.log(lo));
        return (v - lo) / (hi - lo);
    }

    private static int y(double v, double lo, double hi, int plotH) {
        return 3 + (int) Math.round((1 - fraction(v, lo, hi)) * (plotH - 7));
    }

    // ------------------------------------------------------------------ hover

    /** The column under local x {@code mx} of a canvas {@code w} wide, or -1. */
    static int columnAt(ShopPriceSeries.Series s, int w, int mx) {
        int n = s.steps().size();
        if (mx < MARGIN || mx >= w || n == 0) return -1;
        return Math.min(n - 1, (mx - MARGIN) * n / (w - MARGIN));
    }

    /** "12 Dec 12-24: 1.2k / 1.8k / 4.5k (7 listings)" for step {@code i}; "... no listings" for a gap. */
    static String hoverText(ShopPriceSeries.Series s, int i) {
        ShopPriceSeries.Step st = s.steps().get(i);
        ZonedDateTime from = Instant.ofEpochMilli(st.from()).atZone(s.zone());
        String when = DAY.format(from)
                + (s.stepHours() < 24 ? " " + from.getHour() + "–" + (from.getHour() + s.stepHours()) : "");
        if (st.n() == 0) return when + ": no listings";
        return when + ": " + ShopStats.shortGems(st.low()) + " / " + ShopStats.shortGems(Math.round(st.median()))
                + " / " + ShopStats.shortGems(st.high()) + " (" + st.n() + (st.n() == 1 ? " listing)" : " listings)");
    }

    // ------------------------------------------------------------------ draw

    private static void draw(Painter p, ShopPriceSeries.Series s, int w, int mx, int my) {
        double[] r = range(s);
        double lo = r[0], hi = r[1];
        int n = s.steps().size();
        int plotW = w - MARGIN;
        int plotH = plotHeight(labelCount(s));
        p.line(MARGIN, plotH, w, plotH, CoreTokens.SLATE_EDGE);
        List<Long> labels = axisLabels(lo, hi, labelCount(s), plotH, LABEL_PX - 1);
        for (long v : labels) p.line(MARGIN, y(v, lo, hi, plotH), w, y(v, lo, hi, plotH), CoreTokens.SLATE_HOVER);
        int hover = mx == CanvasDraw.OUTSIDE ? -1 : columnAt(s, w, mx);
        int prevX = -1, prevY = -1;
        for (int i = 0; i < n; i++) {
            ShopPriceSeries.Step st = s.steps().get(i);
            int x0 = MARGIN + i * plotW / n, x1 = MARGIN + (i + 1) * plotW / n;
            if (i == hover) p.fill(x0, 0, x1 - x0, plotH, CoreTokens.HOVER);
            if (st.n() == 0) {
                prevX = -1;
                continue;
            }
            int top = y(st.high(), lo, hi, plotH), bottom = y(st.low(), lo, hi, plotH);
            p.fill(x0, top, Math.max(1, x1 - x0 - 1), Math.max(1, bottom - top + 1), CoreTokens.SEL);
            int cx = (x0 + x1) / 2, cy = y(st.median(), lo, hi, plotH);
            if (prevX >= 0) p.line(prevX, prevY, cx, cy, CoreTokens.ACCENT);
            else p.fill(cx, cy, 1, 1, CoreTokens.ACCENT);
            prevX = cx;
            prevY = cy;
        }
        long from = s.steps().get(0).from(), span = s.steps().get(n - 1).to() - from;
        for (ShopPriceSeries.Dot d : s.trades()) {
            int x = MARGIN + (int) ((d.t() - from) * plotW / span);
            p.fill(x - 1, y(d.price(), lo, hi, plotH) - 1, 3, 3, ShoppingTokens.GOLD);
        }
        for (long v : labels)
            p.text(Component.literal(ShopStats.shortGems(v)), 0, y(v, lo, hi, plotH) - 4, CoreTokens.TAB_TEXT);
        String first = DAY.format(Instant.ofEpochMilli(from).atZone(s.zone()));
        String last =
                DAY.format(Instant.ofEpochMilli(s.steps().get(n - 1).from()).atZone(s.zone()));
        p.text(Component.literal(first), MARGIN, plotH + 2, CoreTokens.TAB_TEXT);
        Component lastC = Component.literal(last);
        p.text(lastC, w - p.width(lastC), plotH + 2, CoreTokens.TAB_TEXT);
        if (hover >= 0 && my != CanvasDraw.OUTSIDE)
            p.hoverTooltip(List.of(Component.literal(hoverText(s, hover))), mx, my);
    }

    private PriceGraph() {}
}
