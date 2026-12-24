package com.drtheory.companion.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The one scroll bar every scrollable pane uses: a thin track with a thumb that is dragged with the mouse, or jumped to by a click on the
 * track. A pane calls {@link #update} each frame it draws (its content size, its view size and its offset, all in the pane's own unit:
 * rows, lines or pixels), then {@link #draw}; its mouse handlers call {@link #press}, {@link #drag} and {@link #release}, which answer
 * the new offset. The thumb maths is pure ({@link #thumbHeight}, {@link #thumbTop}, {@link #offsetAt}).
 */
public final class ScrollBar {

    /** The drawn width of the bar. */
    public static final int W = 4;

    private static final int MIN_THUMB = 12;
    private static final int GRAB = 3;

    private int x, top, h, content, view, offset;
    private boolean shown, dragging;
    private int grab;

    /** Where the bar sits ({@code x}, {@code top}, {@code h}) and the pane's content, view and current offset; hides itself when all fits. */
    public void update(int x, int top, int h, int content, int view, int offset) {
        this.x = x;
        this.top = top;
        this.h = h;
        this.content = content;
        this.view = view;
        this.offset = offset;
        shown = content > view && view > 0 && h > 0;
        if (!shown) dragging = false;
    }

    /** Takes the bar off for this frame (a screen calls it first thing, then its panes update the bars they draw). */
    public void hide() {
        shown = false;
        dragging = false;
    }

    /** Whether the bar is on show (the content is longer than the view). */
    public boolean shown() {
        return shown;
    }

    public boolean dragging() {
        return dragging;
    }

    public void draw(GuiGraphicsExtractor g, int mx, int my) {
        if (!shown) return;
        g.fill(x, top, x + W, top + h, CoreTokens.SCRIM_25.argb());
        int t = top + thumbTop(h, content, view, offset);
        boolean hot = dragging || contains(mx, my);
        g.fill(
                x,
                t,
                x + W,
                t + thumbHeight(h, content, view),
                hot ? CoreTokens.SCROLL_THUMB_HOT.argb() : CoreTokens.HOVER_STRONG.argb());
    }

    /** Whether the pointer is over the bar (a little wider than drawn, so it is easy to grab). */
    public boolean contains(double mx, double my) {
        return shown && mx >= x - GRAB && mx < x + W + GRAB && my >= top && my < top + h;
    }

    /**
     * A press at the pointer: on the thumb it starts a drag, on the track the thumb jumps there and a drag starts. Returns the new
     * offset, or -1 when the press missed the bar.
     */
    public int press(double mx, double my) {
        if (!contains(mx, my)) return -1;
        int t = top + thumbTop(h, content, view, offset), th = thumbHeight(h, content, view);
        grab = my >= t && my < t + th ? (int) my - t : th / 2;
        dragging = true;
        return drag(my);
    }

    /** The offset for a drag to {@code my}, or -1 when no drag is on. */
    public int drag(double my) {
        if (!dragging) return -1;
        return offsetAt(h, content, view, (int) my - grab - top);
    }

    public void release() {
        dragging = false;
    }

    // ---- pure maths

    /** The thumb's height: the share the view is of the content, at least 12 px and at most the track. */
    public static int thumbHeight(int trackH, int content, int view) {
        if (content <= view) return trackH;
        return Math.min(trackH, Math.max(MIN_THUMB, (int) ((long) trackH * view / content)));
    }

    /** The thumb's top below the track's top for {@code offset}. */
    public static int thumbTop(int trackH, int content, int view, int offset) {
        int range = content - view, free = trackH - thumbHeight(trackH, content, view);
        if (range <= 0 || free <= 0) return 0;
        return (int) ((long) free * Math.max(0, Math.min(range, offset)) / range);
    }

    /** The offset whose thumb top is {@code thumbTopPx} below the track's top, between 0 and {@code content - view}. */
    public static int offsetAt(int trackH, int content, int view, int thumbTopPx) {
        int range = content - view, free = trackH - thumbHeight(trackH, content, view);
        if (range <= 0 || free <= 0) return 0;
        int t = Math.max(0, Math.min(free, thumbTopPx));
        return (int) Math.round((double) t * range / free);
    }
}
