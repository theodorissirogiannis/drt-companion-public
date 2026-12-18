package com.drtheory.companion.feature.run;

import com.drtheory.companion.core.domain.RunCounters.Gems;
import com.drtheory.companion.core.domain.RunCounters.Kills;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.Stamp;
import com.drtheory.companion.core.wipe.ArchiveView;
import com.drtheory.companion.core.wipe.Kind;
import com.drtheory.companion.core.wipe.Wipe;
import com.drtheory.companion.core.wipe.WipeRows;
import com.drtheory.companion.feature.hud.StatPanel;
import com.drtheory.companion.feature.run.model.RunBrowserLayout;
import com.drtheory.companion.feature.run.model.RunDetails;
import com.drtheory.companion.platform.input.KeyBindings;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.CleanUpScreen;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.ListDetailScreen;
import com.drtheory.companion.ui.MainTabs;
import com.drtheory.companion.ui.MenuButtons;
import com.drtheory.companion.ui.ScrollBar;
import com.drtheory.companion.ui.Theme;
import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * DRT Companion window (Numpad 8, rebindable in Controls) — opens on the runs; Settings, Move HUD and Welcome from here. Left: every run, newest first (live run on top). Right: the
 * selected run drawn with the same {@link StatPanel} sections as the HUD (every item, regardless of HUD switches),
 * then DETAILS (per-type breakdowns, elites by name, dungeons). Finished runs can be renamed; "HUD settings" opens the
 * page that toggles capture and HUD sections / items. 26.3 Screen API.
 */
public class GuiRunBrowser extends ListDetailScreen {

    private final RunDetails details = new RunDetails(DrItem::materialTier);

    private static final int LIVE = Theme.ON;

    private WipeRows<RunStore.Entry> view = new WipeRows<>(List.of(), List.of(), w -> List.of());
    private int detailHeight = 0;
    private static final int DROP_H = 22;
    private ItemStack dropTip = ItemStack.EMPTY;
    private int tipX;
    private int tipY;
    private int clipTop;
    private int clipBottom;
    private Button btnClean;
    private long otherBytes = 0;
    private RunBrowserLayout lay = RunBrowserLayout.of(0, 0, 0, 0);

