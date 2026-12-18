package com.drtheory.companion.feature.augment;

import com.drtheory.companion.core.io.Failures;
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
import com.drtheory.companion.ui.IntField;
import com.drtheory.companion.ui.ListDetailScreen;
import com.drtheory.companion.ui.MainTabs;
import com.drtheory.companion.ui.MenuButtons;
import com.drtheory.companion.ui.ScrollBar;
import com.drtheory.companion.ui.Theme;
import java.io.File;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * DRT window → Augments tab, in three parts picked with the control at the top:
 * <ul>
 * <li>Odds: the smith's odds box (the same rows), for the last item seen in a smith, with the adjustable reroll cost.</li>
 * <li>Statistics: what augmenting has cost and rolled, from drt-companion/augments.jsonl. Left: totals (rolls, gems) and
 * the rarity of every augment. Right (scrolls): roll combinations grouped.</li>
 * <li>Runs: every augment run with its details; Delete / Rename live here.</li>
 * </ul>
 */
public class GuiAugments extends ListDetailScreen {

    private static final int SEG_Y = 26, SEG_H = 14;
    /** The part last open, kept while switching between the DRT window's tabs. */
    private static AugmentPage remembered;

    private int scroll;
    private AugmentStats stats = new AugmentStats(List.of(), List.of());
    private List<AugmentStats.Line> right = List.of();
    private WipeRows<AugmentLog.Run> view = new WipeRows<>(List.of(), List.of(), w -> List.of());
    /** The log is being read off the client thread (the screen shows that instead of the page). */
    private boolean loading;

    private boolean closed;
    private int loadGen;
    private AugmentPage page;
    private IntField costField;

