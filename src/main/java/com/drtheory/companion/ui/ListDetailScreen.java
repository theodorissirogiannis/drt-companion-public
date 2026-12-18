package com.drtheory.companion.ui;

import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.wipe.StatsScope;
import com.drtheory.companion.core.wipe.WipeJobs;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * A DRT window tab with a list on the left and the selected row's details on the right (Augment runs, Orbing runs, Shops,
 * Run history). It owns what they share: the window frame, the list's selection and scroll ({@link ListState}), the row
 * highlight, Up / Down selection, the two-click confirm, and the Delete / Rename / Close row with its rename field. What
 * a row shows, what the buttons do and what the screen's own filters are stay in the subclass.
 */
public abstract class ListDetailScreen extends Screen {

    protected static final int ITEM_H = 24;
    private static final long ARM_MS = 4000L;

    protected final ListState list = new ListState();
    private final ScrollBar listBar = new ScrollBar(), detailBar = new ScrollBar(), pageBar = new ScrollBar();
    private IntConsumer pageSetter = v -> {};
    /** The frame being drawn, and the frame each bar was last drawn in: a bar not drawn in the last frame (another page) takes no click. */
    private int frame, listStamp = -1, detailStamp = -1, pageStamp = -1;

    protected int px, py, pw, ph;
    protected Button btnDelete, btnRename, btnSave, btnCancel, btnClose;
    protected EditBox renameField;
    protected boolean renaming;
    private String armed;
    private long armedAt;

    /** The count of finished wipe moves when this screen last loaded: when it changes, the files changed under the list. */
    private int wipeGen = WipeJobs.generation();

    protected ListDetailScreen() {
        super(Component.literal(Lang.get("drtcompanion.listScreen.drtCompanion")));
    }

    // ------------------------------------------------------------------ archived wipes

    /** Called when an archive or restore ended while this screen was open, or the statistics switch changed: load the lists again. */
    protected void reloadForWipes() {
        rebuildWidgets();
    }

    @Override
    public void tick() {
        super.tick();
        if (WipeJobs.generation() != wipeGen) {
            wipeGen = WipeJobs.generation();
            reloadForWipes();
        }
    }

