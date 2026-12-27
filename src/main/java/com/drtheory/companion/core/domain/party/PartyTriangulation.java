package com.drtheory.companion.core.domain.party;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Works out where a far party member is from DR's distance and its eight-step arrow glyph. Every look (the viewer's place, camera
 * yaw, DR's distance and glyph) puts the member on a ring around the viewer, as wide as DR's rounding allows ({@link #tol}); the glyph
 * adds a 45 degree sector (plus {@link #SLACK}) that narrows the ring to an arc. The member is taken to stand still within the
 * window, so the point that fits every look best is the estimate: a grid over the ring of the nearest look is scored against all looks
 * (ring misses and sector misses, both soft, because DR's glyph lags a fast camera turn). Pure (no Minecraft types).
 *
 * <p>An estimate is given when the fit is good and
 * <ul>
 *   <li>(a) the looks come from places at least {@link #MIN_APART} blocks apart (a teleport counts): two rings meet twice and a
 *       glyph picks one, three need no glyph; or
 *   <li>(b) at least {@link #MIN_LOOKS} looks taken while the camera turned at most {@link #TRUST_DEG} degrees in the lag have glyphs that cover {@link #MIN_SWEEP} degrees of camera yaw (a turn on the spot);
 * </ul>
 * and, either way, the near-best points (and any rival cluster within {@link #BAND} of the
 * best fit) form one cluster no wider than {@link #compact}, and the estimate holds ({@link #STABLE_BLOCKS}) for {@link #STABLE_MS}
 * of sample time before {@link #estimate} first gives it: a fast turn gave an early arc of hundreds of blocks at 1,500.
 * The viewer moving does not restart the window. Looks older than {@link #MAX_AGE_MS} go, and when no glyph order fits well enough
 * (the member moved) the oldest looks go first until the rest fit. The glyph order is not certain, so the fit runs for the order
 * {@link PartyDirection#glyphAngle} gives and for its mirror; the {@link Order} remembers the one that held.
 */
public final class PartyTriangulation {

    /** Degrees of camera yaw the glyphs must span for an estimate from one place. */
    public static final double MIN_SWEEP = 180;

    /** Added to each side of a glyph's 22.5 degree half sector: DR's glyph lags the camera a little. */
    public static final double SLACK = 6;

    /** The slack of a look whose camera held still for the whole lag: the glyph caught up, only the rounding is left. */
    public static final double SLACK_STILL = 3;

    /** Blocks between the two farthest looks for the multi-place estimate. */
    public static final double MIN_APART = 100;

    /** Blocks per second no walk exceeds; a distance that changed more than this allows is a teleport. */
    public static final double MAX_WALK = 60;

    /** Looks older than the newest by this are dropped, in milliseconds. */
    public static final long MAX_AGE_MS = 120_000;

    /** A new look is kept once the yaw moved by this many degrees, the glyph changed or the viewer moved {@link #MIN_MOVE}. */
    public static final double MIN_STEP = 1;

    public static final double MIN_MOVE = 3;

    /** The fit (root mean square of the looks' misses; 1 is a miss of one tolerance or {@link #MISS_DEG} degrees) that is good enough. */
    public static final double FIT_MAX = 1.0;

    /** A fit worse than this on both orders means the member moved: the oldest looks go. */
    public static final double RESTART_FIT = 1.6;

    /** DR draws the party bar a few times a second, so its glyph can be this old, in milliseconds. */
    public static final long LAG_MS = 600;

    /** Fewest distinct looks the fit must rest on. */
    public static final int MIN_LOOKS = 8;

    /** The first estimate is given once two solves this far apart in sample time (ms) agree within {@link #STABLE_BLOCKS}. */
    public static final long STABLE_MS = 1500;

    public static final double STABLE_BLOCKS = 80;

    /** The widest a cluster of near-best points may be (blocks) for a member {@code distance} blocks away. */
    private static final double COMPACT_BASE = 100, COMPACT_PER_BLOCK = 0.5;

    /** The same for looks from places {@link #MIN_APART} apart: rings that cross are sharper than glyph arcs. */
    public static double compactApart(double distance) {
        return 100 + 0.12 * distance;
    }

    public static double compact(double distance) {
        return COMPACT_BASE + COMPACT_PER_BLOCK * distance;
    }

    /** Points whose sum of squared misses is within this of the best's make the near-best set; a second cluster this close is a rival. */
    private static final double BAND = 0.1;

    /** Degrees beyond a glyph's sector that count as a miss of 1. */
    private static final double MISS_DEG = 15;

    /** A look whose camera turned this many degrees during the lag counts half as much for its glyph. */
    private static final double TRUST_DEG = 15;

    private static final double ORDER_MARGIN = 0.3;

    /** A second cluster of fitting points must be this much worse than the best fit, or the place is not clear. */
    private static final double RIVAL_MARGIN = 0.25;

    private static final int MAX_SAMPLES = 400;
    private static final int SOLVE_SAMPLES = 32;
    private static final int KEEP_MIN = 4;
    private static final long MIN_SOLVE_MS = 250;

    private static final double STEP_DEG = 0.5;
    private static final int ANGLES = (int) (360 / STEP_DEG);
    private static final double[] RADIAL = {-1, -0.5, 0, 0.5, 1};
    private static final int GAP_STEPS = 8;
    private static final double HALF_SECTOR = 360.0 / PartyDirection.GLYPHS / 2;

    /** Which glyph order held: +1 as {@link PartyDirection#glyphAngle}, -1 its mirror, 0 not known yet. Shared by the members. */
    public static final class Order {
        private int sign;

        public int sign() {
            return sign;
        }

        public void reset() {
            sign = 0;
        }
    }

    /** One look: the viewer's place and camera yaw, DR's glyph index (-1: none) and distance, and when. */
    public record Sample(double x, double z, double yaw, int glyph, int distance, long at) {}

    /** The estimated x, z. */
    public record Estimate(double x, double z) {}

    /** A look with the camera yaw {@link #LAG_MS} before it: DR's glyph shows where the camera was a moment earlier. */
    private record Look(Sample s, double yawThen) {}

    /** The result of fitting one glyph order: its fit, whether the near-best points are one compact cluster, and the middle. */
    private record Fit(double cost, boolean single, double extent, double ref, double x, double z) {}

    private final Order order;
    private final List<Look> samples = new ArrayList<>();
    private long lastAt = Long.MIN_VALUE, movedAt = Long.MIN_VALUE;
    private double lastYaw;
    private int version, solvedVersion = -1;
    private long solvedAt = Long.MIN_VALUE;
    private @Nullable Estimate cached, shown, candidate;
    private long candidateAt;

    public PartyTriangulation(Order order) {
        this.order = order;
    }

    /** DR's allowance on a distance: it rounds to whole blocks (and the member walks a little), plus a share of the distance. */
    public static double tol(double distance) {
        return 4 + 0.02 * distance;
    }

    /** Forgets the samples (the member was placed exactly, or left the world). */
    public void clear() {
        samples.clear();
        lastAt = Long.MIN_VALUE;
        movedAt = Long.MIN_VALUE;
        shown = null;
        candidate = null;
        version++;
    }

    /** How many samples the window holds. */
    public int size() {
        return samples.size();
    }

    /** The world heading the glyph {@code glyph} seen at camera yaw {@code yaw} gives for the order {@code sign}. */
    public static double heading(double yaw, int glyph, int sign) {
        double a = PartyDirection.glyphAngle(glyph);
        return norm(yaw + (sign < 0 ? -a : a));
    }

    /** Degrees of yaw the glyph looks cover: 360 less the widest empty gap between them. */
    public static double sweep(List<Sample> list) {
        double[] ys = list.stream()
                .filter(s -> s.glyph() >= 0)
                .mapToDouble(s -> norm(s.yaw()))
                .sorted()
                .toArray();
        if (ys.length < 2) return 0;
        double gap = ys[0] + 360 - ys[ys.length - 1];
        for (int i = 1; i < ys.length; i++) gap = Math.max(gap, ys[i] - ys[i - 1]);
        return 360 - gap;
    }

    /**
     * Takes a look. The viewer's own moves and teleports keep the window; only age and a clock that ran backwards clear it. Returns
     * true when the look cannot be the member where the estimate shown puts it (the member moved or teleported, or the viewer did
     * and the estimate no longer fits the new distance): the looks and the estimate are dropped and this look starts afresh.
     */
    public boolean add(Sample s) {
        if (s.glyph() >= PartyDirection.GLYPHS || s.distance() < 0) return false;
        boolean moved = contradicts(s);
        if (moved) clear();
        if (movedAt == Long.MIN_VALUE || s.at() < lastAt || yawGap(s.yaw(), lastYaw) >= 0.5) movedAt = s.at();
        lastYaw = s.yaw();
        if (!samples.isEmpty()) {
            if (s.at() < lastAt) samples.clear();
            else {
                samples.removeIf(o -> s.at() - o.s().at() > MAX_AGE_MS);
                if (!samples.isEmpty()
                        && !isNew(s, samples.get(samples.size() - 1).s())
                        && !settled(s, samples.get(samples.size() - 1).s())) {
                    lastAt = s.at();
                    return moved;
                }
            }
        }
        lastAt = s.at();
        if (samples.size() >= MAX_SAMPLES) samples.remove(0);
        samples.add(new Look(s, yawThen(s)));
        version++;
        return moved;
    }

    /** Whether the distance DR gives now is further from the estimate shown than the tolerance and a fast walk since the last look allow. */
    private boolean contradicts(Sample s) {
        if (shown == null) return false;
        double dt = lastAt == Long.MIN_VALUE || s.at() < lastAt ? 0 : (s.at() - lastAt) / 1000.0;
        double expected = Math.hypot(shown.x() - s.x(), shown.z() - s.z());
        return Math.abs(expected - s.distance()) > 3 * tol(s.distance()) + MAX_WALK * dt;
    }

    /** The camera yaw {@link #LAG_MS} before {@code s}: the newest look that old, else the oldest look held, else its own. */
    private double yawThen(Sample s) {
        double yaw = s.yaw();
        if (s.at() - movedAt >= LAG_MS)
            return yaw; // the camera has been still for longer than the lag: the glyph caught up
        for (int i = samples.size() - 1; i >= 0; i--) {
            Sample o = samples.get(i).s();
            yaw = o.yaw();
            if (s.at() - o.at() >= LAG_MS) break;
        }
        return yaw;
    }

    /** The camera has been still for the lag by now but the last look was taken while it moved: the glyph is certain here. */
    private boolean settled(Sample s, Sample last) {
        return s.at() - movedAt >= LAG_MS && last.at() - movedAt < LAG_MS;
    }

    private static boolean isNew(Sample s, Sample last) {
        return s.glyph() != last.glyph()
                || yawGap(s.yaw(), last.yaw()) >= MIN_STEP
                || Math.hypot(s.x() - last.x(), s.z() - last.z()) >= MIN_MOVE
                || Math.abs(s.distance() - last.distance()) > tol(last.distance());
    }

    /**
     * The estimate to show, or null; looks that keep coming are worked in at most every {@value #MIN_SOLVE_MS} ms of sample time.
     * The first one waits until two solves {@link #STABLE_MS} apart agree; once shown it follows the solves.
     */
    @Nullable
    public Estimate estimate() {
        boolean fresh = solvedAt == Long.MIN_VALUE || lastAt < solvedAt || lastAt - solvedAt >= MIN_SOLVE_MS;
        if (version == solvedVersion || !fresh) return shown;
        Estimate e = estimateNow();
        if (e == null) {
            candidate = null;
            shown = null;
        } else if (shown != null) shown = e;
        else if (candidate == null
                || lastAt < candidateAt
                || Math.hypot(e.x() - candidate.x(), e.z() - candidate.z()) > STABLE_BLOCKS) {
            candidate = e;
            candidateAt = lastAt;
        } else if (lastAt - candidateAt >= STABLE_MS) shown = e;
        return shown;
    }

    /** The estimate from the samples now, or null while they do not settle on one point. */
    @Nullable
    public Estimate estimateNow() {
        cached = solve();
        solvedAt = lastAt;
        solvedVersion = version;
        return cached;
    }

    private @Nullable Estimate solve() {
        while (!samples.isEmpty()) {
            List<Look> use = thin();
            Fit plus = fit(use, +1), minus = fit(use, -1);
            if (Math.min(plus.cost, minus.cost) > RESTART_FIT && samples.size() > KEEP_MIN) { // the member moved
                int drop = Math.max(1, Math.min(samples.size() - KEEP_MIN, samples.size() / 4));
                samples.subList(0, drop).clear();
                version++;
                continue;
            }
            boolean apart = apart(use);
            List<Sample> sure = use.stream()
                    .filter(l -> yawGap(l.yawThen(), l.s().yaw()) <= TRUST_DEG)
                    .map(Look::s)
                    .toList();
            boolean swept = sure.size() >= MIN_LOOKS && sweep(sure) >= MIN_SWEEP;
            boolean okPlus = accepted(plus, apart, swept), okMinus = accepted(minus, apart, swept);
            if (okPlus && okMinus) {
                Fit f = order.sign() < 0 || order.sign() == 0 && minus.cost + 0.05 < plus.cost ? minus : plus;
                return new Estimate(f.x, f.z);
            }
            if (okPlus) {
                if (order.sign() == 0 && !clearlyWorse(minus, plus))
                    return null; // the mirrored order fits nearly as well
                if (minus.cost > FIT_MAX) order.sign = +1;
                return new Estimate(plus.x, plus.z);
            }
            if (okMinus) {
                if (order.sign() == 0 && !clearlyWorse(plus, minus)) return null;
                if (plus.cost > FIT_MAX) order.sign = -1;
                return new Estimate(minus.x, minus.z);
            }
            return null;
        }
        return null;
    }

    /** The other glyph order fits worse by a margin: a fit of the order not known yet is not taken while the mirror is as good. */
    private static boolean clearlyWorse(Fit other, Fit best) {
        return other.cost > FIT_MAX || other.cost > best.cost + ORDER_MARGIN;
    }

    private static boolean accepted(Fit f, boolean apart, boolean swept) {
        if (f.cost > FIT_MAX || !f.single) return false;
        return swept && f.extent <= compact(f.ref) || apart && f.extent <= compactApart(f.ref);
    }

    /** The samples the fit looks at: the newest per (place, glyph, yaw) cell, at most {@value #SOLVE_SAMPLES} spread over the window. */
    private List<Look> thin() {
        Map<String, Look> cells = new LinkedHashMap<>();
        for (Look l : samples) {
            Sample s = l.s();
            String key = Math.round(s.x() / 8) + "," + Math.round(s.z() / 8) + "," + s.glyph() + ","
                    + Math.round(norm(s.yaw()) / 12);
            cells.remove(key);
            cells.put(key, l);
        }
        List<Look> all = new ArrayList<>(cells.values());
        if (all.size() <= SOLVE_SAMPLES) return all;
        List<Look> out = new ArrayList<>(SOLVE_SAMPLES);
        for (int i = 0; i < SOLVE_SAMPLES; i++)
            out.add(all.get((int) ((long) i * (all.size() - 1) / (SOLVE_SAMPLES - 1))));
        return out;
    }

    private static boolean apart(List<Look> list) {
        double far = 0;
        for (Look b : list)
            for (Look c : list) far = Math.max(far, Math.hypot(b.s().x() - c.s().x(), b.s().z() - c.s().z()));
        return far >= MIN_APART;
    }

    /** Scores a grid over the ring of the nearest look against all looks for one glyph order. */
    private static Fit fit(List<Look> list, int sign) {
        Sample ref = list.get(0).s();
        for (Look l : list) if (l.s().distance() < ref.distance()) ref = l.s();
        double tolRef = tol(ref.distance());
        int n = list.size(), rows = RADIAL.length;
        double[] cost = new double[ANGLES * rows];
        double best = Double.MAX_VALUE;
        for (int a = 0; a < ANGLES; a++) {
            double th = Math.toRadians(a * STEP_DEG);
            double sx = -Math.sin(th), sz = Math.cos(th);
            for (int k = 0; k < rows; k++) {
                double rho = Math.max(1, ref.distance() + RADIAL[k] * tolRef);
                double mx = ref.x() + sx * rho, mz = ref.z() + sz * rho, sum = 0;
                for (Look l : list) {
                    Sample s = l.s();
                    double dx = mx - s.x(), dz = mz - s.z();
                    double r = Math.abs(Math.hypot(dx, dz) - s.distance()), t = tol(s.distance());
                    double e = Math.max(0, r - t) / t + 0.1 * r / t;
                    if (s.glyph() >= 0) {
                        double bearing = Math.toDegrees(Math.atan2(-dx, dz));
                        double off = offArc(
                                bearing, heading(l.yawThen(), s.glyph(), sign), heading(s.yaw(), s.glyph(), sign));
                        double trust = 1
                                / (1 + yawGap(l.yawThen(), s.yaw()) / TRUST_DEG); // a glyph of a fast turn is less sure
                        double slack = SLACK_STILL + (SLACK - SLACK_STILL) * (1 - trust);
                        e = Math.hypot(e, trust * Math.max(0, off - HALF_SECTOR - slack) / MISS_DEG);
                    }
                    sum += e * e;
                }
                double c = Math.sqrt(sum / n);
                cost[a * rows + k] = c;
                if (c < best) best = c;
            }
        }
        if (best > FIT_MAX) return new Fit(best, false, 0, 0, 0, 0);
        boolean clear = rivalMargin(cost, rows, best) >= RIVAL_MARGIN;
        double limit = Math.min(FIT_MAX, Math.sqrt(best * best + BAND / n));
        boolean[] occupied = new boolean[ANGLES];
        for (int a = 0; a < ANGLES; a++)
            for (int k = 0; k < rows; k++) if (cost[a * rows + k] <= limit) occupied[a] = true;
        // clusters of occupied angles are split at gaps wider than GAP_STEPS, round the wrap too
        int gaps = 0, start = -1, prev = -1, first = -1;
        for (int a = 0; a < ANGLES; a++) {
            if (!occupied[a]) continue;
            if (first < 0) first = a;
            if (prev >= 0 && a - prev > GAP_STEPS) {
                gaps++;
                start = a;
            }
            prev = a;
        }
        if (ANGLES - prev + first > GAP_STEPS) {
            gaps++;
            start = first;
        }
        if (gaps == 0) return new Fit(best, false, 0, 0, 0, 0); // all round the ring: no bearing
        // the cluster that begins at start; with more than one cluster the fit is not single and this is only the first
        double sumA = 0, sumR = 0;
        int m = 0, lastOff = 0;
        for (int i = 0; i < ANGLES; i++) {
            int a = (start + i) % ANGLES;
            if (!occupied[a]) continue;
            if (i - lastOff > GAP_STEPS) break;
            lastOff = i;
            for (int k = 0; k < rows; k++)
                if (cost[a * rows + k] <= limit) {
                    sumA += i;
                    sumR += ref.distance() + RADIAL[k] * tolRef;
                    m++;
                }
        }
        double th = Math.toRadians((start + sumA / m) * STEP_DEG), rho = sumR / m;
        double extent = Math.toRadians(lastOff * STEP_DEG) * ref.distance();
        return new Fit(
                best,
                gaps == 1 && clear,
                extent,
                ref.distance(),
                ref.x() - Math.sin(th) * rho,
                ref.z() + Math.cos(th) * rho);
    }

    /**
     * How much worse the best point of any other cluster of fitting angles is than {@code best} (a cluster is the angles that fit
     * within {@link #FIT_MAX}, joined over gaps of {@link #GAP_STEPS}); a large number when there is no other cluster.
     */
    private static double rivalMargin(double[] cost, int rows, double best) {
        double[] m = new double[ANGLES];
        int star = 0;
        for (int a = 0; a < ANGLES; a++) {
            m[a] = Double.MAX_VALUE;
            for (int k = 0; k < rows; k++) m[a] = Math.min(m[a], cost[a * rows + k]);
            if (m[a] < m[star]) star = a;
        }
        boolean[] mine = new boolean[ANGLES];
        for (int dir = -1; dir <= 1; dir += 2) {
            int gap = 0;
            for (int i = 0; i < ANGLES && gap <= GAP_STEPS; i++) {
                int a = Math.floorMod(star + dir * i, ANGLES);
                if (m[a] <= FIT_MAX) {
                    mine[a] = true;
                    gap = 0;
                } else gap++;
            }
        }
        double rival = Double.MAX_VALUE;
        for (int a = 0; a < ANGLES; a++) if (!mine[a] && m[a] <= FIT_MAX) rival = Math.min(rival, m[a]);
        return rival == Double.MAX_VALUE ? Double.MAX_VALUE : rival - best;
    }

    /** Degrees from {@code b} to the short arc from {@code h1} to {@code h2} (0 inside it). */
    private static double offArc(double b, double h1, double h2) {
        double arc = diff(h2, h1), u = diff(b, h1);
        if (arc < 0) {
            arc = -arc;
            u = -u;
        }
        if (u >= 0 && u <= arc) return 0;
        return Math.min(Math.abs(u < 0 ? u : u - arc), Math.abs(u < 0 ? 360 + u - arc : 360 - u));
    }

    /** a minus b in degrees, in (-180, 180]. */
    private static double diff(double a, double b) {
        double d = norm(a - b);
        return d > 180 ? d - 360 : d;
    }

    private static double yawGap(double a, double b) {
        return Math.abs(diff(a, b));
    }

    public static double norm(double deg) {
        double d = deg % 360;
        return d < 0 ? d + 360 : d;
    }
}
