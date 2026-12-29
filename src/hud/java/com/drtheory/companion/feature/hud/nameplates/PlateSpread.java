package com.drtheory.companion.feature.hud.nameplates;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps the health cards over mobs and players apart (pure, screen space): the nearest entity's card stays where it is, and every card
 * after it moves up until it overlaps no card placed before it and no body of a nearer entity, so each name reads cleanly and a card
 * never covers a player or mob in front of it. A card only ever moves up, never down over its own entity.
 */
public final class PlateSpread {

    /** A box on the screen: its middle's x, its bottom edge y and its size; it covers y - h .. y. */
    public record Box(float cx, float bottom, float w, float h) {
        float top() {
            return bottom - h;
        }

        boolean overlaps(Box o) {
            return Math.abs(cx - o.cx) * 2 < w + o.w && top() < o.bottom && o.top() < bottom;
        }
    }

    /** The farthest a card is moved: further and it stays at its entity (a pile that high would have no meaning). */
    static final float MAX_SHIFT = 160F;

    private static final float GAP = 1F;

    /**
     * The upward shift (0 or more px) of each card.
     *
     * @param cards the cards in priority order, nearest entity first
     * @param bodies the body of each card's entity on the screen (null when it has none), in the same order; a card also avoids the
     *     bodies of the entities before it
     */
    public static float[] shifts(List<Box> cards, List<Box> bodies) {
        float[] out = new float[cards.size()];
        List<Box> placed = new ArrayList<>();
        for (int i = 0; i < cards.size(); i++) {
            Box c = cards.get(i);
            float shift = 0;
            for (int pass = 0; pass < 64; pass++) {
                Box at = new Box(c.cx, c.bottom - shift, c.w, c.h);
                float topmost = Float.NaN;
                for (Box p : placed)
                    if (at.overlaps(p)) topmost = Float.isNaN(topmost) ? p.top() : Math.min(topmost, p.top());
                for (int j = 0; j < i; j++) {
                    Box b = bodies.get(j);
                    if (b != null && at.overlaps(b))
                        topmost = Float.isNaN(topmost) ? b.top() : Math.min(topmost, b.top());
                }
                if (Float.isNaN(topmost)) break;
                shift = c.bottom - (topmost - GAP);
            }
            if (shift > MAX_SHIFT) shift = 0;
            out[i] = shift;
            placed.add(new Box(c.cx, c.bottom - shift, c.w, c.h));
        }
        return out;
    }

    private PlateSpread() {}
}
