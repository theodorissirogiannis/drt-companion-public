package com.drtheory.companion.feature.map.obs.places;

import java.util.function.IntUnaryOperator;

/** The names of beam colours: a beam takes the colour of the stained glass above the beacon, so the nearest of the 16 dye colours names it. Pure. */
public final class BeaconColors {

    private static final String[] NAMES = {
        "White",
        "Orange",
        "Magenta",
        "Light blue",
        "Yellow",
        "Lime",
        "Pink",
        "Gray",
        "Light gray",
        "Cyan",
        "Purple",
        "Blue",
        "Brown",
        "Green",
        "Red",
        "Black"
    };
    private static final int[] RGB = {
        0xF9FFFE, 0xF9801D, 0xC74EBD, 0x3AB3DA, 0xFED83D, 0x80C71F, 0xF38BAA, 0x474F52, 0x9D9D97, 0x169C9C, 0x8932B8,
        0x3C44AA, 0x835432, 0x5E7C16, 0xB02E26, 0x1D1D21
    };

    public static String name(int rgb) {
        int best = 0;
        long bestD = Long.MAX_VALUE;
        for (int i = 0; i < RGB.length; i++) {
            long dr = ((rgb >> 16) & 255) - ((RGB[i] >> 16) & 255),
                    dg = ((rgb >> 8) & 255) - ((RGB[i] >> 8) & 255),
                    db = (rgb & 255) - (RGB[i] & 255);
            long d = dr * dr + dg * dg + db * db;
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return NAMES[best];
    }

    /** {@link #colourAbove}'s answer for a block the beam passes through (air, a transparent block), and for one that stops it. */
    public static final int PASS = -1, STOP = -2;

    /**
     * The beam colour the stained glass above a beacon gives, by the vanilla rule: the first glass block's colour, and each later glass of
     * another colour averages (per channel) with the colour so far; glass of the colour so far changes nothing. Used when the client shows no beam
     * (the beacon is off, so there are no beam sections to read).
     *
     * @param kindAt the block at a height: its glass colour (0xRRGGBB, never negative), {@link #PASS} or {@link #STOP}
     * @param fromY  the first height above the beacon
     * @param toY    the last height to look at (inclusive)
     * @return the RGB, or -1 when no glass sits in the open column above (the beam would be white)
     */
    public static int colourAbove(IntUnaryOperator kindAt, int fromY, int toY) {
        int cur = -1;
        for (int y = fromY; y <= toY; y++) {
            int k = kindAt.applyAsInt(y);
            if (k == STOP) break;
            if (k < 0) continue;
            cur = cur < 0 ? k : k == cur ? cur : average(cur, k);
        }
        return cur;
    }

    private static int average(int a, int b) {
        int r = (((a >> 16) & 255) + ((b >> 16) & 255)) >> 1,
                g = (((a >> 8) & 255) + ((b >> 8) & 255)) >> 1,
                bl = ((a & 255) + (b & 255)) >> 1;
        return (r << 16) | (g << 8) | bl;
    }

    private BeaconColors() {}
}
