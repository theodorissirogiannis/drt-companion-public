package com.drtheory.companion.core.stats;

import com.drtheory.companion.core.domain.upgrade.UpgradeStats;

/** The luck maths of the Statistics module (pure): intervals, pooled rates, expected counts and tail probabilities. */
public final class Luck {

    /** Above this many trials the binomial tail uses the normal approximation. */
    private static final int EXACT_LIMIT = 2000;

    private Luck() {}

    /** The 95% Wilson interval {low, high} for {@code hits} of {@code trials}; {0, 0} for no trials. */
    public static double[] wilson(int hits, int trials) {
        return new double[] {UpgradeStats.wilsonLow(hits, trials), UpgradeStats.wilsonHigh(hits, trials)};
    }

    /** The pooled rate of the base data and your own: the plain sum; 0 when there are no trials. */
    public static double pooled(long baseHits, long baseTrials, long ownHits, long ownTrials) {
        long n = baseTrials + ownTrials;
        return n <= 0 ? 0 : (double) (baseHits + ownHits) / n;
    }

    /** The expected hits: trials x rate x (1 + item find %/100). */
    public static double expected(long trials, double rate, double itemFindPct) {
        return trials * rate * (1 + itemFindPct / 100);
    }

    /** Actual over expected; 0 when nothing was expected. */
    public static double luckRatio(double actual, double expected) {
        return expected <= 0 ? 0 : actual / expected;
    }

    /** P(X >= k) for X ~ Poisson(lambda). */
    public static double poissonAtLeast(int k, double lambda) {
        if (k <= 0) return 1;
        if (lambda <= 0) return 0;
        return clamp(1 - poissonCdf(k - 1, lambda));
    }

    /** P(X <= k) for X ~ Poisson(lambda). */
    public static double poissonAtMost(int k, double lambda) {
        if (k < 0) return 0;
        if (lambda <= 0) return 1;
        return clamp(poissonCdf(k, lambda));
    }

    /** P(X >= k) for X ~ Binomial(n, p). */
    public static double binomialAtLeast(int k, long n, double p) {
        if (k <= 0) return 1;
        if (k > n || p <= 0) return 0;
        if (p >= 1) return 1;
        if (n > EXACT_LIMIT) return clamp(1 - normalCdf((k - 0.5 - n * p) / Math.sqrt(n * p * (1 - p))));
        return clamp(binomialSum(k, (int) n, n, p));
    }

    /** P(X <= k) for X ~ Binomial(n, p). */
    public static double binomialAtMost(int k, long n, double p) {
        if (k < 0) return 0;
        if (k >= n || p <= 0) return 1;
        if (p >= 1) return 0;
        if (n > EXACT_LIMIT) return clamp(normalCdf((k + 0.5 - n * p) / Math.sqrt(n * p * (1 - p))));
        return clamp(binomialSum(0, k, n, p));
    }

    /** "1 in N": the whole number nearest 1/p; 0 when p is not positive. */
    public static long oneIn(double p) {
        return p <= 0 ? 0 : Math.round(1 / p);
    }

    private static double poissonCdf(int k, double lambda) {
        if (lambda > 700) return normalCdf((k + 0.5 - lambda) / Math.sqrt(lambda));
        double lp = -lambda, s = 0, ll = Math.log(lambda);
        for (int i = 0; i <= k; i++) {
            s += Math.exp(lp);
            lp += ll - Math.log(i + 1.0);
        }
        return s;
    }

    /** The sum of the binomial pmf over {@code from..to}, term by term in log space. */
    private static double binomialSum(int from, int to, long n, double p) {
        double lp = n * Math.log1p(-p), odds = Math.log(p / (1 - p)), s = 0;
        for (int i = 0; i <= to; i++) {
            if (i >= from) s += Math.exp(lp);
            lp += Math.log((double) (n - i) / (i + 1)) + odds;
        }
        return s;
    }

    private static double normalCdf(double z) {
        return 0.5 * erfc(-z / Math.sqrt(2));
    }

    private static final double[] ERFC = {
        -1.26551223,
        1.00002368,
        0.37409196,
        0.09678418,
        -0.18628806,
        0.27886807,
        -1.13520398,
        1.48851587,
        -0.82215223,
        0.17087277
    };

    /** Complementary error function (Numerical Recipes erfcc, relative error under 1.2e-7). */
    private static double erfc(double x) {
        double z = Math.abs(x), t = 1 / (1 + 0.5 * z), poly = 0;
        for (int i = ERFC.length - 1; i >= 0; i--) poly = ERFC[i] + t * poly;
        double r = t * Math.exp(-z * z + poly);
        return x >= 0 ? r : 2 - r;
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
