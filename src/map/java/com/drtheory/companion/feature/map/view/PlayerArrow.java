package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.ui.CoreTokens;
import java.util.ArrayList;
import java.util.List;

/**
 * The geometry of the player's arrow on the minimaps: a notched dart (a tip, two wings and a notch in the back), white with a dark
 * outline. Pure maths; {@link MapRenderer#drawPlayer} fills the spans at real-pixel resolution, so a small arrow keeps clean edges
 * at any GUI scale.
 */
public final class PlayerArrow {

    /** The outline's colour. */
    public static final ColourToken OUTLINE = MapTokens.ARROW_OUTLINE;

    /** The body's colour. */
    public static final ColourToken BODY = CoreTokens.WHITE;

    /** Outline thickness in real pixels. */
    public static final double OUTLINE_PX = 1.5;

    /** Tip distance from the centre, in GUI pixels, at scale 1 (the fullscreen map's size). */
    public static final double TIP = 8.0;

    /** One horizontal run of filled pixels: row {@code y}, columns {@code x0} (inclusive) to {@code x1} (exclusive). */
    public record Span(int y, int x0, int x1) {}

    /**
     * The dart's corners (x0, y0, x1, y1, ...) around the origin, pointing along the unit vector (dx, dy), tip {@code r} from the
     * centre: tip, one wing, the notch, the other wing.
     */
    public static double[] dart(double dx, double dy, double r) {
        double px = -dy, py = dx; // perpendicular
        double[][] local = {{1.0, 0.0}, {-0.85, 0.72}, {-0.4, 0.0}, {-0.85, -0.72}};
        double[] out = new double[local.length * 2];
        for (int i = 0; i < local.length; i++) {
            out[2 * i] = (dx * local[i][0] + px * local[i][1]) * r;
            out[2 * i + 1] = (dy * local[i][0] + py * local[i][1]) * r;
        }
        return out;
    }

    /**
     * The pixel runs that fill a polygon, rows sampled at their centre (even-odd, so the notch stays open): the polygon is given in pixels
     * around the origin, the spans are in the same pixels.
     */
    public static List<Span> spans(double[] poly) {
        int n = poly.length / 2;
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            min = Math.min(min, poly[2 * i + 1]);
            max = Math.max(max, poly[2 * i + 1]);
        }
        List<Span> out = new ArrayList<>();
        for (int y = (int) Math.floor(min); y < (int) Math.ceil(max); y++) {
            double cy = y + 0.5;
            double[] xs = new double[n];
            int c = 0;
            for (int a = 0; a < n; a++) {
                int b = (a + 1) % n;
                double ya = poly[2 * a + 1], yb = poly[2 * b + 1];
                if ((ya <= cy) == (yb <= cy)) continue;
                xs[c++] = poly[2 * a] + (cy - ya) / (yb - ya) * (poly[2 * b] - poly[2 * a]);
            }
            java.util.Arrays.sort(xs, 0, c);
            for (int i = 0; i + 1 < c; i += 2) {
                int x0 = (int) Math.round(xs[i]), x1 = (int) Math.round(xs[i + 1]);
                if (x1 > x0) out.add(new Span(y, x0, x1));
            }
        }
        return out;
    }

    /** The outline's polygon for a body of tip distance {@code r} (real pixels): the same dart, grown by the outline's thickness. */
    public static double[] outline(double dx, double dy, double r) {
        return dart(dx, dy, r + OUTLINE_PX * 1.6);
    }

    private PlayerArrow() {}
}
