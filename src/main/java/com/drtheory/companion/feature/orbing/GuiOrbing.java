package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.Stamp;
import com.drtheory.companion.core.wipe.ArchiveView;
import com.drtheory.companion.core.wipe.Kind;
import com.drtheory.companion.core.wipe.StatsScope;
import com.drtheory.companion.core.wipe.Wipe;
import com.drtheory.companion.core.wipe.WipeRows;
import com.drtheory.companion.feature.hud.StatPanel;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.CleanUpScreen;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.ListDetailScreen;
import com.drtheory.companion.ui.MainTabs;
import com.drtheory.companion.ui.MenuButtons;
import com.drtheory.companion.ui.ScrollBar;
import com.drtheory.companion.ui.Theme;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * DRT window → Orbing tab: run statistics only (every item kind, tier and rarity has its own spread, so there are no
 * Odds / Statistics pages). A totals header (runs, success rate, orbs per orb type), the runs list newest first and the selected run's details; Delete / Rename as on the Augments runs page.
 * Data: drt-companion/orbing.jsonl.
 */
public class GuiOrbing extends ListDetailScreen {

    private static final int HEADER_Y = 26;
    private OrbStats stats;
    private WipeRows<OrbLog.Run> view = new WipeRows<>(List.of(), List.of(), w -> List.of());

