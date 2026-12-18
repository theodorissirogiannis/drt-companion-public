package com.drtheory.companion.feature.combat;

import com.drtheory.companion.core.combat.CombatStore;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.ByteSize;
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
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * DRT window → Combat tab (Beta): the play sessions newest first, each with its PvE total, its boss fights and its PvP fights, and the
 * selected record's details (damage, the effects' estimates, procs, potion healing, per opponent). Data: drt-companion/combat.jsonl.
 */
public class GuiCombat extends ListDetailScreen {

    /** The width of one value column of the detail pane, in pixels. */
    static final int COLUMN_W = 62;

    private List<CombatView.Item> items = List.of();
    private Button delete, deleteSession;
    private String size = "";

    @Override
    protected void init() {
        layoutFrame(600);
        File base = Session.baseDir();
        items = base == null ? List.of() : CombatView.items(CombatStore.load(base));
        size = base == null
                ? ""
                : ByteSize.human(CombatStore.sizeOnDisk(base)) + Lang.get("drtcompanion.combatScreen.onDisk");
        list.clamp(items.size());
        MenuButtons.addModule(this, px, py, pw, this::addRenderableWidget);
        int by = py + ph - 24;
        addRenderableWidget(Button.builder(
                        Component.literal(Lang.get("drtcompanion.combatScreen.cleanUp")), b -> cleanUp())
                .bounds(px + 6, by, 70, 18)
                .tooltip(Tooltip.create(Component.literal(Lang.get("drtcompanion.combatScreen.sizeOnDiskDelete"))))
                .build());
        deleteSession = addRenderableWidget(Button.builder(
                        Component.literal(Lang.get("drtcompanion.combatScreen.deleteSession")),
                        b -> deleteWholeSession())
                .bounds(px + pw - 8 - 70 * 2 - 4 - 90 - 4, by, 90, 18)
                .tooltip(Tooltip.create(Component.literal(Lang.get("drtcompanion.combatScreen.deletesEveryRecordOf"))))
                .build());
        delete = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.combatScreen.delete")), b -> deleteSelected())
                        .bounds(px + pw - 8 - 70 * 2 - 4, by, 70, 18)
                        .build());
        btnClose = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.combatScreen.close")), b -> onClose())
                        .bounds(px + pw - 8 - 70, by, 70, 18)
                        .build());
        updateButtons();
    }

    private CombatView.Item sel() {
        return items.isEmpty() ? null : items.get(Math.min(list.selected(), items.size() - 1));
    }

    /** Opens the shared clean-up window for combat.jsonl; the list is read again when it closes. */
    private void cleanUp() {
        minecraft.gui.setScreen(new CleanUpScreen(this, new CombatCleanUp(() -> {})));
    }

    @Override
    protected void updateButtons() {
        CombatView.Item s = sel();
        boolean has = s != null && !s.header();
        delete.active = has;
        delete.setMessage(Component.literal(
                has && armedFor(s.record().id)
                        ? Lang.get("drtcompanion.combatScreen.confirm")
                        : Lang.get("drtcompanion.combatScreen.delete")));
        deleteSession.active = s != null;
        deleteSession.setMessage(Component.literal(
                s != null && armedFor("session" + s.session())
                        ? Lang.get("drtcompanion.combatScreen.confirm")
                        : Lang.get("drtcompanion.combatScreen.deleteSession")));
    }

    private void deleteWholeSession() {
        CombatView.Item s = sel();
        File base = Session.baseDir();
        if (s == null || base == null || !confirm("session" + s.session())) return;
        CombatStore.deleteSession(base, s.session());
        CombatStore.await();
        rebuildWidgets();
        list.select(0);
        updateButtons();
    }

    private void deleteSelected() {
        CombatView.Item s = sel();
        File base = Session.baseDir();
        if (s == null || s.header() || base == null || !confirm(s.record().id)) return;
        CombatStore.delete(base, s.record().id);
        CombatStore.await();
        int keep = list.selected();
        rebuildWidgets();
        list.select(Math.min(keep, Math.max(0, items.size() - 1)));
        updateButtons();
    }

    @Override
    protected void onSelect(int i, boolean fromKey) {
        super.onSelect(i, fromKey);
        list.detailScroll(0);
        updateButtons();
    }

    @Override
    protected int itemCount() {
        return items.size();
    }

    @Override
    protected int top() {
        return py + 30;
    }

    @Override
    protected int leftW() {
        return Math.max(190, pw / 3);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (super.mouseClicked(e, doubleClick)) return true;
        if (MainTabs.click(minecraft, font, px, py, pw, e.x(), e.y(), "combat")) return true;
        return clickList(e.x(), e.y());
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int dir = sy > 0 ? -1 : 1;
        CombatView.Item s = sel();
        if (mx < px + leftW()) scrollList(dir);
        else if (s != null && !s.header())
            list.scrollDetail(
                    dir * 3, Math.max(0, CombatView.details(s.record()).size() - detailLines()));
        return true;
    }

    /** How many detail lines fit in the right pane. */
    private int detailLines() {
        return Math.max(1, (bottom() - (top() + 4)) / 10);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        drawFrame(g);
        MainTabs.draw(g, font, px, py, pw, "combat", mx, my);
        expireArmed();
        int top = top(), bottom = bottom(), leftW = leftW();
        fillPanes(g, top, bottom);
        if (items.isEmpty()) {
            StatPanel.text(
                    g,
                    font,
                    Lang.get("drtcompanion.combatScreen.noCombatYetFight"),
                    px + 12,
                    top + 6,
                    StatPanel.MUTED,
                    false);
        } else {
            drawItems(g, mx, my, leftW);
            drawListBar(g, mx, my);
            drawDetails(g, mx, my, top, bottom, leftW);
        }
        g.text(font, Lang.get("drtcompanion.combatScreen.beta"), px + pw - 40, py + ph - 19 - 12, Theme.ACCENT, false);
        g.text(font, size, px + 90, py + ph - 20, Theme.MUTED, false);
        super.extractRenderState(g, mx, my, pt);
    }

    private void drawItems(GuiGraphicsExtractor g, int mx, int my, int leftW) {
        int hover = listIndexAt(mx, my);
        for (int row = 0; row < visibleItems() && row + list.listScroll() < items.size(); row++) {
            int i = row + list.listScroll();
            CombatView.Item it = items.get(i);
            int y = top() + row * ITEM_H;
            rowBackground(g, y, i == list.selected(), i == hover);
            int indent = it.header() ? 0 : 8;
            g.text(
                    font,
                    FitText.cut(font, it.title(), leftW - 20 - ScrollBar.W - indent),
                    px + 12 + indent,
                    y + 3,
                    StatPanel.VALUE,
                    true);
            StatPanel.text(
                    g,
                    font,
                    FitText.cut(font, it.sub(), leftW - 20 - ScrollBar.W - indent),
                    px + 12 + indent,
                    y + 14,
                    StatPanel.LABEL,
                    false);
        }
    }

    private void drawDetails(GuiGraphicsExtractor g, int mx, int my, int top, int bottom, int leftW) {
        CombatView.Item s = sel();
        int ry = top + 4, rx = px + leftW + 10, rw = pw - leftW - 22;
        if (s == null || s.header()) {
            StatPanel.text(
                    g, font, Lang.get("drtcompanion.combatScreen.pickARecordPve"), rx, ry, StatPanel.MUTED, false);
            return;
        }
        List<String[]> d = CombatView.details(s.record());
        list.detailScroll(Math.min(list.detailScroll(), Math.max(0, d.size() - detailLines())));
        drawDetailBar(g, mx, my, px + pw - 6, top, bottom - 2, d.size(), detailLines());
        int[] rights = columnRights(d, rx + rw);
        for (int i = list.detailScroll(); i < d.size(); i++) {
            if (ry + 10 > bottom) break;
            String[] l = d.get(i);
            StatPanel.text(g, font, l[0], rx, ry, StatPanel.VALUE, false);
            // The values are columns at the pane's right edge: the last one touches it, the others are one column width
            // apart.
            for (int c = 1; c < l.length; c++) {
                if (l[c] == null || l[c].isEmpty()) continue;
                int right = rights[l.length - 1 - c];
                StatPanel.text(g, font, l[c], right - StatPanel.width(font, l[c]), ry, StatPanel.VALUE, false);
            }
            ry += 10;
        }
    }

    /**
     * The right edge of each value column, counted from the pane's right edge (index 0 touches it): a column is as wide as its widest text
     * and a gap, at least {@link #COLUMN_W}, so a wide font or a long heading ("Per second") never runs into the column beside it.
     */
    private int[] columnRights(List<String[]> lines, int edge) {
        int cols = 0;
        for (String[] l : lines) cols = Math.max(cols, l.length - 1);
        int[] w = new int[cols];
        java.util.Arrays.fill(w, COLUMN_W);
        for (String[] l : lines)
            for (int c = 1; c < l.length; c++)
                if (l[c] != null) w[l.length - 1 - c] = Math.max(w[l.length - 1 - c], StatPanel.width(font, l[c]) + 8);
        int[] rights = new int[cols];
        int x = edge;
        for (int k = 0; k < cols; k++) {
            rights[k] = x;
            x -= w[k];
        }
        return rights;
    }

    /** Back and Escape close the menu. */
    @Override
    public void onClose() {
        minecraft.gui.setScreen(null);
    }
}
