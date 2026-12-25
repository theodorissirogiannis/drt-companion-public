package com.drtheory.companion.feature.uihost;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiFrame;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiRegistry;
import com.drtheory.companion.api.v0.ui.UiScreen;
import com.drtheory.companion.api.v0.ui.UiScreenModel;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.PanelFrame;
import com.drtheory.companion.ui.TextInput;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * One open SCREEN contribution in the standard host: it rebuilds the {@link UiScreenModel}, lays out and draws the frame
 * (a window 600 wide at most with an accent bar), the module's tabs, the body and the footer row,
 * and routes the input. The chrome that is Minecraft widgets (the main tab strip and the module navigation buttons) belongs
 * to {@link HostScreen}. Scroll offsets live here by key, so a rebuilt model keeps them.
 */
final class ScreenSession implements UiScreen {

    static final int FRAME_W = 600;
    static final int TOP = 30;
    private static final int TAB_H = 14;
    private static final int FOOT_H = 28;
    private static final int GAP = 4;

    private final UiContribution c;
    private final @Nullable UiRegistry registry;
    private final Map<String, Integer> scrolls = new HashMap<>();
    private @Nullable UiScreenModel model;
    private @Nullable UiItem body;
    private final List<UiItem> footer = new ArrayList<>();
    private final List<int[]> tabRects = new ArrayList<>();
    private int frameX, frameY, frameW, frameH;
    private UiNode.@Nullable Field focus;
    private @Nullable UiItem barDrag;
    private @Nullable UiItem canvasDrag;
    private @Nullable String openChoice;
    private int popX, popY, popW, popH;
    /** The open list's first visible option, how many options show at once, how many there are, and the choice it was last drawn for. */
    private int popScroll, popRows, popTotal;

    private @Nullable String popKey;
    private boolean closed;
    private boolean closeRequested;

    ScreenSession(UiContribution c, @Nullable UiRegistry registry) {
        this.c = c;
        this.registry = registry;
        rebuild();
    }

    private void rebuild() {
        try {
            UiNode root = c.model() == null ? null : c.model().get();
            if (root instanceof UiNode.ScreenRoot r) model = r.screen();
            else if (root != null) model = new UiScreenModel(Component.empty(), List.of(), null, null, root, List.of());
        } catch (RuntimeException | LinkageError e) {
            StandardUiHost.failed(c.id().toString(), e);
        }
    }

    @Override
    public void tick() {
        if (registry != null) registry.takeDirty(c.id());
        rebuild();
    }

    @Override
    public Component title() {
        return model == null ? Component.empty() : model.title();
    }

    @Override
    public @Nullable String menuTab() {
        return model == null ? null : model.menuTab();
    }

    /** Margin of a full-window screen on every side. */
    static final int FULL_MARGIN = 10;

    /** The window for a {@code w x h} screen: capped at {@link #FRAME_W} x {@code MAX_H}, or the whole screen minus a margin for a full-window contribution. */
    PanelFrame layout(int w, int h) {
        if (!c.fullWindow()) return PanelFrame.of(w, h, FRAME_W);
        int m = FULL_MARGIN;
        return new PanelFrame(m, m, Math.max(1, w - 2 * m), Math.max(1, h - 2 * m));
    }

    /** The window the last draw used (the chrome of {@link HostScreen} sits on it). */
    PanelFrame window() {
        return new PanelFrame(frameX, frameY, frameW, frameH);
    }