    @Override
    protected void init() {
        layoutFrame(600);
        loadRuns();
        list.clamp(view.size());
        MenuButtons.addModule(this, px, py, pw, this::addRenderableWidget);
        addScopeButton(px + pw - 124, py + HEADER_Y + 3, 112);
        addRunButtons(this::deleteRun, this::startRename, renameFieldX(), renameFieldW());
        addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.orbingScreen.cleanUp")), b -> cleanUp())
                        .bounds(px + 6, py + ph - 24, 80, 18)
                        .build());
        updateButtons();
    }

    /** Opens the shared clean-up window for orbing.jsonl; the list is read again when it closes. */
    private void cleanUp() {
        minecraft.gui.setScreen(new CleanUpScreen(this, OrbLog.cleanUp()));
    }

    /** The live runs and the archived wipes' groups; the statistics count the live runs, or every wipe's with "All wipes". */
    private void loadRuns() {
        File dir = Session.baseDir();
        List<OrbLog.Run> live = OrbLog.load();
        List<OrbLog.Run> counted = new ArrayList<>(live);
        if (StatsScope.allWipes()) counted.addAll(ArchiveView.all(dir, Kind.ORBING, f -> OrbLog.load(f.toPath())));
        stats = new OrbStats(counted);
        view = new WipeRows<>(
                new OrbStats(live).runsNewestFirst(),
                ArchiveView.groups(dir, Kind.ORBING),
                w -> new OrbStats(OrbLog.load(ArchiveView.file(dir, w.id(), Kind.ORBING.file())
                                .toPath()))
                        .runsNewestFirst());
    }

    private WipeRows.Row<OrbLog.Run> row() {
        return view.size() == 0 ? null : view.rows().get(Math.min(list.selected(), view.size() - 1));
    }

    /** The selected run; null on a group row or an empty list. */
    private OrbLog.Run sel() {
        WipeRows.Row<OrbLog.Run> r = row();
        return r == null ? null : r.item();
    }

    /** Only live runs can be deleted or renamed; an archived one is read-only. */
    private boolean editable() {
        WipeRows.Row<OrbLog.Run> r = row();
        return r != null && !r.isGroup() && !r.archived();
    }

    @Override
    protected void onSelect(int i, boolean fromKey) {
        super.onSelect(i, fromKey);
        WipeRows.Row<OrbLog.Run> r = view.rows().get(i);
        if (r.isGroup()) {
            view.toggle(r.wipe().id());
            list.clamp(view.size());
        }
        list.detailScroll(0);
        updateButtons();
    }

    @Override
    protected void reloadForWipes() {
        reload();
    }

    @Override
    protected void updateButtons() {
        boolean has = editable();
        boolean delArmed = has && armedFor(String.valueOf(sel().t));
        btnDelete.setMessage(Component.literal(
                delArmed
                        ? Lang.get("drtcompanion.orbingScreen.confirm")
                        : Lang.get("drtcompanion.orbingScreen.delete")));
        btnDelete.visible = btnRename.visible = !renaming;
        btnDelete.active = btnRename.active = has;
        btnClose.visible = !renaming;
        btnSave.visible = btnCancel.visible = renameField.visible = renaming;
        if (renaming) focusRename();
    }

    private void deleteRun() {
        if (!editable()) return;
        String id = String.valueOf(sel().t);
        if (!confirm(id)) return;
        OrbLog.deleteRun(sel().t);
        reload();
    }

    private void startRename() {
        if (!editable()) return;
        String n = sel().name;
        beginRename(n == null ? "" : n);
    }

    @Override
    protected void saveRename() {
        if (editable()) OrbLog.renameRun(sel().t, renameField.getValue());
        renaming = false;
        reload();
    }

    private void reload() {
        int keep = list.selected();
        rebuildWidgets(); // (init() alone would stack a second set of widgets over the first)
        list.select(Math.min(keep, Math.max(0, view.size() - 1)));
        updateButtons();
    }

    @Override
    protected int itemCount() {
        return view.size();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (super.mouseClicked(e, doubleClick)) return true;
        if (MainTabs.click(minecraft, font, px, py, pw, e.x(), e.y(), "orbing")) return true;
        return !renaming && clickList(e.x(), e.y());
    }

    private int headerH() {
        return 4 + 10 * stats.header().size() + 4;
    }

    @Override
    protected int top() {
        return py + HEADER_Y + headerH() + 6;
    }

    @Override
    protected int leftW() {
        return Math.max(170, pw / 3);
    }

    /** How many detail lines fit in the right pane. */
    private int detailLines() {
        return Math.max(1, (bottom() - (top() + 4)) / 10);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int dir = sy > 0 ? -1 : 1;
        if (mx < px + leftW()) scrollList(dir);
        else if (sel() != null)
            list.scrollDetail(dir * 3, Math.max(0, stats.runDetails(sel()).size() - detailLines()));
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        drawFrame(g);
        MainTabs.draw(g, font, px, py, pw, "orbing", mx, my);
        expireArmed();
        int top = top(), bottom = bottom(), leftW = leftW();
        g.fill(px + 6, py + HEADER_Y, px + pw - 6, py + HEADER_Y + headerH(), Theme.PANE);
        int hy = py + HEADER_Y + 4;
        for (String s : stats.header()) {
            StatPanel.text(g, font, s, px + 12, hy, StatPanel.VALUE, false);
            hy += 10;
        }
        fillPanes(g, top, bottom);
        if (view.size() == 0) {
            StatPanel.text(
                    g,
                    font,
                    Lang.get("drtcompanion.orbingScreen.markAnItemIn"),
                    px + 12,
                    top + 6,
                    StatPanel.MUTED,
                    false);
        } else {
            drawRuns(g, mx, my, top, bottom, leftW);
        }
        drawBusy(g, px + 92, py + ph - 19);
        super.extractRenderState(g, mx, my, pt);
    }

    private void drawRuns(GuiGraphicsExtractor g, int mx, int my, int top, int bottom, int leftW) {
        int hover = listIndexAt(mx, my);
        for (int row = 0; row < visibleItems() && row + list.listScroll() < view.size(); row++) {
            int i = row + list.listScroll();
            WipeRows.Row<OrbLog.Run> wr = view.rows().get(i);
            int y = top + row * ITEM_H;
            rowBackground(g, y, i == list.selected(), i == hover);
            if (wr.isGroup()) {
                drawGroupRow(
                        g,
                        y,
                        wr.wipe().name(),
                        "up to " + wr.wipe().date() + " \u00b7 " + wr.count()
                                + Lang.get("drtcompanion.orbingScreen.runs"),
                        wr.open());
                continue;
            }
            OrbLog.Run r = wr.item();
            g.text(
                    font,
                    FitText.cut(
                            font, (r.success() ? "§a✔ §f" : "§c✘ §f") + OrbStats.runTitle(r), leftW - 20 - ScrollBar.W),
                    px + 12,
                    y + 3,
                    StatPanel.VALUE,
                    true);
            StatPanel.text(
                    g,
                    font,
                    FitText.cut(
                            font,
                            "§7" + Stamp.dateTime(r.t) + " §8· §f" + r.used + " §7" + r.orb.label,
                            leftW - 14 - ScrollBar.W),
                    px + 12,
                    y + 14,
                    StatPanel.LABEL,
                    false);
        }
        drawListBar(g, mx, my);
        OrbLog.Run sel = sel();
        if (sel == null) {
            Wipe w = row().wipe();
            StatPanel.text(g, font, "\u00a7l" + w.name(), px + leftW + 10, top + 4, StatPanel.VALUE, false);
            StatPanel.text(
                    g,
                    font,
                    Lang.get("drtcompanion.orbingScreen.archivedWipeUpTo") + w.date() + ", " + row().count()
                            + Lang.get("drtcompanion.orbingScreen.runsClickTheRow"),
                    px + leftW + 10,
                    top + 16,
                    StatPanel.MUTED,
                    false);
            return;
        }
        List<String[]> d = stats.runDetails(sel);
        int ry = top + 4, rx = px + leftW + 10, rw = pw - leftW - 22;
        list.detailScroll(Math.min(list.detailScroll(), Math.max(0, d.size() - detailLines())));
        drawDetailBar(g, mx, my, px + pw - 6, top, bottom - 2, d.size(), detailLines());
        for (int i = list.detailScroll(); i < d.size(); i++) {
            if (ry + 10 > bottom) break;
            String[] l = d.get(i);
            StatPanel.text(g, font, l[0], rx, ry, StatPanel.VALUE, false);
            if (l[1] != null)
                StatPanel.text(g, font, l[1], rx + rw - StatPanel.width(font, l[1]), ry, StatPanel.VALUE, false);
            ry += 10;
        }
        if (ry + 10 <= bottom)
            StatPanel.text(g, font, "§7" + OrbStats.oddsVsActual(sel), rx, ry + 4, StatPanel.VALUE, false);
        if (renaming)
            g.text(
                    font,
                    Lang.get("drtcompanion.orbingScreen.name"),
                    px + leftW + 8,
                    py + ph - 19,
                    StatPanel.LABEL,
                    false);
    }

    /** Back and Escape close the menu. */
    @Override
    public void onClose() {
        minecraft.gui.setScreen(null);
    }
}
