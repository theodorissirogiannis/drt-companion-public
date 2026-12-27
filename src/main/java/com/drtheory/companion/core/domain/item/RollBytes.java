package com.drtheory.companion.core.domain.item;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** The byte arrays DR stores a rolled stat in (pure): little-endian doubles (roll fractions) and a trailing flag byte 1. */
public final class RollBytes {

    private RollBytes() {}

    /** True for a rolled entry: little-endian doubles plus a trailing flag byte 1 (length 8n+1, n >= 1). */
    public static boolean isRolled(byte[] a) {
        return a.length >= 9 && a.length % 8 == 1 && a[a.length - 1] == 1;
    }

    /** The little-endian doubles of an entry, without the flag byte of a rolled one. */
    public static double[] decodeDoubles(byte[] a) {
        double[] d = new double[a.length / 8];
        ByteBuffer bb = ByteBuffer.wrap(a).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < d.length; i++) d[i] = bb.getDouble(i * 8);
        return d;
    }
}
