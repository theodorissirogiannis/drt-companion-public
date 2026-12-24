package com.drtheory.companion.api.v0.ui;

import com.drtheory.companion.core.id.Id;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Where a contribution sits by default; the player may move it and the host keeps the result. {@code SCREEN_SIDE}: {@code LEFT}
 * or {@code RIGHT} of the container. {@code SLOT}: the corner of the slot. Otherwise a point of the screen.
 *
 * @param edge the reference point
 * @param dx pixels from it to the right (GUI scale 1 units)
 * @param dy pixels from it downwards
 * @param world a WORLD anchor's position, or null
 * @param relative the target this anchor follows, or null for a point of the screen. With a target, {@code edge} is the
 *     contribution's own reference point and the offset is measured from the target's point {@link Relative#targetEdge()}
 */
public record UiAnchor(
        Edge edge,
        int dx,
        int dy,
        @Nullable Supplier<WorldPos> world,
        @Nullable Relative relative) {

    /**
     * What a relative anchor follows: a {@link VanillaPart} (its live bounds come from the core) or another contribution
     * (its placed rectangle, Move HUD offset included).
     *
     * @param target a {@link VanillaPart} id or a contribution id
     * @param targetEdge the point of the target's rectangle the offset is measured from
     * @param stacked a {@link UiAnchor#stacked} anchor: the host (the gap is the anchor's {@code dx}) picks the side and the alignment from where the target sits
     */
    public record Relative(Id target, Edge targetEdge, boolean stacked) {
        /** A plain follow of {@code target}'s {@code targetEdge} point. */
        public Relative(Id target, Edge targetEdge) {
            this(target, targetEdge, false);
        }
    }

    /** A point in the world (block coordinates, as the camera sees them). */
    public record WorldPos(double x, double y, double z) {}

    /** An anchor at an edge point with an offset (no world position). */
    public UiAnchor(Edge edge, int dx, int dy) {
        this(edge, dx, dy, null, null);
    }

    /** A world or screen anchor. */
    public UiAnchor(Edge edge, int dx, int dy, @Nullable Supplier<WorldPos> world) {
        this(edge, dx, dy, world, null);
    }

    /** The reference points. */
    public enum Edge {
        TOP_LEFT,
        TOP,
        TOP_RIGHT,
        LEFT,
        CENTER,
        RIGHT,
        BOTTOM_LEFT,
        BOTTOM,
        BOTTOM_RIGHT
    }

    /**
     * A WORLD contribution's anchor: the host draws it at {@code position}, projected onto the screen with
     * {@link UiFrame#project}, centred on the point; nothing is drawn while the point is behind the camera or the supplier
     * returns null.
     */
    public static UiAnchor world(Supplier<WorldPos> position) {
        return new UiAnchor(Edge.CENTER, 0, 0, position, null);
    }

    /**
     * The whole frame: the contribution's top-left corner at the frame's, with no margin, and it never stacks with others on
     * the same edge. For a contribution whose canvas is the frame's size (a screen tint). On {@link UiSurface#SCREEN_SIDE}
     * it is a frame layer: the host does not dock or collapse it, places it over the whole frame and draws it after the
     * docked panels; with {@link UiInput#NONE} it takes no click or scroll.
     */
    public static UiAnchor fill() {
        return to(VanillaPart.SCREEN, Edge.TOP_LEFT, Edge.TOP_LEFT, 0, 0);
    }

    /** Whether this is {@link #fill()}: the frame's top-left corner, no offset. */
    public boolean isFill() {
        return relative != null
                && relative.target().equals(VanillaPart.SCREEN)
                && relative.targetEdge() == Edge.TOP_LEFT
                && edge == Edge.TOP_LEFT
                && dx == 0
                && dy == 0;
    }

    /** {@code edge} with no offset. */
    public static UiAnchor at(Edge edge) {
        return new UiAnchor(edge, 0, 0);
    }

    /**
     * The contribution's {@code selfEdge} point sits at the {@code targetEdge} point of the vanilla part {@code part} (see
     * {@link VanillaPart}), moved by {@code dx, dy}. The core supplies the part's live bounds each frame; while it has none
     * the contribution falls back to the screen edge {@code selfEdge}.
     */
    public static UiAnchor to(Id part, Edge targetEdge, Edge selfEdge, int dx, int dy) {
        return new UiAnchor(selfEdge, dx, dy, null, new Relative(part, targetEdge));
    }

    /**
     * The contribution sits on the {@code side} ({@code LEFT}, {@code RIGHT}, {@code TOP} or {@code BOTTOM}) of the
     * contribution {@code target}, {@code gap} pixels away, aligned to its top (left for TOP and BOTTOM). The host places
     * {@code target} first; a cycle or a missing target falls back to the screen's top-left corner; a hidden target (or one that draws nothing)
     * collapses to a zero-size point at its own anchor, so the contribution sits where the target would have been.
     */
    public static UiAnchor after(Id target, Edge side, int gap) {
        return switch (side) {
            case RIGHT -> new UiAnchor(Edge.TOP_LEFT, gap, 0, null, new Relative(target, Edge.TOP_RIGHT));
            case LEFT -> new UiAnchor(Edge.TOP_RIGHT, -gap, 0, null, new Relative(target, Edge.TOP_LEFT));
            case BOTTOM -> new UiAnchor(Edge.TOP_LEFT, 0, gap, null, new Relative(target, Edge.BOTTOM_LEFT));
            case TOP -> new UiAnchor(Edge.BOTTOM_LEFT, 0, -gap, null, new Relative(target, Edge.TOP_LEFT));
            default -> throw new IllegalArgumentException("after() takes LEFT, RIGHT, TOP or BOTTOM: " + side);
        };
    }

    /**
     * The contribution sits against {@code target} on the side away from the frame edge the target is nearest: below it when
     * the target's centre is in the top half of the frame, above it when in the bottom half, {@code gap} pixels away, with its
     * left edge on the target's left edge when the target's centre is in the left half, its right edge on the target's right
     * edge otherwise. Ordinary for what grows from a corner panel (toasts under or above the stats panel) without knowing the
     * corner. Resolution, hidden and missing targets as for {@link #after}.
     */
    public static UiAnchor stacked(Id target, int gap) {
        return new UiAnchor(Edge.TOP_LEFT, gap, 0, null, new Relative(target, Edge.TOP_LEFT, true));
    }

    /**
     * The top-left corner of a contribution of size {@code nw x nh} stacked against the rectangle {@code t}
     * ({@code x, y, w, h}) in a frame {@code frameW x frameH}, {@code gap} pixels away; see {@link #stacked}.
     */
    public static int[] stackedPlace(int[] t, int nw, int nh, int gap, int frameW, int frameH) {
        boolean top = t[1] + t[3] / 2 < frameH / 2;
        boolean left = t[0] + t[2] / 2 < frameW / 2;
        return new int[] {left ? t[0] : t[0] + t[2] - nw, top ? t[1] + t[3] + gap : t[1] - gap - nh};
    }

    /** The x of {@code edge}'s point on the rectangle {@code {x, y, w, h}}. */
    public static int pointX(Edge edge, int[] r) {
        return switch (edge) {
            case TOP_LEFT, LEFT, BOTTOM_LEFT -> r[0];
            case TOP, CENTER, BOTTOM -> r[0] + r[2] / 2;
            default -> r[0] + r[2];
        };
    }

    /** The y of {@code edge}'s point on the rectangle {@code {x, y, w, h}}. */
    public static int pointY(Edge edge, int[] r) {
        return switch (edge) {
            case TOP_LEFT, TOP, TOP_RIGHT -> r[1];
            case LEFT, CENTER, RIGHT -> r[1] + r[3] / 2;
            default -> r[1] + r[3];
        };
    }
}
