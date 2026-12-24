package com.drtheory.companion.api.v0.ui;

/** What a {@link UiNode.Canvas} draws each frame. A throw is isolated by the host: the canvas draws nothing that frame. */
@FunctionalInterface
public interface CanvasDraw {

    /**
     * Draws the canvas.
     *
     * @param painter local coordinates, clipped to {@code width x height}
     * @param width the canvas width the host gave it, in pixels
     * @param height the canvas height the host gave it, in pixels
     * @param partialTick the frame's partial tick
     */
    void draw(Painter painter, int width, int height, float partialTick);

    /** The mouse value of a canvas the mouse is not over (and of every canvas in the game HUD, which has no mouse). */
    int OUTSIDE = Integer.MIN_VALUE;

    /**
     * Draws the canvas knowing where the mouse is: {@code mouseX}/{@code mouseY} are canvas-local pixels, or {@link #OUTSIDE}
     * for both when the mouse is not over this canvas. Hosts call this one; the default ignores the mouse and calls the
     * four-argument draw, so a canvas that needs hover is made with {@link #hover}.
     */
    default void draw(Painter painter, int width, int height, float partialTick, int mouseX, int mouseY) {
        draw(painter, width, height, partialTick);
    }

    /** A canvas that reacts to the mouse (a tooltip over a row); it draws with {@link #OUTSIDE} where there is no mouse. */
    static CanvasDraw hover(HoverDraw d) {
        return new CanvasDraw() {
            @Override
            public void draw(Painter painter, int width, int height, float partialTick) {
                d.draw(painter, width, height, partialTick, OUTSIDE, OUTSIDE);
            }

            @Override
            public void draw(Painter painter, int width, int height, float partialTick, int mouseX, int mouseY) {
                d.draw(painter, width, height, partialTick, mouseX, mouseY);
            }
        };
    }

    /** The draw of a hover canvas. */
    @FunctionalInterface
    interface HoverDraw {
        void draw(Painter painter, int width, int height, float partialTick, int mouseX, int mouseY);
    }
}
