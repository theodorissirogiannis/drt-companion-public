package com.drtheory.companion.ui;

import static com.drtheory.companion.ui.Theme.ACCENT;

import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * A "Name: value" box that opens a scrolling list (the Shops tab's filters). Hand-drawn, driven by its screen: call {@link #drawHead}
 * with the other widgets and {@link #drawList} last (it starts a new stratum so the list covers items), forward clicks and scrolls
 * through {@link #click} / {@link #scroll}, and close it with {@link #close} (Esc). The state is a {@link DropdownModel}.
 */
public final class Dropdown {

    public static final int HEAD_H = 16, ROW_H = 12, BAR_W = 4;

    private final String name;
    private final IntConsumer picked;
    private final DropdownModel model = new DropdownModel();
    private int x, y, w;

    /** {@code picked} gets the option index the user chose. */
    public Dropdown(String name, IntConsumer picked) {
        this.name = name;
        this.picked = picked;
    }

    public DropdownModel model() {
        return model;
    }

    public boolean isOpen() {
        return model.isOpen();
    }

    public void close() {
        model.close();
    }

    public void place(int x, int y, int w) {
        this.x = x;
        this.y = y;
        this.w = w;
    }

    /** The list's rectangle below the box: {x, y, w, h}. */
    private int[] list() {
        return new int[] {x, y + HEAD_H, w, model.visibleRows() * ROW_H + 2};
    }

    public boolean overHead(double mx, double my) {
        return mx >= x && mx < x + w && my >= y && my < y + HEAD_H;
    }

    public boolean overList(double mx, double my) {
        if (!model.isOpen()) return false;
        int[] l = list();
        return mx >= l[0] && mx < l[0] + l[2] && my >= l[1] && my < l[1] + l[3];
    }

    public void drawHead(GuiGraphicsExtractor g, Font font, int mx, int my, boolean active) {
        boolean hov = overHead(mx, my), open = model.isOpen();
        g.fill(x, y, x + w, y + HEAD_H, active ? 0xFF1E3A5F : hov || open ? 0xFF334155 : Theme.ROW);
        g.fill(x, y + HEAD_H - 2, x + w, y + HEAD_H, active ? ACCENT : 0xFF475569);
        g.text(
                font,
                FitText.cut(font, name + ": " + model.selectedLabel(), w - 18),
                x + 5,
                y + 4,
                active ? 0xFFFFFFFF : 0xFFA0A8B8,
                false);
        g.text(font, open ? "▴" : "▾", x + w - 10, y + 4, 0xFFA0A8B8, false);
    }

    /** Draws the open list above everything drawn so far; nothing when closed. */
    public void drawList(GuiGraphicsExtractor g, Font font, int mx, int my) {
        if (!model.isOpen()) return;
        int[] l = list();
        List<String> opts = model.options();
        g.nextStratum();
        g.fill(l[0] - 1, l[1] - 1, l[0] + l[2] + 1, l[1] + l[3] + 1, 0xFF475569);
        g.fill(l[0], l[1], l[0] + l[2], l[1] + l[3], 0xFF111827);
        int textW = l[2] - 8 - (model.needsScrollbar() ? BAR_W + 2 : 0);
        for (int row = 0; row < model.visibleRows(); row++) {
            int i = model.optionAt(row), ry = l[1] + 1 + row * ROW_H;
            if (i < 0) break;
            boolean sel = i == model.selected(),
                    hov =
                            mx >= l[0]
                                    && mx < l[0] + l[2] - (model.needsScrollbar() ? BAR_W + 2 : 0)
                                    && my >= ry
                                    && my < ry + ROW_H;
            if (sel) g.fill(l[0], ry, l[0] + l[2], ry + ROW_H, 0xFF1E3A5F);
            else if (hov) g.fill(l[0], ry, l[0] + l[2], ry + ROW_H, 0xFF334155);
            g.text(font, FitText.cut(font, opts.get(i), textW), l[0] + 5, ry + 2, sel ? 0xFFFFFFFF : 0xFFC7CDD8, false);
        }
        if (model.needsScrollbar()) {
            int bx = l[0] + l[2] - BAR_W - 1, by = l[1] + 1, bh = l[3] - 2;
            g.fill(bx, by, bx + BAR_W, by + bh, Theme.ROW);
            int[] t = DropdownModel.thumb(bh, opts.size(), model.visibleRows(), model.scroll());
            g.fill(bx, by + t[0], bx + BAR_W, by + t[0] + t[1], Theme.MUTED);
        }
    }

    /**
     * A left click at ({@code mx}, {@code my}). Closed: a click on the box opens it. Open: a row selects it, the box closes it, any other
     * click closes it. Returns true when the click was used (an open list swallows every click); The chosen index goes to the constructor's callback.
     */
    public boolean click(double mx, double my) {
        if (!model.isOpen()) {
            if (!overHead(mx, my)) return false;
            model.open();
            return true;
        }
        if (overList(mx, my)) {
            int[] l = list();
            boolean onBar = model.needsScrollbar() && mx >= l[0] + l[2] - BAR_W - 2;
            if (!onBar) {
                int i = model.optionAt((int) ((my - l[1] - 1) / ROW_H));
                if (i >= 0 && model.select(i)) picked.accept(i);
            }
            return true;
        }
        model.close();
        return true;
    }

    /** Mouse wheel over the open list scrolls it; returns true when it did (or the list is under the pointer). */
    public boolean scroll(double mx, double my, double dy) {
        if (!overList(mx, my)) return false;
        model.scrollBy(dy > 0 ? -1 : 1);
        return true;
    }
}
