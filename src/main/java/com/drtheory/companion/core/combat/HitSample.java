package com.drtheory.companion.core.combat;

import java.util.Arrays;

/**
 * A bounded sample of hit amounts for the median: the first {@value #CAP} hits are all kept; when it is full every other one is dropped and
 * only every second hit after that is added (and so on), so the sample always spans the whole fight with at most {@value #CAP} numbers. Pure.
 */
public final class HitSample {

    public static final int CAP = 128;

    private final long[] values = new long[CAP];
    private int n;
    private long seen, stride = 1;

    /** Adds a hit amount. */
    public void add(long amount) {
        if (n == CAP) {
            for (int i = 0; i < CAP / 2; i++) values[i] = values[2 * i];
            n = CAP / 2;
            stride *= 2;
        }
        if (seen++ % stride == 0) values[n++] = amount;
    }

    public void clear() {
        n = 0;
        seen = 0;
        stride = 1;
    }

    public boolean isEmpty() {
        return n == 0;
    }

    /** The kept amounts. */
    public long[] values() {
        return Arrays.copyOf(values, n);
    }

    /** The middle hit (the mean of the two middle ones for an even count), or 0 without a hit. */
    public double median() {
        return median(values());
    }

    /** The median of {@code v} (not changed), or 0 for none. */
    public static double median(long[] v) {
        if (v.length == 0) return 0;
        long[] s = v.clone();
        Arrays.sort(s);
        return s.length % 2 == 1 ? s[s.length / 2] : (s[s.length / 2 - 1] + s[s.length / 2]) / 2.0;
    }
}
