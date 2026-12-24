package com.drtheory.companion.core.text;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the buttons of a DR dialog's body are (pure). The buttons of DR's menus (smith and Enchanter tabs, Augment / Imprint, the
 * profile tabs, shard rows, skill tree nodes, collection buttons) are not widgets: they are glyph art in the fonts
 * {@code dungeonrealms:menu} and {@code menu_1..menu_8}, one component per glyph. Every code point of {@code U+E500..E5FF} is a piece
 * of a button frame; its state is {@code (cp >> 4) & 7}: 0 normal (carries the click), 1 selected / open (green), 2 greyed (no
 * click); the wide families {@code E50x..E52x} and the small square ones {@code E58x..E5Ax} follow the same rule. {@code U+E000..E01F}
 * are spacers (advance only, some negative: they move the pen). A button is a run of frame pieces of one state on one line, spacers
 * between them included. Other glyphs (the icons drawn over a frame, section bars, the labels in DR's text fonts) end nothing and
 * stay as DR draws them.
 * <p>
 * A line is given as its glyphs with the advance each moves the pen by.
 */
public final class DialogButtons {

    /** One glyph of a line and the px its draw moves the pen right (negative for the spacers that move it back). */
    public record Glyph(int cp, int advance, boolean menu, boolean item, boolean click) {
        /** A glyph of the menu font without a click (what the pure tests mostly need). */
        public Glyph(int cp, int advance) {
            this(cp, advance, true, false, false);
        }
    }

    /**
     * A button on a line: its x-range ({@code x}, {@code w}) from the line's start, whether it is the open tab and whether it is the
     * greyed one (no click).
     */
    public record Box(int x, int w, boolean open, boolean off) {
        public Box(int x, int w, boolean open) {
            this(x, w, open, false);
        }
    }

    /** What a glyph really draws, in screen px (the baked glyph's left, top, right and bottom, which include the font's shift). */
    public record Drawn(float left, float top, float right, float bottom) {}

    /** A box's screen rectangle ({@code x, y, w, h}). */
    public record Frame(Box box, int x, int y, int w, int h) {}

    /** The buttons of a line and which of its glyphs are their art (the ones to leave out of the draw). */
    public record Found(List<Box> boxes, boolean[] art) {}

    private DialogButtons() {}

    /** Whether {@code cp} is a piece of a button's art (normal, selected or greyed). */
    public static boolean isArt(int cp) {
        return cp >= 0xE500 && cp <= 0xE5FF;
    }

    /** The state of a frame piece: 0 normal, 1 selected / open, 2 greyed (the states 3..7 are read as normal). */
    public static int state(int cp) {
        int s = (cp >> 4) & 7;
        return s <= 2 ? s : 0;
    }

    /** Whether {@code cp} is a piece of the greyed (disabled) button's art. */
    public static boolean isOffArt(int cp) {
        return isArt(cp) && state(cp) == 2;
    }

    /** Whether {@code cp} is a piece of an item slot's frame (the "Pick an item" page). */
    public static boolean isSlotArt(int cp) {
        return cp >= 0xE3D0 && cp <= 0xE3DF;
    }

    /**
     * Whether {@code cp} is an icon tab: one glyph of the menu font with its frame baked in (the profile's row of tabs, the small icon
     * buttons of the collection, store and social pages), {@code U+E300..E33F}.
     */
    public static boolean isIconTab(int cp) {
        return cp >= 0xE300 && cp <= 0xE33F;
    }

    /** An icon tab of a line: the glyph's index and whether it is the selected one (the one without a click while another has one). */
    public record IconTab(int index, boolean selected) {}

    /** The icon tabs of {@code line} in order, and which glyphs they are ({@code art}). */
    public record Icons(List<IconTab> tabs, boolean[] art) {}

    /** The icon tabs of {@code line}: glyphs of the menu font in {@link #isIconTab}'s range. */
    public static Icons findIcons(List<Glyph> line) {
        boolean[] art = new boolean[line.size()];
        boolean anyClick = false;
        for (int i = 0; i < art.length; i++) {
            Glyph g = line.get(i);
            art[i] = g.menu() && isIconTab(g.cp());
            anyClick |= art[i] && g.click();
        }
        List<IconTab> tabs = new ArrayList<>();
        for (int i = 0; i < art.length; i++)
            if (art[i]) tabs.add(new IconTab(i, anyClick && !line.get(i).click()));
        return new Icons(tabs, art);
    }

    private static int family(int cp) {
        return state(cp);
    }

    /** Whether {@code cp} is a piece of the open tab's art. */
    public static boolean isOpenArt(int cp) {
        return isArt(cp) && state(cp) == 1;
    }

    /** Whether {@code cp} is a spacer glyph (advance only). */
    public static boolean isSpacer(int cp) {
        return cp >= 0xE000 && cp <= 0xE01F;
    }

    /** The buttons of {@code line}, left to right, and the art glyphs that draw them. */
    public static Found find(List<Glyph> line) {
        return scan(line, DialogButtons::isArt, DialogButtons::family, true, true);
    }

    /** The item slot frames of {@code line}, left to right, and the frame glyphs. */
    public static Found findSlots(List<Glyph> line) {
        return scan(line, DialogButtons::isSlotArt, cp -> 0, true, false);
    }

    private static Found scan(
            List<Glyph> line,
            java.util.function.IntPredicate isArt,
            java.util.function.IntUnaryOperator family,
            boolean menuOnly,
            boolean capsSplit) {
        int n = line.size();
        boolean[] art = new boolean[n];
        List<Box> boxes = new ArrayList<>();
        int pen = 0;
        int lo = 0, hi = 0;
        boolean inBox = false;
        int fam = 0;
        for (int i = 0; i < n; i++) {
            Glyph g = line.get(i);
            if (isArt.test(g.cp()) && (g.menu() || !menuOnly)) {
                int thisFam = family.applyAsInt(g.cp());
                // A frame's left cap (low nibble 0) starts a new button: DR draws neighbours as cap, middles, right cap
                // each.
                boolean leftCap = capsSplit && (g.cp() & 0xF) == 0;
                if (inBox && (thisFam != fam || leftCap)) {
                    boxes.add(box(lo, hi, fam));
                    inBox = false;
                }
                art[i] = true;
                int a = Math.min(pen, pen + g.advance()), b = Math.max(pen, pen + g.advance());
                if (!inBox) {
                    lo = a;
                    hi = b;
                    fam = thisFam;
                    inBox = true;
                } else {
                    lo = Math.min(lo, a);
                    hi = Math.max(hi, b);
                }
            } else if (!isSpacer(g.cp()) && inBox) {
                boxes.add(box(lo, hi, fam));
                inBox = false;
            }
            pen += g.advance();
        }
        if (inBox) boxes.add(box(lo, hi, fam));
        boxes.removeIf(b -> b.w() <= 0);
        return new Found(boxes, art);
    }

    private static Box box(int lo, int hi, int fam) {
        return new Box(lo, hi - lo, fam == 1, fam == 2);
    }

    /** Room kept above and below a button's label inside its box. */
    public static final int LABEL_PAD = 2;

    /** The rectangle of a body widget the boxes are clipped to ({@code left}, {@code right} in screen px). */
    public record Clip(int left, int right) {
        public static final Clip NONE = new Clip(Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    /**
     * The screen rectangle of each button box of {@code found}: the union of the opaque rectangles of its frame pieces
     * ({@code opaque[i]} is glyph i's drawn art, see {@link GlyphBounds}), so DR's own button size is kept and the labels and
     * icons drawn over the art sit inside by construction. A box none of whose pieces has a known opaque rectangle falls back to
     * the estimate: horizontally the pen extents of its art run (from {@code lineLeft}) plus {@code padX}, vertically the drawn
     * line of the labels in the box plus {@link #LABEL_PAD} ({@code fallbackTop}/{@code fallbackH} when it has no label), never
     * taller than {@code pitch} (the line pitch, when positive). Every box is clipped to {@code clip}; a box clipped to nothing is
     * left out. {@code drawn[i]} is glyph i's whole cell (null: it draws nothing).
     */
    public static List<Frame> frames(
            List<Glyph> line,
            Found found,
            Drawn[] drawn,
            Drawn[] opaque,
            int lineLeft,
            int fallbackTop,
            int fallbackH,
            int padX,
            int pitch,
            Clip clip) {
        int[] pens = pens(line);
        List<Frame> out = new ArrayList<>();
        for (Box b : found.boxes()) {
            Drawn art = artRect(line, found, opaque, pens, b);
            if (art != null) {
                int l = Math.max((int) Math.floor(art.left()), clip.left());
                int r = Math.min((int) Math.ceil(art.right()), clip.right());
                int y = (int) Math.floor(art.top());
                if (r > l) out.add(new Frame(b, l, y, r - l, (int) Math.ceil(art.bottom()) - y));
                continue;
            }
            int l = Math.max(lineLeft + b.x() - padX, clip.left());
            int r = Math.min(lineLeft + b.x() + b.w() + padX, clip.right());
            if (r <= l) continue;
            float t = Float.MAX_VALUE, bt = -Float.MAX_VALUE;
            for (int i = 0; i < line.size(); i++) {
                int cp = line.get(i).cp();
                if (drawn[i] == null
                        || found.art()[i]
                        || isSpacer(cp)
                        || cp >= 0xE000
                        || pens[i] < b.x()
                        || pens[i] >= b.x() + b.w()) continue;
                t = Math.min(t, drawn[i].top());
                bt = Math.max(bt, drawn[i].bottom());
            }
            int y, h;
            if (t > bt) {
                y = fallbackTop;
                h = fallbackH;
            } else {
                y = (int) Math.floor(t) - LABEL_PAD;
                h = (int) Math.ceil(bt) + LABEL_PAD - y;
            }
            if (pitch > 0 && h > pitch) {
                y += (h - pitch) / 2;
                h = pitch;
            }
            out.add(new Frame(b, l, y, r - l, h));
        }
        return out;
    }

    /** The union of the opaque rectangles of the frame pieces of {@code b}, or null when none is known. */
    private static Drawn artRect(List<Glyph> line, Found found, Drawn[] opaque, int[] pens, Box b) {
        float l = Float.MAX_VALUE, t = Float.MAX_VALUE, r = -Float.MAX_VALUE, bt = -Float.MAX_VALUE;
        boolean any = false;
        for (int i = 0; i < line.size(); i++) {
            if (!found.art()[i] || opaque[i] == null || pens[i] < b.x() || pens[i] >= b.x() + b.w()) continue;
            any = true;
            l = Math.min(l, opaque[i].left());
            t = Math.min(t, opaque[i].top());
            r = Math.max(r, opaque[i].right());
            bt = Math.max(bt, opaque[i].bottom());
        }
        return any ? new Drawn(l, t, r, bt) : null;
    }

    /**
     * The item slots of {@code line}: for each frame run ({@link #findSlots}) the square of the frame glyph's own rectangle
     * ({@code opaque[i]} where known, else its cell {@code drawn[i]}; the slot bitmap is a square, so the side is its width), which
     * the item glyph that follows sits in; when no frame glyph has a rectangle, a square centred on the item glyph's drawn
     * rectangle (1 px larger than it each side). A slot whose item glyph has no click while another item glyph
     * of the line has one is the picked item ({@code box().open()}). A frame without an item glyph after it is left out. Kept inside
     * {@code clip} horizontally.
     */
    public static List<Frame> slotFrames(List<Glyph> line, Found slots, Drawn[] drawn, Drawn[] opaque, Clip clip) {
        List<Frame> out = new ArrayList<>();
        boolean anyClick = false;
        for (Glyph g : line) anyClick |= g.item() && g.click();
        int[] first = new int[slots.boxes().size()];
        int[] last = new int[first.length];
        java.util.Arrays.fill(first, -1);
        int[] pens = pens(line);
        for (int i = 0; i < line.size(); i++) {
            if (!slots.art()[i]) continue;
            for (int k = 0; k < first.length; k++) {
                Box b = slots.boxes().get(k);
                if (pens[i] >= b.x() && pens[i] < b.x() + b.w()) {
                    if (first[k] < 0) first[k] = i;
                    last[k] = i;
                    break;
                }
            }
        }
        for (int k = 0; k < first.length; k++) {
            if (first[k] < 0) continue;
            for (int i = last[k] + 1; i < line.size() && !slots.art()[i]; i++) {
                if (!line.get(i).item() || drawn[i] == null) continue;
                Drawn d = frameRect(slots, first[k], last[k], drawn, opaque);
                int side;
                if (d != null) side = Math.round(d.right() - d.left());
                else {
                    d = drawn[i];
                    side = (int) Math.ceil(Math.max(d.right() - d.left(), d.bottom() - d.top())) + 2;
                }
                int x = Math.round((d.left() + d.right()) / 2f - side / 2f);
                int y = Math.round((d.top() + d.bottom()) / 2f - side / 2f);
                x = Math.max(clip.left(), Math.min(x, clip.right() - side));
                Box b = slots.boxes().get(k);
                boolean picked = anyClick && !line.get(i).click();
                out.add(new Frame(new Box(b.x(), b.w(), picked, false), x, y, side, side));
                break;
            }
        }
        return out;
    }

    /** The union of the rectangles of the frame glyphs {@code first..last} (opaque, else the cell), or null when none is known. */
    private static Drawn frameRect(Found slots, int first, int last, Drawn[] drawn, Drawn[] opaque) {
        float l = Float.MAX_VALUE, t = Float.MAX_VALUE, r = -Float.MAX_VALUE, b = -Float.MAX_VALUE;
        boolean any = false;
        for (int i = first; i <= last; i++) {
            Drawn d = opaque[i] != null ? opaque[i] : drawn[i];
            if (!slots.art()[i] || d == null) continue;
            any = true;
            l = Math.min(l, d.left());
            t = Math.min(t, d.top());
            r = Math.max(r, d.right());
            b = Math.max(b, d.bottom());
        }
        return any ? new Drawn(l, t, r, b) : null;
    }

    /**
     * The lowest edge of what a line draws: the opaque rectangle of a frame piece or icon where it is known, else the glyph's drawn
     * rectangle; spacers and glyphs that draw nothing are left out. {@link Float#NEGATIVE_INFINITY} for a blank line.
     */
    public static float bottom(List<Glyph> line, Drawn[] drawn, Drawn[] opaque) {
        float b = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < line.size(); i++) {
            Drawn d = opaque[i] != null ? opaque[i] : drawn[i];
            if (d == null || isSpacer(line.get(i).cp()) || line.get(i).advance() == 0) continue;
            b = Math.max(b, d.bottom());
        }
        return b;
    }

    /** The x of each glyph's start in {@code line} (the pen before it is drawn). */
    public static int[] pens(List<Glyph> line) {
        int[] out = new int[line.size()];
        int pen = 0;
        for (int i = 0; i < out.length; i++) {
            out[i] = pen;
            pen += line.get(i).advance();
        }
        return out;
    }
}