    @Override
    public void draw(UiFrame frame) {
        // The mod's screens take typed characters (search boxes, the map's keys): text input stays on while one is
        // open.
        TextInput.sync(this, true);
        UiScreenModel m = model;
        Painter p = frame.painter();
        PanelFrame f = layout(frame.width(), frame.height());
        frameX = f.px();
        frameY = f.py();
        frameW = f.pw();
        frameH = f.ph();
        p.fill(frameX, frameY, frameW, frameH, CoreTokens.BG);
        p.fill(frameX, frameY, 2, frameH, CoreTokens.ACCENT);
        tabRects.clear();
        footer.clear();
        body = null;
        if (m == null) return;
        if (m.menuTab() == null) p.text(m.title(), frameX + 8, frameY + 8, CoreTokens.ACCENT);
        int top = frameY + TOP;
        if (!m.tabs().isEmpty()) {
            int tx = frameX + 8;
            for (UiScreenModel.Tab t : m.tabs()) {
                int tw = p.width(t.label()) + 12;
                if (tx > frameX + 8 && tx + tw > frameX + frameW - 8) { // a row that is full wraps to the next
                    tx = frameX + 8;
                    top += TAB_H + 2;
                }
                tabRects.add(new int[] {tx, top - 2, tw, TAB_H});
                boolean sel = t.key().equals(m.selectedTab());
                p.fill(tx, top - 2, tw, TAB_H, sel ? CoreTokens.SEL : CoreTokens.CHIP);
                p.text(t.label(), tx + 6, top + 1, sel ? CoreTokens.TEXT : CoreTokens.TAB_TEXT);
                tx += tw + 2;
            }
            top += TAB_H + 2;
        }
        int bottom = frameY + frameH - FOOT_H;
        try {
            UiItem b = UiItem.build(m.body(), p, scrolls);
            b.arrange(frameX + 6, top - 2, frameW - 12, bottom - top + 2);
            body = b;
        } catch (RuntimeException | LinkageError e) {
            StandardUiHost.failed(c.id().toString(), e);
        }
        int right = frameX + frameW - 8;
        for (int i = m.footer().size() - 1; i >= 0; i--) {
            UiItem it = UiItem.build(m.footer().get(i), p, scrolls);
            it.arrange(right - it.nw, frameY + frameH - 24 + 3, it.nw);
            footer.add(0, it);
            right -= it.nw + GAP;
        }
        UiItem.Ctx ctx = new UiItem.Ctx(
                frame.mouseX(), frame.mouseY(), frame.partialTick(), focus == null ? null : focus.key(), false);
        UiItem.Ctx base = openChoice == null ? ctx : ctx.withoutMouse();
        if (body != null) body.draw(p, base);
        for (UiItem it : footer) it.draw(p, base);
        drawChoiceList(frame, p);
        UiItem hovered = openChoice != null || body == null ? null : body.hit(frame.mouseX(), frame.mouseY());
        for (UiItem it : footer) if (it.contains(frame.mouseX(), frame.mouseY())) hovered = it;
        if (hovered != null && hovered.node instanceof UiNode.Button b && b.tooltip() != null)
            p.tooltip(List.of(b.tooltip()), frame.mouseX() + 8, frame.mouseY() - 4, null);
    }

    /** The open choice's item (body or footer), or null (the choice is gone from the model: the list closes). */
    private @Nullable UiItem openItem() {
        String k = openChoice;
        if (k == null) return null;
        UiItem f = body == null ? null : body.findChoice(k);
        for (UiItem it : footer) if (f == null) f = it.findChoice(k);
        if (f == null) openChoice = null;
        return f;
    }

    /** The open choice's option list, on top of everything else: below the button, or above it when it would leave the screen. */
    private void drawChoiceList(UiFrame frame, Painter p) {
        UiItem it = openItem();
        if (it == null || !(it.node instanceof UiNode.Choice n)) return;
        int rowH = UiItem.ROW + 2;
        int widest = 0;
        for (Component o : n.options()) widest = Math.max(widest, p.width(o));
        popW = Math.max(it.w, widest + 2 * UiItem.PAD + 4);
        int total = n.options().size();
        int below = frame.height() - (it.y + it.h) - 2;
        int above = it.y - 2;
        boolean under = below >= above;
        popRows = Math.max(1, Math.min(total, (Math.max(below, above) - 2) / rowH));
        popTotal = total;
        popH = popRows * rowH + 2;
        if (!java.util.Objects.equals(openChoice, popKey)) {
            popKey = openChoice;
            popScroll = n.selected() - popRows / 2;
        }
        popScroll = Math.max(0, Math.min(popScroll, total - popRows));
        popX = Math.max(0, Math.min(it.x, frame.width() - popW));
        popY = under || it.y + it.h + popH <= frame.height() ? it.y + it.h : Math.max(0, it.y - popH);
        p.fill(popX, popY, popW, popH, CoreTokens.BG);
        p.outline(popX, popY, popW, popH, CoreTokens.SLATE_EDGE);
        for (int r = 0; r < popRows; r++) {
            int i = popScroll + r;
            int ry = popY + 1 + r * rowH;
            if (i == n.selected()) p.fill(popX + 1, ry, popW - 2, rowH, CoreTokens.SEL);
            else if (frame.mouseX() >= popX
                    && frame.mouseX() < popX + popW
                    && frame.mouseY() >= ry
                    && frame.mouseY() < ry + rowH) p.fill(popX + 1, ry, popW - 2, rowH, CoreTokens.HOVER);
            p.text(n.options().get(i), popX + UiItem.PAD, ry + 2, CoreTokens.TEXT);
        }
        if (popRows < total) {
            int track = popH - 2;
            int thumb = Math.max(6, track * popRows / total);
            int ty = popY + 1 + (track - thumb) * popScroll / (total - popRows);
            p.fill(popX + popW - 4, ty, 3, thumb, CoreTokens.SLATE_EDGE);
        }
    }