    @Override
    protected void init() {
        loadRuns();
        layoutFrame(RunBrowserLayout.MAX_W);
        lay = RunBrowserLayout.of(px, py, pw, ph);
        int by = py + ph - 24;
        MenuButtons.addModule(this, px, py, pw, this::addRenderableWidget);
        btnClean = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.runsScreen.cleanUp")), b -> cleanUp())
                        .bounds(px + 6, by, 80, 18)
                        .build());
        addRunButtons(this::deleteRun, this::startRename, lay.dx() + 32, lay.dw() - 70 * 2 - 44);
        list.clamp(view.size());
        refreshSizes();
        updateButtons();
    }

    /** The live runs (the live run on top) and a group per archived wipe. */
    private void loadRuns() {
        view = new WipeRows<>(
                RunStore.load(), ArchiveView.groups(Session.baseDir(), Kind.RUNS), w -> RunStore.loadArchived(w.id()));
    }

    private WipeRows.Row<RunStore.Entry> row() {
        return view.size() == 0 ? null : view.rows().get(Math.min(list.selected(), view.size() - 1));
    }

    /** The selected run; null on a group row or an empty list. */
    private RunStore.Entry sel() {
        WipeRows.Row<RunStore.Entry> r = row();
        return r == null ? null : r.item();
    }

    /** Only a finished, unarchived run can be deleted or renamed. */
    private boolean editable() {
        WipeRows.Row<RunStore.Entry> r = row();
        return r != null && !r.isGroup() && !r.archived() && !r.item().live;
    }

    @Override
    protected void reloadForWipes() {
        rebuildWidgets();
    }

    private void refreshSizes() {
        RunStore.clearCache();
        RunStore.scanLegacyAsync();
        otherBytes = RunStore.otherSize();
    }

    private void deleteRun() {
        if (!editable()) return;
        String id = sel().id;
        if (!confirm(id)) return;
        RunStore.delete(id);
        loadRuns();
        list.clamp(view.size());
        refreshSizes();
        updateButtons();
    }

    /** Opens the shared clean-up window; the list is loaded again when it closes (this screen's init runs then). */
    private void cleanUp() {
        minecraft.gui.setScreen(new CleanUpScreen(this, new RunCleanUp(() -> {})));
    }

    private void select(int i) {
        list.select(i);
        renaming = false;
        WipeRows.Row<RunStore.Entry> r = view.rows().get(i);
        if (r.isGroup()) {
            view.toggle(r.wipe().id());
            list.clamp(view.size());
        }
        list.detailScroll(0);
        updateButtons();
    }

    @Override
    protected void onSelect(int i, boolean fromKey) {
        select(i);
    }

    @Override
    protected int itemCount() {
        return view.size();
    }

    @Override
    protected int top() {
        return py + 26;
    }

    @Override
    protected int leftW() {
        return lay.listW();
    }

    @Override
    protected void updateButtons() {
        boolean canRename = editable();
        boolean delArmed = canRename && armedFor(sel().id);
        btnDelete.setMessage(Component.literal(
                delArmed ? Lang.get("drtcompanion.runsScreen.confirm") : Lang.get("drtcompanion.runsScreen.delete")));
        btnDelete.active = canRename;
        btnDelete.visible = !renaming;
        btnRename.visible = btnClose.visible = !renaming;
        btnRename.active = canRename;
        btnSave.visible = btnCancel.visible = renaming;
        renameField.visible = renaming;
        if (renaming) focusRename();
    }

    private void startRename() {
        if (!editable()) return;
        RunStore.Entry sel = sel();
        beginRename(RunStore.hasCustomName(sel) ? RunStore.nameOf(sel) : "");
    }

    @Override
    protected void saveRename() {
        if (editable()) RunStore.rename(sel().id, renameField.getValue());
        renaming = false;
        updateButtons();
    }

    @Override
    protected boolean extraKey(KeyEvent e) {
        if (!KeyBindings.runHistory().matches(e)) return false;
        onClose();
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        // Widgets first; ContainerEventHandler stops at the first one that takes the click (no Rename→Save
        // click-through).
        if (super.mouseClicked(e, doubleClick)) return true;
        if (MainTabs.click(minecraft, font, px, py, pw, e.x(), e.y(), "runs")) return true;
        return clickList(e.x(), e.y());
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int dir = sy > 0 ? -1 : 1;
        if (lay.overList(mx, px)) {
            scrollList(dir);
        } else {
            list.scrollDetail(dir * 24, lay.maxDetailScroll(detailHeight));
        }
        return true;
    }

    @Override
    protected int visibleItems() {
        return RunBrowserLayout.visibleRows(ph, ITEM_H);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        drawFrame(g);
        MainTabs.draw(g, font, px, py, pw, "runs", mx, my);
        expireArmed();
        // Run count beside Clean up (the selected run's size is in its details: "Files ... on disk").
        g.text(font, RunBrowserLayout.countLabel(liveCount()), px + 92, py + ph - 19, StatPanel.LABEL, false);

        int top = py + 26;
        g.fill(px + 6, top - 2, px + lay.listW(), py + ph - 30, Theme.PANE);
        if (view.size() == 0)
            g.text(font, Lang.get("drtcompanion.runsScreen.noRunsYet"), px + 12, top + 6, StatPanel.MUTED, false);
        int hover = listIndexAt(mx, my);
        for (int row = 0; row < visibleItems() && row + list.listScroll() < view.size(); row++) {
            int i = row + list.listScroll();
            WipeRows.Row<RunStore.Entry> wr = view.rows().get(i);
            int y = top + row * ITEM_H;
            rowBackground(g, y, i == list.selected(), i == hover);
            if (wr.isGroup()) {
                drawGroupRow(
                        g,
                        y,
                        wr.wipe().name(),
                        "up to " + wr.wipe().date() + " \u00b7 " + wr.count()
                                + Lang.get("drtcompanion.runsScreen.runs"),
                        wr.open());
                continue;
            }
            RunStore.Entry e = wr.item();
            String badges = RunStore.badges(e).label();
            int right = px + lay.listW() - 6 - ScrollBar.W - 2;
            if (e.live) {
                g.text(
                        font,
                        Lang.get("drtcompanion.runsScreen.live"),
                        right - font.width(Lang.get("drtcompanion.runsScreen.live")),
                        y + 3,
                        LIVE,
                        false);
                right -= font.width(Lang.get("drtcompanion.runsScreen.live")) + 4;
            }
            if (!badges.isEmpty()) {
                g.text(font, badges, right - font.width(badges), y + 3, StatPanel.VALUE, false);
                right -= font.width(badges) + 4;
            }
            String name = FitText.cut(font, RunStore.nameOf(e), right - (px + 12));
            g.text(font, name, px + 12, y + 3, StatPanel.VALUE, true);
            String sub = Stamp.dateTime(e.startedAt()) + " \u00b7 " + RunTracker.formatDuration(RunDetails.dur(e.row))
                    + " \u00b7 "
                    + RunStore.c(e.row, Kills.CAT, Kills.TOTAL) + Lang.get("drtcompanion.runsScreen.kills")
                    + RunStore.c(e.row, Gems.CAT, Gems.RECEIVED)
                    + Lang.get("drtcompanion.runsScreen.gems")
                    + RunStore.human(RunStore.runSize(e.id));
            StatPanel.text(
                    g,
                    font,
                    FitText.cut(font, sub, (int) ((lay.listW() - 20 - ScrollBar.W) / StatPanel.TEXT)),
                    px + 12,
                    y + 14,
                    StatPanel.LABEL,
                    false);
        }

        drawListBar(g, mx, my);
        int dx = lay.dx(), dy = lay.dy(), dw = lay.dw(), dh = lay.dh();
        g.fill(dx, dy - 2, dx + dw, dy + dh, Theme.PANE);
        if (sel() == null && row() != null) {
            Wipe w = row().wipe();
            StatPanel.text(g, font, "\u00a7l" + w.name(), dx + 6, dy + 4, StatPanel.VALUE, false);
            StatPanel.text(
                    g,
                    font,
                    Lang.get("drtcompanion.runsScreen.archivedWipeUpTo") + w.date() + ", " + row().count()
                            + Lang.get("drtcompanion.runsScreen.rowsClickTheRow"),
                    dx + 6,
                    dy + 16,
                    StatPanel.MUTED,
                    false);
        }
        dropTip = ItemStack.EMPTY;
        tipX = mx;
        tipY = my;
        clipTop = dy;
        clipBottom = dy + dh - 2;
        if (sel() != null) {
            g.enableScissor(dx, dy, dx + dw, dy + dh - 2);
            detailHeight = drawDetail(g, sel(), dx + 6, dy + 4 - list.detailScroll(), dw - 12);
            g.disableScissor();
            drawDetailBar(g, mx, my, dx + dw, dy, dy + dh - 2, detailHeight, dh - 4);
        }
        if (btnClean.isHovered()) {
            String tip = Lang.get("drtcompanion.runsScreen.deleteRunsOlderThan") + RunStore.human(otherBytes) + ")";
            StatPanel.text(g, font, "\u00a77" + tip, px + 8, py + ph - 34, StatPanel.MUTED, false);
        }
        if (renaming) {
            g.text(font, Lang.get("drtcompanion.runsScreen.name"), lay.dx(), py + ph - 19, StatPanel.LABEL, false);
        } else if (sel() != null && sel().live) {
            StatPanel.text(
                    g,
                    font,
                    Lang.get("drtcompanion.runsScreen.runsCanBeRenamed"),
                    lay.dx(),
                    py + ph - 18,
                    StatPanel.MUTED,
                    false);
        }
        drawBusy(g, px + 180, py + ph - 19);
        super.extractRenderState(g, mx, my, pt);
        if (!dropTip.isEmpty()) g.setTooltipForNextFrame(font, dropTip, mx, my);
    }

    /** One dropped item: its icon, the name in its rarity colour and a short grey line; the tooltip has the stats. */
    private void drawDrop(GuiGraphicsExtractor g, JsonObject d, int x, int y, int w) {
        ItemStack st = DropStacks.of(d);
        if (!st.isEmpty()) {
            g.item(st, x, y + 1);
            boolean over = tipX >= x
                    && tipX < x + 18
                    && tipY >= y
                    && tipY < y + DROP_H
                    && tipY >= clipTop
                    && tipY < clipBottom;
            if (over) dropTip = st;
        }
        int tx = x + 22;
        g.text(font, FitText.cut(font, DropStacks.coloured(d), w - 22), tx, y + 1, StatPanel.VALUE, false);
        g.text(font, FitText.cut(font, "\u00a77" + DropStacks.summary(d), w - 22), tx, y + 10, StatPanel.MUTED, false);
    }

    private int liveCount() {
        int n = 0;
        for (WipeRows.Row<RunStore.Entry> r : view.rows()) if (!r.isGroup() && !r.archived()) n++;
        return n;
    }

    /** Draws the selected run like the HUD (all sections, all items) + DETAILS. Returns the content height. */
    private int drawDetail(GuiGraphicsExtractor g, RunStore.Entry e, int x, int y, int w) {
        JsonObject r = e.row;
        int cy = y;
        g.text(font, "\u00a7l" + FitText.cut(font, RunStore.nameOf(e), w), x, cy, StatPanel.VALUE, true);
        cy += 11;
        StatPanel.text(
                g,
                font,
                "\u00a78" + e.id + (e.live ? Lang.get("drtcompanion.runsScreen.inProgress") : "")
                        + Lang.get("drtcompanion.runsScreen.files") + RunStore.human(RunStore.runSize(e.id))
                        + Lang.get("drtcompanion.runsScreen.runs2") + e.id + "/)",
                x,
                cy,
                StatPanel.MUTED,
                false);
        cy += 10;
        StatPanel.text(
                g,
                font,
                Lang.get("drtcompanion.runsScreen.started")
                        + Stamp.dateTime(e.startedAt())
                        + Lang.get("drtcompanion.runsScreen.duration")
                        + RunTracker.formatDuration(RunDetails.dur(r))
                        + Lang.get("drtcompanion.runsScreen.start")
                        + RunDetails.reason(RunStore.str(r, "startReason"))
                        + Lang.get("drtcompanion.runsScreen.end")
                        + RunDetails.reason(RunStore.str(r, "endReason")),
                x,
                cy,
                StatPanel.LABEL,
                false);
        cy += 12;
        cy += StatPanel.draw(g, font, StatPanel.sections(RunStore.source(r), RunDetails.dur(r)), x, cy, w, true, false);

        List<String> lines = details.lines(
                r,
                new RunDetails.Extras(
                        RunStore.eventsFor(e.id, "gateway_result"),
                        RunStore.eventsFor(e.id, "rift_titan"),
                        RunStore.altarsFor(e.id),
                        RunStore.dungeonsFor(e.id)));
        if (!lines.isEmpty()) {
            g.fill(x - 2, cy, x + w + 2, cy + 1, StatPanel.DIVIDER);
            StatPanel.text(g, font, Lang.get("drtcompanion.runsScreen.details"), x, cy + 4, StatPanel.MUTED, false);
            cy += 14;
            for (String raw : lines) {
                if (raw.isEmpty()) {
                    cy += 4;
                    continue;
                }
                for (String l : StatPanel.wrap(font, raw, (int) (w / StatPanel.TEXT))) {
                    StatPanel.text(g, font, l, x, cy, StatPanel.VALUE, false);
                    cy += 9;
                }
            }
        }
        List<JsonObject> drops = RunStore.dropsFor(e.id);
        if (!drops.isEmpty()) {
            cy += 4;
            g.fill(x - 2, cy, x + w + 2, cy + 1, StatPanel.DIVIDER);
            StatPanel.text(
                    g,
                    font,
                    Lang.get("drtcompanion.runsScreen.items")
                            + drops.size()
                            + Lang.get("drtcompanion.runsScreen.gearAsDropped"),
                    x,
                    cy + 4,
                    StatPanel.MUTED,
                    false);
            cy += 14;
            for (JsonObject d : drops) {
                drawDrop(g, d, x, cy, w);
                cy += DROP_H;
            }
        }
        return cy - y + 6;
    }

    /** Back and Escape close the menu. */
    @Override
    public void onClose() {
        minecraft.gui.setScreen(null);
    }
}