    /** The "Current wipe / All wipes" button of the statistics, {@code w} wide at ({@code x}, {@code y}). */
    protected final Button addScopeButton(int x, int y, int w) {
        return addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.listScreen.stats") + StatsScope.label()), b -> {
                            StatsScope.toggle();
                            reloadForWipes();
                        })
                        .bounds(x, y, w, 14)
                        .build());
    }

    /** A group row for an archived wipe: a folded or opened marker, its name and what it holds. */
    protected final void drawGroupRow(GuiGraphicsExtractor g, int y, String title, String sub, boolean open) {
        g.text(
                font,
                FitText.cut(font, (open ? "\u25be " : "\u25b8 ") + title, leftW() - 20),
                px + 12,
                y + 3,
                Theme.VALUE,
                true);
        g.text(font, FitText.cut(font, sub, leftW() - 20), px + 12, y + 14, Theme.MUTED, false);
    }

    /** The busy line while an archive or restore runs (the lists are loaded again when it ends). */
    protected final void drawBusy(GuiGraphicsExtractor g, int x, int y) {
        if (WipeJobs.busy())
            g.text(font, Lang.get("drtcompanion.listScreen.archivingOrRestoringA"), x, y, Theme.ACCENT, false);
    }

    // ------------------------------------------------------------------ what a screen provides

    /** How many rows the list has. */
    protected abstract int itemCount();

    /** The list's first row (px). */
    protected abstract int top();

    /** The list's width from the window's left edge. */
    protected abstract int leftW();

    /** Shows the buttons and fields for the current selection and mode. */
    protected abstract void updateButtons();

    /** The selected row; screens that select by key return its index here. */
    protected int selectedIndex() {
        return list.selected();
    }

    /** The list's last pixel row (px); the default is the window's bottom row. */
    protected int bottom() {
        return py + ph - 30;
    }

    protected int visibleItems() {
        return ListState.visibleItems(top(), bottom(), ITEM_H);
    }

    /** Rows below this y count as outside the list when hit-testing. */
    protected int listHitBottom() {
        return Integer.MAX_VALUE;
    }

    /** Whether Up / Down move the selection. */
    protected boolean navKeys() {
        return true;
    }

    /** A key a screen handles before the selection keys; true when it did. */
    protected boolean extraKey(KeyEvent e) {
        return false;
    }

    /** Called with a rename's Return key; screens without rename never reach it. */
    protected void saveRename() {}

    /** Row {@code i} was picked by key or click; a click also refreshes the buttons. */
    protected void onSelect(int i, boolean fromKey) {
        list.select(i);
        if (!fromKey) updateButtons();
    }

    // ------------------------------------------------------------------ frame and layout

    /** Sizes the window: the screen's width up to {@code maxW}, at most 340 tall, centred. */
    protected final void layoutFrame(int maxW) {
        PanelFrame f = PanelFrame.of(width, height, maxW);
        px = f.px();
        py = f.py();
        pw = f.pw();
        ph = f.ph();
    }

    /** The window's background and accent bar. */
    protected final void drawFrame(GuiGraphicsExtractor g) {
        g.fill(px, py, px + pw, py + ph, Theme.BG);
        g.fill(px, py, px + 2, py + ph, Theme.ACCENT);
    }

    /** The list pane and the detail pane. */
    protected final void fillPanes(GuiGraphicsExtractor g, int top, int bottom) {
        int leftW = leftW();
        g.fill(px + 6, top - 2, px + leftW, bottom, Theme.PANE);
        g.fill(px + leftW + 4, top - 2, px + pw - 6, bottom, Theme.PANE);
    }

    /** The highlight behind row at {@code y}: the selected one, else the hovered one. */
    protected final void rowBackground(GuiGraphicsExtractor g, int y, boolean selected, boolean hover) {
        if (selected) g.fill(px + 6, y, px + leftW(), y + ITEM_H - 1, Theme.SEL);
        else if (hover) g.fill(px + 6, y, px + leftW(), y + ITEM_H - 1, Theme.HOVER);
    }

    /** The row under the pointer, or -1. */
    protected final int listIndexAt(double mx, double my) {
        return list.indexAt(mx, my, px + 6, px + leftW(), top(), listHitBottom(), ITEM_H, visibleItems(), itemCount());
    }

    /** A click on a list row other than the selected one selects it; true when it did. */
    protected final boolean clickList(double mx, double my) {
        int i = listIndexAt(mx, my);
        if (i < 0 || i == selectedIndex()) return false;
        onSelect(i, false);
        return true;
    }

    protected final void scrollList(int dir) {
        list.scrollList(dir, itemCount(), visibleItems());
    }

    // ------------------------------------------------------------------ scroll bars

    /** The list's scroll bar at the right edge of the list pane, in rows; call from the draw after the rows. */
    protected final void drawListBar(GuiGraphicsExtractor g, int mx, int my) {
        listBar.update(
                px + leftW() - ScrollBar.W - 2,
                top(),
                bottom() - top() - 2,
                itemCount(),
                visibleItems(),
                list.listScroll());
        listStamp = frame;
        listBar.draw(g, mx, my);
    }

    /**
     * The detail pane's scroll bar at {@code right} (its right edge), between {@code top} and {@code bottom}; {@code content},
     * {@code view} and the pane's current scroll are in the pane's own unit (the unit {@link ListState#detailScroll} is kept in).
     */
    protected final void drawDetailBar(
            GuiGraphicsExtractor g, int mx, int my, int right, int top, int bottom, int content, int view) {
        detailBar.update(right - ScrollBar.W - 1, top, bottom - top, content, view, list.detailScroll());
        detailStamp = frame;
        detailBar.draw(g, mx, my);
    }

    /**
     * A scroll bar for a pane the screen scrolls itself (not the list or the detail pane): {@code set} receives the new offset when the
     * bar is dragged; the other arguments are as for {@link #drawDetailBar}, with {@code offset} the pane's current scroll.
     */
    protected final void drawPageBar(
            GuiGraphicsExtractor g,
            int mx,
            int my,
            int right,
            int top,
            int bottom,
            int content,
            int view,
            int offset,
            IntConsumer set) {
        pageSetter = set;
        pageBar.update(right - ScrollBar.W - 1, top, bottom - top, content, view, offset);
        pageStamp = frame;
        pageBar.draw(g, mx, my);
    }

    /** Subclasses draw their panes, then call this last: it draws the widgets and ends the frame the scroll bars were drawn in. */
    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        super.extractRenderState(g, mx, my, pt);
        frame++;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int p = pageStamp == frame - 1 ? pageBar.press(e.x(), e.y()) : -1;
            if (p >= 0) {
                pageSetter.accept(p);
                return true;
            }
            int v = listStamp == frame - 1 ? listBar.press(e.x(), e.y()) : -1;
            if (v >= 0) {
                setListScroll(v);
                return true;
            }
            v = detailStamp == frame - 1 ? detailBar.press(e.x(), e.y()) : -1;
            if (v >= 0) {
                list.detailScroll(v);
                return true;
            }
        }
        return super.mouseClicked(e, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        int p = pageBar.drag(e.y());
        if (p >= 0) {
            pageSetter.accept(p);
            return true;
        }
        int v = listBar.drag(e.y());
        if (v >= 0) {
            setListScroll(v);
            return true;
        }
        v = detailBar.drag(e.y());
        if (v >= 0) {
            list.detailScroll(v);
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        listBar.release();
        detailBar.release();
        pageBar.release();
        return super.mouseReleased(e);
    }

    private void setListScroll(int v) {
        list.scrollList(v - list.listScroll(), itemCount(), visibleItems());
    }

    // ------------------------------------------------------------------ Delete / Rename / Close

    /**
     * Adds Delete, Rename, Close and the rename mode's Save and Cancel (all in the window's bottom row) and the rename
     * field at {@code fieldX}, {@code fieldW} wide.
     */
    protected final void addRunButtons(Runnable delete, Runnable rename, int fieldX, int fieldW) {
        int by = py + ph - 24, bw = 70;
        btnDelete = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.listScreen.delete")), b -> delete.run())
                        .bounds(px + pw - 8 - bw * 3 - 8, by, bw, 18)
                        .build());
        btnRename = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.listScreen.rename")), b -> rename.run())
                        .bounds(px + pw - 8 - bw * 2 - 4, by, bw, 18)
                        .build());
        btnClose = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.listScreen.close")), b -> onClose())
                        .bounds(px + pw - 8 - bw, by, bw, 18)
                        .build());
        btnSave = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.listScreen.save")), b -> saveRename())
                        .bounds(px + pw - 8 - bw * 2 - 4, by, bw, 18)
                        .build());
        btnCancel =
                addRenderableWidget(Button.builder(Component.literal(Lang.get("drtcompanion.listScreen.cancel")), b -> {
                            renaming = false;
                            updateButtons();
                        })
                        .bounds(px + pw - 8 - bw, by, bw, 18)
                        .build());
        renameField = addRenderableWidget(new EditBox(
                font, fieldX, by + 1, fieldW, 16, Component.literal(Lang.get("drtcompanion.listScreen.runName"))));
        renameField.setMaxLength(48);
    }

    /** The rename field's x and width in the window used by the Augment and Orbing runs pages. */
    protected final int renameFieldX() {
        return px + leftW() + 8 + 32;
    }

    protected final int renameFieldW() {
        return px + pw - 8 - 70 * 2 - 12 - renameFieldX();
    }

    /** Enters rename mode with {@code current} in the field. */
    protected final void beginRename(String current) {
        renaming = true;
        renameField.setValue(current);
        renameField.moveCursorToEnd(false);
        updateButtons();
    }

    /** Shows the rename field and focuses it (call from {@link #updateButtons} while renaming). */
    protected final void focusRename() {
        setFocused(renameField);
        renameField.setFocused(true);
    }

    // ------------------------------------------------------------------ two-click confirm

    /** True on the second click on {@code what} within 4 s; the first click arms it and refreshes the buttons. */
    protected final boolean confirm(String what) {
        long now = System.currentTimeMillis();
        if (what.equals(armed) && now - armedAt < ARM_MS) {
            armed = null;
            return true;
        }
        armed = what;
        armedAt = now;
        updateButtons();
        return false;
    }

    /** Whether {@code what} is armed and its 4 s have not run out. */
    protected final boolean armedFor(String what) {
        return armed != null && System.currentTimeMillis() - armedAt < ARM_MS && armed.equals(what);
    }

    /** Disarms (an unconfirmed Delete label goes back after 4 s); call from the draw. */
    protected final void expireArmed() {
        if (armed != null && System.currentTimeMillis() - armedAt >= ARM_MS) {
            armed = null;
            updateButtons();
        }
    }

    protected final void disarm() {
        armed = null;
    }

    // ------------------------------------------------------------------ Screen

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (renaming) {
            if (e.key() == InputConstants.KEY_RETURN) {
                saveRename();
                return true;
            }
            if (e.key() == InputConstants.KEY_ESCAPE) {
                renaming = false;
                updateButtons();
                return true;
            }
            return super.keyPressed(e);
        }
        if (extraKey(e)) return true;
        if (navKeys()) {
            int i = selectedIndex();
            if (e.key() == InputConstants.KEY_UP && i > 0) {
                onSelect(i - 1, true);
                return true;
            }
            if (e.key() == InputConstants.KEY_DOWN && i < itemCount() - 1) {
                onSelect(i + 1, true);
                return true;
            }
        }
        return super.keyPressed(e);
    }
}