    @Override
    protected void init() {
        layoutFrame(600);
        MenuButtons.addModule(this, px, py, pw, this::addRenderableWidget);
        addRunButtons(this::deleteRun, this::startRename, renameFieldX(), renameFieldW());
        costField = AugmentModule.newCostField(font);
        costField.box().setBordered(true);
        addRenderableWidget(costField.box());
        costField.place(px + 150, py + SEG_Y + SEG_H + 20, 50, 14, true, true);
        costField.show((int) AugmentModule.rollCost());
        addScopeButton(px + pw - 124, py + SEG_Y, 112);
        addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.augmentsScreen.cleanUp")), b -> cleanUp())
                        .bounds(px + 6, py + ph - 24, 80, 18)
                        .build());
        updateButtons();
        startLoad();
    }

    /** Opens the shared clean-up window for augments.jsonl; the page is read again when it closes. */
    private void cleanUp() {
        minecraft.gui.setScreen(new CleanUpScreen(this, AugmentLog.cleanUp()));
    }

    /** Reads augments.jsonl on the log's own thread; the screen is filled in on the client thread when it is done (a stale answer is dropped). */
    private void startLoad() {
        loading = true;
        int gen = ++loadGen;
        AugmentLog.loadScopedAsync(StatsScope.allWipes())
                .whenComplete((data, err) -> minecraft.execute(() -> {
                    if (gen != loadGen || closed) return;
                    if (err != null) Failures.skipped("GuiAugments.load", err);
                    apply(data);
                }));
    }

    /** Takes the loaded log (null when it could not be read: an empty history) and shows the page. */
    @SuppressWarnings("unchecked")
    private void apply(Object[] data) {
        List<AugmentLog.Roll> rolls = data == null ? List.of() : (List<AugmentLog.Roll>) data[0];
        List<AugmentLog.Run> all = data == null ? List.of() : (List<AugmentLog.Run>) data[1];
        List<AugmentLog.Run> live = data == null ? List.of() : (List<AugmentLog.Run>) data[2];
        stats = new AugmentStats(rolls, all);
        right = stats.details();
        File dir = Session.baseDir();
        view = new WipeRows<>(
                new AugmentStats(List.of(), live).runsNewestFirst(), ArchiveView.groups(dir, Kind.AUGMENTS), w -> {
                    @SuppressWarnings("unchecked")
                    List<AugmentLog.Run> archived = (List<AugmentLog.Run>)
                            AugmentLog.load(ArchiveView.file(dir, w.id(), Kind.AUGMENTS.file())
                                    .toPath())[1];
                    return new AugmentStats(List.of(), archived).runsNewestFirst();
                });
        list.clamp(view.size());
        if (page == null)
            page = remembered != null
                    ? remembered
                    : AugmentPage.defaultFor(AugmentModule.lastItemName() != null, stats.rolls() > 0);
        loading = false;
        updateButtons();
    }

    @Override
    public void removed() {
        closed = true;
        super.removed();
    }

    private void setPage(AugmentPage p) {
        page = remembered = p;
        scroll = 0;
        renaming = false;
        disarm();
        updateButtons();
    }

    private WipeRows.Row<AugmentLog.Run> row() {
        return view.size() == 0 ? null : view.rows().get(Math.min(list.selected(), view.size() - 1));
    }

    /** The selected run; null on a group row or an empty list. */
    private AugmentLog.Run sel() {
        WipeRows.Row<AugmentLog.Run> r = row();
        return r == null ? null : r.item();
    }

    /** Only live runs can be deleted or renamed; an archived one is read-only. */
    private boolean editable() {
        WipeRows.Row<AugmentLog.Run> r = row();
        return r != null && !r.isGroup() && !r.archived();
    }

    @Override
    protected void onSelect(int i, boolean fromKey) {
        super.onSelect(i, fromKey);
        WipeRows.Row<AugmentLog.Run> r = view.rows().get(i);
        if (r.isGroup()) {
            view.toggle(r.wipe().id());
            list.clamp(view.size());
        }
        list.detailScroll(0);
        updateButtons();
    }

    @Override
    protected void updateButtons() {
        boolean onRuns = page == AugmentPage.RUNS;
        boolean has = onRuns && editable();
        boolean delArmed = has && armedFor(String.valueOf(sel().t));
        btnDelete.setMessage(Component.literal(
                delArmed
                        ? Lang.get("drtcompanion.augmentsScreen.confirm")
                        : Lang.get("drtcompanion.augmentsScreen.delete")));
        btnDelete.visible = onRuns && !renaming;
        btnRename.visible = onRuns && !renaming;
        btnDelete.active = btnRename.active = has;
        btnClose.visible = !renaming;
        btnSave.visible = btnCancel.visible = renameField.visible = onRuns && renaming;
        costField.box().visible = page == AugmentPage.ODDS;
        if (!costField.box().visible) costField.blur();
        if (onRuns && renaming) focusRename();
    }

    private void deleteRun() {
        if (!editable()) return;
        String id = String.valueOf(sel().t);
        if (!confirm(id)) return;
        AugmentLog.deleteRunAsync(sel().t);
        reload();
    }

    private void startRename() {
        if (!editable()) return;
        String n = sel().name;
        beginRename(n == null ? "" : n);
    }

    @Override
    protected void saveRename() {
        if (editable()) AugmentLog.renameRunAsync(sel().t, renameField.getValue());
        renaming = false;
        reload();
    }

    private void reload() {
        rebuildWidgets(); // (init() alone would stack a second set of widgets over the first); it starts the load
        list.detailScroll(0);
        updateButtons();
    }

    @Override
    protected int itemCount() {
        return view.size();
    }

    @Override
    protected boolean navKeys() {
        return page == AugmentPage.RUNS;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (super.mouseClicked(e, doubleClick)) return true;
        if (MainTabs.click(minecraft, font, px, py, pw, e.x(), e.y(), "augments")) return true;
        AugmentPage seg = segmentAt(e.x(), e.y());
        if (seg != null) {
            if (seg != page) setPage(seg);
            return true;
        }
        return page == AugmentPage.RUNS && !renaming && clickList(e.x(), e.y());
    }

    private static final int SEG_W = 84;

    private AugmentPage segmentAt(double mx, double my) {
        if (my < py + SEG_Y || my >= py + SEG_Y + SEG_H) return null;
        AugmentPage[] all = AugmentPage.values();
        for (int i = 0; i < all.length; i++) {
            int x = px + 8 + i * SEG_W;
            if (mx >= x && mx < x + SEG_W) return all[i];
        }
        return null;
    }

    @Override
    protected int top() {
        return py + SEG_Y + SEG_H + 6;
    }

    @Override
    protected int leftW() {
        return Math.max(170, pw / 3);
    }

    /** The Odds page's rows for the last item seen at a smith. */
    private List<String[]> oddsRows() {
        return AugmentModule.oddsRows(AugmentModule.lastItemStats(), AugmentModule.lastItemMythic());
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (loading) return true;
        int dir = sy > 0 ? -1 : 1;
        if (page == AugmentPage.ODDS) {
            scroll = Math.max(0, Math.min(Math.max(0, oddsRows().size() + 4 - visibleLines()), scroll + dir * 3));
        } else if (page == AugmentPage.STATS) {
            scroll = Math.max(0, Math.min(Math.max(0, right.size() - statsLines()), scroll + dir * 3));
        } else if (mx < px + leftW()) {
            scrollList(dir);
        } else {
            if (sel() != null)
                list.scrollDetail(dir * 3, Math.max(0, stats.runDetails(sel()).size() - statsLines()));
        }
        return true;
    }

    /** How many lines of 10 px the panes (Stats, run details) show. */
    private int statsLines() {
        return Math.max(1, (bottom() - top() - 4) / 10);
    }

    private int visibleLines() {
        return Math.max(1, (bottom() - top() - 8) / 10);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        drawFrame(g);
        MainTabs.draw(g, font, px, py, pw, "augments", mx, my);
        expireArmed();
        AugmentPage hover = segmentAt(mx, my);
        AugmentPage[] all = AugmentPage.values();
        for (int i = 0; i < all.length; i++) {
            int x = px + 8 + i * SEG_W;
            boolean sel = all[i] == page;
            g.fill(
                    x,
                    py + SEG_Y,
                    x + SEG_W - 2,
                    py + SEG_Y + SEG_H,
                    sel ? Theme.ROW : all[i] == hover ? Theme.HOVER_STRONG : 0x40141923);
            if (sel) g.fill(x, py + SEG_Y + SEG_H - 2, x + SEG_W - 2, py + SEG_Y + SEG_H, Theme.ACCENT);
            String l = all[i].label;
            g.text(font, l, x + (SEG_W - 2 - font.width(l)) / 2, py + SEG_Y + 3, sel ? 0xFFFFFFFF : 0xFFA0A8B8, false);
        }
        if (loading) {
            g.fill(px + 6, top() - 2, px + pw - 6, bottom(), Theme.PANE);
            StatPanel.text(
                    g,
                    font,
                    Lang.get("drtcompanion.augmentsScreen.loadingTheAugmentHistory"),
                    px + 12,
                    top() + 6,
                    StatPanel.MUTED,
                    false);
            super.extractRenderState(g, mx, my, pt);
            return;
        }
        drawBusy(g, px + 92, py + ph - 19);
        switch (page) {
            case ODDS:
                drawOdds(g, mx, my);
                break;
            case STATS:
                drawStats(g, mx, my);
                break;
            default:
                drawRuns(g, mx, my);
                break;
        }
        super.extractRenderState(g, mx, my, pt);
    }

    private void drawOdds(GuiGraphicsExtractor g, int mx, int my) {
        int top = top(), bottom = bottom();
        g.fill(px + 6, top - 2, px + pw - 6, bottom, Theme.PANE);
        String item = AugmentModule.lastItemName();
        int y = top + 4, x = px + 12, w = pw - 24;
        String itemLine = item == null
                ? Lang.get("drtcompanion.augmentsScreen.noItemSeenYet")
                : Lang.get("drtcompanion.augmentsScreen.item") + item + " §8· §7"
                        + AugmentModule.lastItemStats().size()
                        + Lang.get("drtcompanion.augmentsScreen.bonusStats")
                        + (AugmentModule.lastItemMythic() ? Lang.get("drtcompanion.augmentsScreen.mythic") : "");
        StatPanel.text(g, font, FitText.cut(font, itemLine, w, StatPanel.TEXT), x, y, StatPanel.VALUE, false);
        StatPanel.text(
                g, font, Lang.get("drtcompanion.augmentsScreen.rerollCostGemsPer"), x, y + 12, StatPanel.VALUE, false);
        StatPanel.text(
                g,
                font,
                Lang.get("drtcompanion.augmentsScreen.digits0HidesGems"),
                px + 206,
                y + 12,
                StatPanel.MUTED,
                false);
        y += 30;
        if (item == null) {
            StatPanel.text(
                    g, font, Lang.get("drtcompanion.augmentsScreen.openTheArmorsmithOr"), x, y, StatPanel.MUTED, false);
            y += 14;
        }
        List<String[]> rows = oddsRows();
        for (int i = scroll; i < rows.size(); i++) {
            if (y + 10 > bottom) break;
            String[] r = rows.get(i);
            if (r[1] == null) {
                StatPanel.text(g, font, FitText.cut(font, r[0], w, StatPanel.TEXT), x, y, StatPanel.VALUE, false);
            } else {
                int labelW = w - StatPanel.width(font, r[1]) - 8;
                StatPanel.text(g, font, FitText.cut(font, r[0], labelW, StatPanel.TEXT), x, y, StatPanel.VALUE, false);
                StatPanel.text(g, font, r[1], x + w - StatPanel.width(font, r[1]), y, StatPanel.VALUE, false);
            }
            y += 10;
        }
        drawPageBar(g, mx, my, px + pw - 6, top, bottom - 2, rows.size() + 4, visibleLines(), scroll, v -> scroll = v);
    }

    private void drawStats(GuiGraphicsExtractor g, int mx, int my) {
        int top = top(), bottom = bottom(), leftW = leftW();
        fillPanes(g, top, bottom);
        if (stats.rolls() == 0) {
            StatPanel.text(
                    g,
                    font,
                    Lang.get("drtcompanion.augmentsScreen.noAugmentsYetOpen"),
                    px + 12,
                    top + 6,
                    StatPanel.MUTED,
                    false);
            return;
        }
        int y = top + 4;
        for (AugmentStats.Line l : stats.summary()) y = line(g, l, px + 12, y, leftW - 18);
        int ry = top + 4, rx = px + leftW + 10, rw = pw - leftW - 22;
        for (int i = scroll; i < right.size(); i++) {
            if (ry + 10 > bottom) break;
            ry = line(g, right.get(i), rx, ry, rw);
        }
        drawPageBar(g, mx, my, px + pw - 6, top, bottom - 2, right.size(), statsLines(), scroll, v -> scroll = v);
    }

    private void drawRuns(GuiGraphicsExtractor g, int mx, int my) {
        int top = top(), bottom = bottom(), leftW = leftW();
        fillPanes(g, top, bottom);
        if (view.size() == 0) {
            StatPanel.text(
                    g,
                    font,
                    Lang.get("drtcompanion.augmentsScreen.noAugmentRunsYet"),
                    px + 12,
                    top + 6,
                    StatPanel.MUTED,
                    false);
            return;
        }
        drawListBar(g, mx, my);
        int hover = listIndexAt(mx, my);
        for (int row = 0; row < visibleItems() && row + list.listScroll() < view.size(); row++) {
            int i = row + list.listScroll();
            WipeRows.Row<AugmentLog.Run> wr = view.rows().get(i);
            int y = top + row * ITEM_H;
            rowBackground(g, y, i == list.selected(), i == hover);
            if (wr.isGroup()) {
                drawGroupRow(
                        g,
                        y,
                        wr.wipe().name(),
                        "up to " + wr.wipe().date() + " \u00b7 " + wr.count()
                                + Lang.get("drtcompanion.augmentsScreen.rows"),
                        wr.open());
                continue;
            }
            AugmentLog.Run r = wr.item();
            boolean ok = r.result != null && r.result.startsWith(Lang.get("drtcompanion.augmentsScreen.targets"));
            g.text(
                    font,
                    FitText.cut(font, (ok ? "§a✔ §f" : "§c✘ §f") + AugmentStats.runTitle(r), leftW - 20 - ScrollBar.W),
                    px + 12,
                    y + 3,
                    StatPanel.VALUE,
                    true);
            StatPanel.text(
                    g,
                    font,
                    "§7" + Stamp.dateTime(r.t) + " §8· §7" + r.rolls + Lang.get("drtcompanion.augmentsScreen.rolls")
                            + String.format("%,d", r.gems) + "g",
                    px + 12,
                    y + 14,
                    StatPanel.LABEL,
                    false);
        }
        if (sel() == null) {
            Wipe w = row().wipe();
            StatPanel.text(g, font, "\u00a7l" + w.name(), px + leftW + 10, top + 4, StatPanel.VALUE, false);
            StatPanel.text(
                    g,
                    font,
                    Lang.get("drtcompanion.augmentsScreen.archivedWipeUpTo")
                            + w.date()
                            + Lang.get("drtcompanion.augmentsScreen.clickTheRowTo"),
                    px + leftW + 10,
                    top + 16,
                    StatPanel.MUTED,
                    false);
            return;
        }
        List<AugmentStats.Line> d = stats.runDetails(sel());
        int ry = top + 4, rx = px + leftW + 10, rw = pw - leftW - 22;
        list.detailScroll(Math.min(list.detailScroll(), Math.max(0, d.size() - statsLines())));
        drawDetailBar(g, mx, my, px + pw - 6, top, bottom - 2, d.size(), statsLines());
        for (int i = list.detailScroll(); i < d.size(); i++) {
            if (ry + 10 > bottom) break;
            ry = line(g, d.get(i), rx, ry, rw);
        }
        if (renaming)
            g.text(
                    font,
                    Lang.get("drtcompanion.augmentsScreen.name"),
                    px + leftW + 8,
                    py + ph - 19,
                    StatPanel.LABEL,
                    false);
    }

    /** One line: a heading, a text row, or a labelled bar (fraction + value). Returns the next y. */
    private int line(GuiGraphicsExtractor g, AugmentStats.Line l, int x, int y, int w) {
        if (l.heading) {
            StatPanel.text(
                    g, font, FitText.cut(font, "§l" + l.label, w, StatPanel.TEXT), x, y + 2, StatPanel.MUTED, false);
            return y + 12;
        }
        if (l.fraction < 0) {
            int valW = l.value == null ? 0 : StatPanel.width(font, l.value) + 8;
            StatPanel.text(g, font, FitText.cut(font, l.label, w - valW, StatPanel.TEXT), x, y, StatPanel.VALUE, false);
            if (l.value != null)
                StatPanel.text(g, font, l.value, x + w - StatPanel.width(font, l.value), y, StatPanel.VALUE, false);
            return y + 10;
        }
        int bw = Math.max(30, w / 3), bx = x + w - bw;
        StatPanel.text(
                g,
                font,
                FitText.cut(
                        font,
                        l.label,
                        bw > 0 ? w - bw - 8 - (l.value == null ? 0 : StatPanel.width(font, l.value)) : w,
                        StatPanel.TEXT),
                x,
                y + 1,
                StatPanel.VALUE,
                false);
        g.fill(bx, y + 1, bx + bw, y + 8, 0x80151821);
        g.fill(bx, y + 1, bx + Math.round(bw * Math.min(1F, l.fraction)), y + 8, l.colour);
        if (l.value != null)
            StatPanel.text(g, font, l.value, bx - 4 - StatPanel.width(font, l.value), y + 1, StatPanel.LABEL, false);
        return y + 10;
    }

    /** Back and Escape close the menu. */
    @Override
    public void onClose() {
        minecraft.gui.setScreen(null);
    }
}
