package com.drtheory.companion.ui;

import java.util.function.Function;
import net.minecraft.client.gui.screens.Screen;

/**
 * Where the collapsible panels and handles go beside a container screen (pure). An expanded panel is right of the container (left of it
 * when the screen is too narrow); while one is expanded every other panel is hidden entirely ({@link PanelGroup}). Collapsed, the
 * handles stack as a column at the container's right edge in registration order (Orbing on top).
 */
public final class PanelLayout {

    public static final int HANDLE_W = 20, HANDLE_H = 36, SCREEN_W = 176, BOX_H = 166, GAP = 4;

    public record Rect(int x, int y, int w, int h) {}

    /** What a frame's panel states are computed from: the screen size, the container's left edge, and whether it is a shop screen, and whether the collapsed tabs stay on screen while a panel is open (the restyled inventory). */
    public record Ctx(int w, int h, int left, boolean inShop, boolean tabsStay) {

        public Ctx(int w, int h, int left, boolean inShop) {
            this(w, h, left, inShop, false);
        }
    }

    /** The panels beside the inventory and shop screens: Orbing, then Shopping; a new panel joins with one {@code register} line. */
    public static final PanelGroup<Ctx> PANELS = new PanelGroup<>();

    private static Function<Screen, Ctx> ctxOf = s -> new Ctx(s.width, s.height, 0, false);

    /** Sets how a frame's {@link Ctx} is taken from the screen (Shopping knows whether it is a shop). */
    public static void ctxProvider(Function<Screen, Ctx> provider) {
        ctxOf = provider;
        ctxInstalled = true;
    }

    private static boolean ctxInstalled;

    /** Whether a provider was set (the wiring test). */
    public static boolean hasCtxProvider() {
        return ctxInstalled;
    }

    /** The frame's state for {@link #PANELS}. */
    public static Ctx ctx(Screen s) {
        return ctxOf.apply(s);
    }

    /** The widest a docked side panel gets (a long row is trimmed, never widens it). */
    public static final int SIDE_MAX_W = 260;

    /** The gap between the container and a docked panel, and the least kept free at the screen's edge. */
    public static final int DOCK_GAP = 4, EDGE = 4;

    /**
     * The width a side panel docked right of a container ending at {@code containerRight} may take: what the screen leaves
     * right of it, capped at {@link #SIDE_MAX_W}. A panel never exceeds it, so it never moves over the container.
     */
    public static int sideWidth(int screenW, int containerRight) {
        return Math.max(0, Math.min(SIDE_MAX_W, screenW - containerRight - DOCK_GAP - EDGE));
    }

    /** The expanded panel's x: right of the container, else left of it, else -1 (it fits nowhere). */
    public static int panelX(int screenW, int left) {
        int w = PanelDraw.W, right = left + SCREEN_W + 6, leftX = left - w - 6;
        if (right + w <= screenW - 4) return right;
        return leftX >= 4 ? leftX : -1;
    }

    /** The expanded panel's rectangle when it is {@code panelH} tall and centred vertically; null when it fits nowhere. */
    public static Rect panelRect(int screenW, int screenH, int left, int panelH) {
        int x = panelX(screenW, left);
        return x < 0 ? null : new Rect(x, Math.max(4, (screenH - panelH) / 2), PanelDraw.W, panelH);
    }

    /**
     * Where the Augment and Orbing panels stand when {@code ph} tall: 6 px right of {@code right} (the container's right
     * edge), else left of {@code left}, never closer than 4 px to the screen's left edge; centred vertically.
     */
    public static Rect sideRect(int screenW, int screenH, int left, int right, int ph) {
        int x = right + 6;
        if (x + PanelDraw.W > screenW - 4) x = Math.max(4, left - PanelDraw.W - 6);
        return new Rect(x, Math.max(4, (screenH - ph) / 2), PanelDraw.W, ph);
    }

    static boolean hits(Rect a, Rect b) {
        return b != null
                && a.x() < b.x() + b.w()
                && b.x() < a.x() + a.w()
                && a.y() < b.y() + b.h()
                && b.y() < a.y() + a.h();
    }

    /**
     * A handle's top-left. {@code stack} is its slot in the column ({@link PanelGroup#handleSlot}): 0 is level with the container's
     * top, each next one under the one before. Handles only show while no panel is expanded, so only the container is kept clear of;
     * on a narrow screen the column moves to the left or a corner.
     */
    public static int[] handle(int stack, int screenW, int screenH, int left, int top) {
        Rect box = new Rect(left, top, SCREEN_W, BOX_H);
        int cy = top + 8 + stack * (HANDLE_H + GAP);
        int[][] c = {
            {left + SCREEN_W + 2, cy},
            {left - HANDLE_W - 2, cy},
            {screenW - HANDLE_W - 2, 4 + stack * (HANDLE_H + GAP)},
            {2, 4 + stack * (HANDLE_H + GAP)}
        };
        for (int[] p : c) {
            Rect r = new Rect(p[0], Math.max(4, Math.min(p[1], screenH - HANDLE_H - 4)), HANDLE_W, HANDLE_H);
            if (r.x() >= 0 && r.x() + HANDLE_W <= screenW && r.y() + HANDLE_H <= screenH && !hits(r, box))
                return new int[] {r.x(), r.y()};
        }
        return new int[] {2, 4 + stack * (HANDLE_H + GAP)}; // nothing is free (a tiny window)
    }

    private PanelLayout() {}
}
