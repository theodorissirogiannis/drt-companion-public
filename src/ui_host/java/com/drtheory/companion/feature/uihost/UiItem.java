package com.drtheory.companion.feature.uihost;

import com.drtheory.companion.api.v0.ui.CanvasDraw;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.PanelDraw;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * One laid-out {@link UiNode}: its natural size and resolved texts ({@link #build}), its place ({@link #arrange}), its
 * drawing ({@link #draw}) and what a point hits ({@link #hit}). The shared design is the mod's panel look: the panel
 * background and edge, the accent title, muted labels, bright values, the track of a bar, the chip of a button, all in
 * {@link CoreTokens}. A canvas draws through {@link Painter#region}, isolated: a throw leaves it blank.
 */
final class UiItem {

    static final int PAD = PanelDraw.PAD;
    static final int ROW = PanelDraw.ROW;
    private static final int GAP = 2;
    /** Between the cells of a grid, both ways: edged buttons side by side or stacked read as separate buttons. */
    private static final int CELL_GAP = 4;
    /** Above a grid that follows another grid in a panel, so two rows of buttons read as two groups. */
    private static final int STACK_GAP = 3;

    private static final int FIELD_H = ROW + 3;
    static final int BAR_W = 6;
    private static final int SPLIT_GAP = 4;
    private static final int INSET = 4;

    final UiNode node;
    final List<UiItem> kids = new ArrayList<>();

    @Nullable
    Component a;

    @Nullable
    Component b;

    double fraction;
    /** ListView and Scroll: the scroll offset in use, its largest value, and the host's offsets by key (kept across rebuilds). */
    int scroll;

    int maxScroll;
    Map<String, Integer> scrolls = new HashMap<>();
    int nw;
    int nh;
    int x;
    int y;
    int w;
    int h;

    private UiItem(UiNode node) {
        this.node = node;
    }

    // ---- measuring

    /** Resolves the node's texts and measures it (and its children). */
    static UiItem build(UiNode node, Painter p) {
        return build(node, p, new HashMap<>());
    }

    /** {@link #build(UiNode, Painter)} with the host's scroll offsets of the lists and scroll regions in the tree. */
    static UiItem build(UiNode node, Painter p, Map<String, Integer> scrolls) {
        UiItem it = new UiItem(node);
        it.scrolls = scrolls;
        switch (node) {
            case UiNode.Panel n -> {
                int kw = 0;
                int kh = 0;
                for (UiNode c : n.children()) {
                    UiItem k = build(c, p, scrolls);
                    kh += stackGap(it.kids, k);
                    it.kids.add(k);
                    kw = Math.max(kw, k.nw);
                    kh += k.nh;
                }
                int tw = n.title() == null ? 0 : p.width(n.title());
                int pad = n.bare() ? 0 : PAD;
                it.nw = Math.max(kw, tw) + 2 * pad;
                it.nh = kh + 2 * pad + (n.title() == null ? 0 : ROW);
            }
            case UiNode.Title n -> {
                it.a = n.text();
                it.nw = p.width(n.text());
                it.nh = ROW;
            }
            case UiNode.Line n -> {
                it.a = n.left().get();
                it.b = n.right().get();
                int rw = it.b.getString().isEmpty() ? 0 : p.width(it.b) + 4 * GAP;
                it.nw = p.width(it.a) + rw;
                it.nh = ROW;
            }
            case UiNode.Bar n -> {
                it.fraction = Math.max(0, Math.min(1, n.fraction().getAsDouble()));
                if (n.label() != null) it.a = n.label().get();
                it.nw = 80;
                it.nh = ROW;
            }
            case UiNode.Icon n -> {
                it.nw = n.size();
                it.nh = n.size();
            }
            case UiNode.Grid n -> {
                int cw = 0;
                int ch = 0;
                for (UiNode c : n.children()) {
                    UiItem k = build(c, p, scrolls);
                    it.kids.add(k);
                    cw = Math.max(cw, k.nw);
                    ch = Math.max(ch, k.nh);
                }
                int rows = (it.kids.size() + n.columns() - 1) / n.columns();
                it.nw = n.columns() * cw + (n.columns() - 1) * CELL_GAP;
                if (n.packed()) {
                    it.nw = 0;
                    for (int i = 0; i < it.kids.size(); i += n.columns())
                        it.nw = Math.max(it.nw, rowWidth(it.kids, i, n.columns()));
                }
                it.nh = rows * ch + Math.max(0, rows - 1) * CELL_GAP;
            }
            case UiNode.Field n -> {
                // a field with a hint is as wide as the hint needs (a level box); one without is a search-sized box
                it.nw = n.hint() == null ? 100 : Math.max(36, p.width(n.hint()) + 2 * PAD);
                it.nh = FIELD_H;
            }
            case UiNode.Button n -> {
                it.a = n.label();
                it.nw = p.width(n.label()) + 2 * PAD;
                it.nh = FIELD_H;
            }
            case UiNode.Choice n -> {
                it.a = n.label();
                it.b = n.selected() < 0 ? Component.empty() : n.options().get(n.selected());
                int widest = p.width(it.shown());
                for (Component o : n.options())
                    widest = Math.max(
                            widest,
                            p.width(Component.empty()
                                    .append(n.label())
                                    .append(": ")
                                    .append(o)));
                it.nw = widest + 2 * PAD;
                it.nh = FIELD_H;
            }
            case UiNode.ScreenRoot n -> {}
            case UiNode.Split n -> {
                UiItem l = build(n.left(), p, scrolls);
                UiItem r = build(n.right(), p, scrolls);
                it.kids.add(l);
                it.kids.add(r);
                it.nw = n.leftWidth() + SPLIT_GAP + r.nw;
                it.nh = Math.max(l.nh, r.nh);
            }
            case UiNode.Stack n -> {
                UiItem hd = build(n.header(), p, scrolls);
                UiItem bd = build(n.body(), p, scrolls);
                it.kids.add(hd);
                it.kids.add(bd);
                it.nw = Math.max(hd.nw, bd.nw);
                it.nh = hd.nh + SPLIT_GAP + bd.nh;
            }
            case UiNode.ListView n -> {
                int cw = 0;
                for (UiNode.ListView.Row r : n.rows()) {
                    UiItem k = build(r.content(), p, scrolls);
                    it.kids.add(k);
                    cw = Math.max(cw, k.nw);
                }
                it.nw = cw + 2 * INSET + BAR_W;
                it.nh = n.rows().size() * n.rowHeight();
            }
            case UiNode.Scroll n -> {
                UiItem k = build(n.child(), p, scrolls);
                it.kids.add(k);
                it.nw = k.nw + 2 * INSET + BAR_W;
                it.nh = k.nh + 2 * INSET;
            }
            case UiNode.Spacer n -> it.nh = n.height();
            case UiNode.Canvas n -> {
                it.nw = n.width() == UiNode.Canvas.FRAME
                        ? p.frameWidth()
                        : n.width() == UiNode.Canvas.FILL ? 0 : n.width();
                it.nh = n.height() == UiNode.Canvas.FRAME
                        ? p.frameHeight()
                        : n.height() == UiNode.Canvas.FILL ? 0 : n.height();
            }
        }
        return it;
    }

    // ---- placing

    /** Places the item with its corner at {@code (px, py)}, {@code width} wide; its children follow. */
    void arrange(int px, int py, int width) {
        arrange(px, py, width, -1);
    }

    /** {@link #arrange(int, int, int)} where a split, list or scroll region takes {@code fillH} pixels of height (-1: its own). */
    void arrange(int px, int py, int width, int fillH) {
        x = px;
        y = py;
        boolean fixed = node instanceof UiNode.Icon
                || node instanceof UiNode.Canvas
                || node instanceof UiNode.Button
                || node instanceof UiNode.Choice;
        // A fixed canvas wider than the room it is given (a table in a docked panel capped to the side room) is
        // narrowed to it.
        w = node instanceof UiNode.Canvas cv && cv.width() != UiNode.Canvas.FILL
                ? Math.min(nw, Math.max(width, 0))
                : fixed && !(node instanceof UiNode.Canvas) ? nw : Math.max(width, 0);
        boolean fills = node instanceof UiNode.Split
                || node instanceof UiNode.Stack
                || node instanceof UiNode.ListView
                || node instanceof UiNode.Scroll
                || node instanceof UiNode.Canvas cv2 && cv2.height() == UiNode.Canvas.FILL;
        h = fills && fillH >= 0 ? fillH : nh;
        switch (node) {
            case UiNode.Split n -> {
                kids.get(0).arrange(px, py, n.leftWidth(), h);
                kids.get(1).arrange(px + n.leftWidth() + SPLIT_GAP, py, w - n.leftWidth() - SPLIT_GAP, h);
            }
            case UiNode.Stack n -> {
                int top = kids.get(0).nh + SPLIT_GAP;
                kids.get(0).arrange(px, py, w);
                kids.get(1).arrange(px, py + top, w, Math.max(0, h - top));
            }
            case UiNode.ListView n -> {
                maxScroll = Math.max(0, n.rows().size() * n.rowHeight() - h);
                scroll = Math.max(0, Math.min(maxScroll, scrolls.getOrDefault(n.key(), 0)));
                scrolls.put(n.key(), scroll);
                int rw = w - 2 * INSET - BAR_W;
                for (int i = 0; i < kids.size(); i++) {
                    UiItem k = kids.get(i);
                    k.arrange(
                            px + INSET, py + i * n.rowHeight() - scroll + Math.max(0, (n.rowHeight() - k.nh) / 2), rw);
                }
            }
            case UiNode.Scroll n -> {
                UiItem k = kids.get(0);
                maxScroll = Math.max(0, k.nh + 2 * INSET - h);
                scroll = Math.max(0, Math.min(maxScroll, scrolls.getOrDefault(n.key(), 0)));
                scrolls.put(n.key(), scroll);
                k.arrange(px + INSET, py + INSET - scroll, w - 2 * INSET - BAR_W);
            }
            case UiNode.Panel n -> {
                int pad = n.bare() ? 0 : PAD;
                int cy = py + pad + (n.title() == null ? 0 : ROW);
                for (int i = 0; i < kids.size(); i++) {
                    UiItem k = kids.get(i);
                    cy += stackGap(kids.subList(0, i), k);
                    k.arrange(px + pad, cy, w - 2 * pad);
                    cy += k.nh;
                }
            }
            case UiNode.Grid n -> {
                int cols = n.columns();
                int cw = (w - (cols - 1) * CELL_GAP) / cols;
                int ch = 0;
                for (UiItem k : kids) ch = Math.max(ch, k.nh);
                if (n.packed()) {
                    for (int i = 0; i < kids.size(); i++) {
                        if (i % cols == 0) packX = px;
                        UiItem k = kids.get(i);
                        int kw = Math.max(0, Math.min(k.nw, px + w - packX));
                        k.arrange(packX, py + (i / cols) * (ch + CELL_GAP), kw);
                        packX += kw + CELL_GAP;
                    }
                    break;
                }
                for (int i = 0; i < kids.size(); i++) {
                    UiItem k = kids.get(i);
                    k.arrange(px + (i % cols) * (cw + CELL_GAP), py + (i / cols) * (ch + CELL_GAP), cw);
                    // a button or choice fills its cell, so a row of them reads as one even row, not labels with gaps
                    if (k.node instanceof UiNode.Button || k.node instanceof UiNode.Choice) k.w = cw;
                }
            }
            default -> {}
        }
    }

    // ---- drawing

    /** What the drawing needs besides the painter: the mouse, the frame's partial tick, the focused field. */
    record Ctx(
            int mouseX,
            int mouseY,
            float partialTick,
            @Nullable String focus,
            boolean flat,
            boolean unclipped) {

        Ctx(int mouseX, int mouseY, float partialTick, @Nullable String focus, boolean flat) {
            this(mouseX, mouseY, partialTick, focus, flat, false);
        }

        Ctx withMouse(int x, int y) {
            return new Ctx(x, y, partialTick, focus, flat, unclipped);
        }

        /** The same context where a canvas may draw beside its box (the game HUD surfaces; screens clip). */
        Ctx asUnclipped() {
            return new Ctx(mouseX, mouseY, partialTick, focus, flat, true);
        }

        /** The same context with the mouse outside everything (the game HUD has no mouse). */
        Ctx withoutMouse() {
            return withMouse(CanvasDraw.OUTSIDE, CanvasDraw.OUTSIDE);
        }
    }

    /** Draws the item and its children; a flat draw leaves out panel backgrounds (a slot decoration). */
    void draw(Painter p, Ctx c) {
        switch (node) {
            case UiNode.Panel n -> {
                if (!c.flat() && !n.bare()) {
                    p.fill(x, y, w, h, CoreTokens.BG);
                    p.outline(x, y, w, h, CoreTokens.SLATE_EDGE);
                }
                if (n.title() != null) p.text(n.title(), x + PAD, y + PAD, CoreTokens.ACCENT);
                for (UiItem k : kids) k.draw(p, c);
            }
            case UiNode.Title n -> p.text(n.text(), x, y + 1, CoreTokens.ACCENT);
            case UiNode.Line n -> {
                boolean right = b != null && !b.getString().isEmpty();
                int rightW = right ? p.width(b) + 4 * GAP : 0;
                // a line wider than its box ends in an ellipsis (the right-hand text keeps its place)
                Component left = p.width(a) <= w - rightW
                        ? a
                        : Component.literal(FitText.cut(p, a.getString(), Math.max(0, w - rightW), 1F));
                p.text(left, x, y + 1, n.leftToken() == null ? CoreTokens.MUTED : n.leftToken());
                if (right)
                    p.text(b, x + w - p.width(b), y + 1, n.rightToken() == null ? CoreTokens.VALUE : n.rightToken());
            }
            case UiNode.Bar n -> {
                p.fill(x, y + 1, w, ROW - 2, CoreTokens.ROW);
                p.fill(x, y + 1, (int) Math.round(w * fraction), ROW - 2, n.token());
                if (a != null) p.text(a, x + (w - p.width(a)) / 2, y + 1, CoreTokens.TEXT);
            }
            case UiNode.Icon n -> {
                if (n.item()) p.item(n.id(), x, y);
                else p.texture(n.id(), x, y, n.size(), n.size(), 0, 0, n.size(), n.size(), n.size(), n.size(), null);
            }
            case UiNode.Grid n -> {
                for (UiItem k : kids) k.draw(p, c);
            }
            case UiNode.Field n -> {
                boolean focused = n.key().equals(c.focus());
                p.fill(x, y, w, h, CoreTokens.FIELD);
                p.outline(x, y, w, h, focused ? CoreTokens.ACCENT : CoreTokens.SLATE_EDGE);
                Painter inner = p.region(x + 2, y, Math.max(0, w - 4), h);
                if (n.state().text().isEmpty() && !focused && n.hint() != null)
                    inner.text(n.hint(), 0, 2, CoreTokens.FAINT);
                else inner.text(Component.literal(n.state().text() + (focused ? "_" : "")), 0, 2, CoreTokens.TEXT);
            }
            case UiNode.Button n -> {
                p.fill(x, y, w, h, CoreTokens.CHIP);
                if (contains(c.mouseX(), c.mouseY())) p.fill(x, y, w, h, CoreTokens.HOVER);
                p.outline(x, y, w, h, CoreTokens.SLATE_EDGE);
                p.text(a, x + (w - p.width(a)) / 2, y + 2, CoreTokens.TEXT);
            }
            case UiNode.Choice n -> {
                p.fill(x, y, w, h, CoreTokens.CHIP);
                if (contains(c.mouseX(), c.mouseY())) p.fill(x, y, w, h, CoreTokens.HOVER);
                p.outline(x, y, w, h, CoreTokens.SLATE_EDGE);
                p.text(shown(), x + (w - p.width(shown())) / 2, y + 2, CoreTokens.TEXT);
            }
            case UiNode.Spacer n -> {}
            case UiNode.ScreenRoot n -> {}
            case UiNode.Split n -> {
                for (UiItem k : kids) k.draw(p, c);
            }
            case UiNode.Stack n -> {
                for (UiItem k : kids) k.draw(p, c);
            }
            case UiNode.ListView n -> {
                p.fill(x, y, w, h, CoreTokens.PANE);
                p.pushClip(x, y, w, h);
                boolean over = contains(c.mouseX(), c.mouseY());
                for (int i = 0; i < kids.size(); i++) {
                    int ry = y + i * n.rowHeight() - scroll;
                    if (ry + n.rowHeight() <= y || ry >= y + h) continue;
                    int rowW = w - BAR_W;
                    if (i == n.selected()) p.fill(x, ry, rowW, n.rowHeight() - 1, CoreTokens.SEL);
                    else if (over && c.mouseY() >= ry && c.mouseY() < ry + n.rowHeight() && c.mouseX() < x + rowW)
                        p.fill(x, ry, rowW, n.rowHeight() - 1, CoreTokens.HOVER);
                    kids.get(i).draw(p, c);
                }
                p.popClip();
                drawBar(p);
            }
            case UiNode.Scroll n -> {
                p.fill(x, y, w, h, CoreTokens.PANE);
                p.pushClip(x, y, w, h);
                kids.get(0).draw(p, contains(c.mouseX(), c.mouseY()) ? c : c.withoutMouse());
                p.popClip();
                drawBar(p);
            }
            case UiNode.Canvas n -> {
                Painter region = c.unclipped() ? p.regionUnclipped(x, y, w, h) : p.region(x, y, w, h);
                try {
                    boolean over = c.mouseX() >= x && c.mouseX() < x + w && c.mouseY() >= y && c.mouseY() < y + h;
                    n.draw()
                            .draw(
                                    region,
                                    w,
                                    h,
                                    c.partialTick(),
                                    over ? c.mouseX() - x : CanvasDraw.OUTSIDE,
                                    over ? c.mouseY() - y : CanvasDraw.OUTSIDE);
                } catch (RuntimeException | LinkageError e) {
                    StandardUiHost.failed("canvas " + n.key(), e);
                }
            }
        }
    }

    /** The space a panel leaves above {@code next}: {@link #STACK_GAP} when it is a grid right after another grid. */
    private static int stackGap(List<UiItem> before, UiItem next) {
        if (before.isEmpty() || !(next.node instanceof UiNode.Grid)) return 0;
        return before.get(before.size() - 1).node instanceof UiNode.Grid ? STACK_GAP : 0;
    }

    /** The x the next child of a packed grid starts at (while arranging). */
    private int packX;

    /** The natural width of the packed row of {@code cols} children starting at {@code from}. */
    private static int rowWidth(List<UiItem> kids, int from, int cols) {
        int sum = 0, n = 0;
        for (int i = from; i < Math.min(kids.size(), from + cols); i++, n++) sum += kids.get(i).nw;
        return sum + Math.max(0, n - 1) * CELL_GAP;
    }

    /** Choice: the label, then the selected option. */
    Component shown() {
        Component sel = b == null ? Component.empty() : b;
        return sel.getString().isEmpty()
                ? a
                : Component.empty().append(a).append(": ").append(sel);
    }

    /** The first list in the tree (depth first), or null. */
    @Nullable
    UiItem firstList() {
        if (node instanceof UiNode.ListView) return this;
        for (UiItem k : kids) {
            UiItem f = k.firstList();
            if (f != null) return f;
        }
        return null;
    }

    /** The choice with this key in the tree, or null. */
    @Nullable
    UiItem findChoice(String key) {
        if (node instanceof UiNode.Choice n && n.key().equals(key)) return this;
        for (UiItem k : kids) {
            UiItem f = k.findChoice(key);
            if (f != null) return f;
        }
        return null;
    }

    private int thumbH() {
        return Math.max(12, h * h / (h + maxScroll));
    }

    private void drawBar(Painter p) {
        if (maxScroll <= 0) return;
        p.fill(x + w - BAR_W + 1, y, BAR_W - 2, h, CoreTokens.ROW);
        int th = thumbH();
        int ty = y + (int) Math.round((double) (h - th) * scroll / maxScroll);
        p.fill(x + w - BAR_W + 1, ty, BAR_W - 2, th, CoreTokens.SLATE);
    }

    /** Whether the point is on the scroll bar of a list or scroll region that has one. */
    boolean onBar(double px, double py) {
        return maxScroll > 0 && contains(px, py) && px >= x + w - BAR_W;
    }

    /** The scroll offset that puts the bar's thumb centre at {@code py}. */
    int scrollFor(double py) {
        int th = thumbH();
        double f = (py - y - th / 2.0) / Math.max(1, h - th);
        return (int) Math.round(Math.max(0, Math.min(1, f)) * maxScroll);
    }

    /** ListView: the key of the row at {@code py}, or null. */
    @Nullable
    String rowAt(double py) {
        if (!(node instanceof UiNode.ListView n)) return null;
        int i = (int) Math.floor((py - y + scroll) / n.rowHeight());
        return i >= 0 && i < n.rows().size() ? n.rows().get(i).key() : null;
    }

    /** The key of a list or scroll region (its scrolls are kept under it), else null. */
    @Nullable
    String scrollKey() {
        return switch (node) {
            case UiNode.ListView n -> n.key();
            case UiNode.Scroll n -> n.key();
            default -> null;
        };
    }

    /** The deepest list or scroll region under the point, or null. */
    @Nullable
    UiItem scrollAt(double px, double py) {
        if (!contains(px, py)) return null;
        for (UiItem k : kids) {
            UiItem f = k.scrollAt(px, py);
            if (f != null) return f;
        }
        return scrollKey() == null ? null : this;
    }

    // ---- hit testing

    boolean contains(double px, double py) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }

    /** The deepest component with a key (button, field, canvas) under the point, or null. */
    @Nullable
    UiItem hit(double px, double py) {
        if (!contains(px, py)) return null;
        for (UiItem k : kids) {
            UiItem found = k.hit(px, py);
            if (found != null) return found;
        }
        return key() == null ? null : this;
    }

    /** The component key of a button, field or canvas; null for the others. */
    @Nullable
    String key() {
        return switch (node) {
            case UiNode.Button n -> n.key();
            case UiNode.Field n -> n.key();
            case UiNode.Canvas n -> n.key();
            case UiNode.Choice n -> n.key();
            case UiNode.ListView n -> n.key();
            case UiNode.Scroll n -> n.key();
            default -> null;
        };
    }
}