    /** A click while a choice list is open: it picks the option under it, or closes the list; either way nothing else sees it. */
    private boolean clickOpenChoice(double x, double y, int button) {
        UiItem it = openItem();
        String key = openChoice;
        openChoice = null;
        popKey = null;
        if (it == null || key == null || !(it.node instanceof UiNode.Choice n)) return true;
        if (x >= popX && x < popX + popW && y >= popY + 1 && y < popY + popH - 1) {
            int i = popScroll + (int) ((y - popY - 1) / (UiItem.ROW + 2));
            if (i >= 0 && i < n.options().size()) guarded(() -> c.input().choose(key, i));
        }
        return true;
    }

    private boolean guarded(BooleanSupplier body) {
        try {
            return body.getAsBoolean();
        } catch (RuntimeException | LinkageError e) {
            StandardUiHost.failed(c.id() + " input", e);
            return false;
        }
    }

    private boolean send(String key, double x, double y, int button) {
        guarded(() -> c.input().click(key, x, y, button));
        return true;
    }

    @Override
    public boolean click(double x, double y, int button) {
        UiScreenModel m = model;
        if (m == null) return false;
        barDrag = null;
        canvasDrag = null;
        if (openChoice != null) return clickOpenChoice(x, y, button);
        for (int i = 0; i < tabRects.size(); i++) {
            int[] r = tabRects.get(i);
            if (x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3]) {
                focus = null;
                return send(m.tabs().get(i).key(), 0, 0, button);
            }
        }
        for (UiItem it : footer)
            if (it.contains(x, y) && it.node instanceof UiNode.Choice ch) {
                focus = null;
                openChoice = ch.key();
                return true;
            } else if (it.contains(x, y) && it.node instanceof UiNode.Button b) {
                focus = null;
                if (UiScreenModel.CLOSE.equals(b.key())) {
                    closeRequested = true;
                    return true;
                }
                return send(b.key(), 0, 0, button);
            }
        UiItem hit = body == null ? null : body.hit(x, y);
        if (hit == null) {
            focus = null;
            return inside(x, y);
        }
        // The bar of a list or scroll region is hit first, also where a row's canvas lies under it.
        UiItem region = body.scrollAt(x, y);
        if (region != null && region != hit && region.onBar(x, y)) {
            focus = null;
            barDrag = region;
            scrolls.put(region.scrollKey(), region.scrollFor(y));
            return true;
        }
        if (hit.scrollKey() != null) {
            focus = null;
            if (hit.onBar(x, y)) {
                barDrag = hit;
                scrolls.put(hit.scrollKey(), hit.scrollFor(y));
                return true;
            }
            String row = hit.rowAt(y);
            return row == null ? true : send(row, 0, 0, button);
        }
        if (hit.node instanceof UiNode.Field f) {
            focus = f;
            return true;
        }
        focus = null;
        if (hit.node instanceof UiNode.Choice ch) {
            openChoice = ch.key();
            return true;
        }
        if (hit.node instanceof UiNode.Canvas cv) {
            boolean used = guarded(() -> c.input().click(cv.key(), x - hit.x, y - hit.y, button));
            if (used) {
                canvasDrag = hit;
                return true;
            }
            // content in a list row that does not handle the click selects the row
            String row = region != null && region.node instanceof UiNode.ListView ? region.rowAt(y) : null;
            return row == null ? true : send(row, 0, 0, button);
        }
        String key = hit.key();
        return key == null ? true : send(key, 0, 0, button);
    }

    private boolean inside(double x, double y) {
        return x >= frameX && x < frameX + frameW && y >= frameY && y < frameY + frameH;
    }

    @Override
    public boolean drag(double x, double y, int button, double dx, double dy) {
        UiItem bar = barDrag;
        if (bar != null && bar.scrollKey() != null) {
            scrolls.put(bar.scrollKey(), bar.scrollFor(y));
            return true;
        }
        UiItem cv = canvasDrag;
        if (cv != null && cv.node instanceof UiNode.Canvas n)
            return guarded(() -> c.input().drag(n.key(), x - cv.x, y - cv.y, button, dx, dy));
        return false;
    }

    @Override
    public boolean release(double x, double y, int button) {
        UiItem cv = canvasDrag;
        boolean was = barDrag != null || cv != null;
        barDrag = null;
        canvasDrag = null;
        if (cv != null && cv.node instanceof UiNode.Canvas n)
            guarded(() -> c.input().release(n.key(), x - cv.x, y - cv.y, button));
        return was;
    }

    @Override
    public boolean scroll(double x, double y, double amount) {
        if (openChoice != null) {
            popScroll = Math.max(0, Math.min(popScroll - (int) Math.signum(amount), popTotal - popRows));
            return true;
        }
        UiItem r = body == null ? null : body.scrollAt(x, y);
        if (r == null || r.scrollKey() == null) {
            UiItem over = body == null ? null : body.hit(x, y);
            if (over != null && over.node instanceof UiNode.Canvas cv)
                return guarded(() -> c.input().scroll(cv.key(), x - over.x, y - over.y, amount));
            return false;
        }
        String key = r.scrollKey();
        if (guarded(() -> c.input().scroll(key, 0, 0, amount))) return true;
        int step = r.node instanceof UiNode.ListView lv ? lv.rowHeight() : 20;
        int next = r.scroll - (int) Math.signum(amount) * step;
        scrolls.put(key, Math.max(0, Math.min(r.maxScroll, next)));
        return true;
    }

    @Override
    public boolean key(int keyCode, int modifiers) {
        if (openChoice != null && keyCode == InputConstants.KEY_ESCAPE) {
            openChoice = null;
            popKey = null;
            return true;
        }
        UiNode.@Nullable Field f = focus;
        if (f == null) {
            if (keyCode == InputConstants.KEY_ESCAPE)
                return false; // the host closes the screen; a module cannot keep it open
            if (guarded(() -> c.input().key(c.id().toString(), keyCode, modifiers))) return true;
            return listKey(keyCode);
        }
        if (keyCode == InputConstants.KEY_ESCAPE) {
            focus = null;
        } else if (keyCode == InputConstants.KEY_BACKSPACE) {
            String t = f.state().text();
            if (!t.isEmpty()) f.state().set(t.substring(0, t.offsetByCodePoints(t.length(), -1)));
        } else {
            guarded(() -> c.input().key(f.key(), keyCode, modifiers));
        }
        return true;
    }

    /** Up (265) and Down (264) with no field focused: the next or previous row of the body's first list, as if clicked, scrolled into view. */
    private boolean listKey(int keyCode) {
        if (keyCode != InputConstants.KEY_DOWN && keyCode != InputConstants.KEY_UP) return false;
        UiItem list = body == null ? null : body.firstList();
        if (list == null
                || !(list.node instanceof UiNode.ListView lv)
                || lv.rows().isEmpty()) return false;
        int size = lv.rows().size();
        int sel = lv.selected();
        int next = keyCode == InputConstants.KEY_DOWN
                ? (sel < 0 ? 0 : Math.min(size - 1, sel + 1))
                : (sel < 0 ? 0 : Math.max(0, sel - 1));
        int top = next * lv.rowHeight();
        int off = list.scroll;
        if (top < off) off = top;
        else if (top + lv.rowHeight() > off + list.h) off = top + lv.rowHeight() - list.h;
        scrolls.put(lv.key(), Math.max(0, off));
        if (next != sel) send(lv.rows().get(next).key(), 0, 0, 0);
        return true;
    }

    @Override
    public boolean typed(int codePoint) {
        UiNode.@Nullable Field f = focus;
        if (f == null) return guarded(() -> c.input().typed(c.id().toString(), codePoint));
        f.state().set(f.state().text() + new String(Character.toChars(codePoint)));
        guarded(() -> c.input().typed(f.key(), codePoint));
        return true;
    }

    @Override
    public boolean closeRequested() {
        return closeRequested;
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        UiInput in = c.input();
        guarded(() -> {
            in.closed();
            return true;
        });
    }
}
