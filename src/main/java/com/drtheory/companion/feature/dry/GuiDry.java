package com.drtheory.companion.feature.dry;

import com.drtheory.companion.core.dry.DryModel;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.feature.hud.StatPanel;
import com.drtheory.companion.feature.run.DryLive;
import com.drtheory.companion.ui.CleanUpScreen;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.ListDetailScreen;
import com.drtheory.companion.ui.MainTabs;
import com.drtheory.companion.ui.MenuButtons;
import com.drtheory.companion.ui.ScrollBar;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * DRT window → Dry tab: how long you have gone without a drop. The list on the left has four groups (tiers, tier and rarity, named
 * elites, dungeons); the right pane lists the group's rows with the kills (or rolls) since the last drop, the drops seen and when the last one
 * was. The counters are the current character's ({@link DryLive}); "Reset" starts a group or everything again, each after a second click.
 */
public class GuiDry extends ListDetailScreen {

    /** The gap between columns and the height of the two heading lines, in pixels (the columns are as wide as their text). */
    static final int COL_GAP = 8, HEADING_H = 24;

    private static final DryView.Section[] SECTIONS = DryView.Section.values();

    private Button resetGroup, resetAll;
    private List<DryView.Row> rows = List.of();
    private String[] summaries = new String[SECTIONS.length];
    private boolean haveCharacter;

    @Override
    protected void init() {
        layoutFrame(600);
        MenuButtons.addModule(this, px, py, pw, this::addRenderableWidget);
        int by = py + ph - 24;
        addRenderableWidget(Button.builder(
                        Component.literal(Lang.get("drtcompanion.dryScreen.cleanUp")), b -> cleanUp())
                .bounds(px + 6, by, 70, 18)
                .tooltip(Tooltip.create(Component.literal(Lang.get("drtcompanion.dryScreen.resetTheRowsWhose"))))
                .build());
        resetGroup = addRenderableWidget(Button.builder(
                        Component.literal(Lang.get("drtcompanion.dryScreen.resetGroup")), b -> resetSelected())
                .bounds(px + pw - 8 - 70 * 2 - 4 - 90 - 4, by, 90, 18)
                .tooltip(Tooltip.create(Component.literal(Lang.get("drtcompanion.dryScreen.startsTheSelectedGroup"))))
                .build());
        resetAll = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.dryScreen.resetAll")), b -> resetEverything())
                        .bounds(px + pw - 8 - 70 * 2 - 4, by, 70, 18)
                        .build());
        btnClose = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.dryScreen.close")), b -> onClose())
                        .bounds(px + pw - 8 - 70, by, 70, 18)
                        .build());
        list.clamp(SECTIONS.length);
        reload();
        updateButtons();
    }

    /** Reads the selected group's rows and every group's summary line. */
    private void reload() {
        DryView.Section s = section();
        Object[] got = DryLive.read(m -> new Object[] {DryView.rows(m, s), summaries(m)}, null);
        haveCharacter = got != null;
        if (!haveCharacter) {
            rows = List.of();
            return;
        }
        @SuppressWarnings("unchecked")
        List<DryView.Row> r = (List<DryView.Row>) got[0];
        rows = r;
        summaries = (String[]) got[1];
    }

    private static String[] summaries(DryModel m) {
        String[] out = new String[SECTIONS.length];
        for (int i = 0; i < out.length; i++) out[i] = DryView.summary(m, SECTIONS[i]);
        return out;
    }

    private DryView.Section section() {
        return SECTIONS[Math.min(list.selected(), SECTIONS.length - 1)];
    }

    private void cleanUp() {
        minecraft.gui.setScreen(new CleanUpScreen(this, new DryCleanUp(() -> {})));
    }

    private void resetSelected() {
        DryView.Section s = section();
        if (!confirm("group" + s.ordinal())) return;
        DryCleanUp.reset(s);
        reload();
        updateButtons();
    }

    private void resetEverything() {
        if (!confirm("all")) return;
        new DryCleanUp(() -> {}).deleteAll();
        reload();
        updateButtons();
    }

    @Override
    protected void updateButtons() {
        resetGroup.active = haveCharacter;
        resetGroup.setMessage(Component.literal(
                armedFor("group" + section().ordinal())
                        ? Lang.get("drtcompanion.dryScreen.confirm")
                        : Lang.get("drtcompanion.dryScreen.resetGroup")));
        resetAll.active = haveCharacter;
        resetAll.setMessage(Component.literal(
                armedFor("all")
                        ? Lang.get("drtcompanion.dryScreen.confirm")
                        : Lang.get("drtcompanion.dryScreen.resetAll")));
    }

    @Override
    public void tick() {
        super.tick();
        reload(); // the counters move while the tab is open
    }

    @Override
    protected void onSelect(int i, boolean fromKey) {
        super.onSelect(i, fromKey);
        list.detailScroll(0);
        reload();
        updateButtons();
    }

    @Override
    protected int itemCount() {
        return SECTIONS.length;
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
        if (MainTabs.click(minecraft, font, px, py, pw, e.x(), e.y(), "dry")) return true;
        return clickList(e.x(), e.y());
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int dir = sy > 0 ? -1 : 1;
        if (mx < px + leftW()) scrollList(dir);
        else list.scrollDetail(dir * 3, Math.max(0, rows.size() - detailLines()));
        return true;
    }

    /** How many rows fit under the two heading lines of the right pane. */
    private int detailLines() {
        return Math.max(1, (bottom() - (top() + 4 + HEADING_H)) / 10);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        drawFrame(g);
        MainTabs.draw(g, font, px, py, pw, "dry", mx, my);
        expireArmed();
        int top = top(), bottom = bottom(), leftW = leftW();
        fillPanes(g, top, bottom);
        drawSections(g, mx, my, leftW);
        drawListBar(g, mx, my);
        drawRows(g, mx, my, top, bottom, leftW);
        super.extractRenderState(g, mx, my, pt);
    }

    private void drawSections(GuiGraphicsExtractor g, int mx, int my, int leftW) {
        int hover = listIndexAt(mx, my);
        for (int row = 0; row < visibleItems() && row + list.listScroll() < SECTIONS.length; row++) {
            int i = row + list.listScroll();
            int y = top() + row * ITEM_H;
            rowBackground(g, y, i == list.selected(), i == hover);
            g.text(
                    font,
                    FitText.cut(font, SECTIONS[i].title(), leftW - 20 - ScrollBar.W),
                    px + 12,
                    y + 3,
                    StatPanel.VALUE,
                    true);
            String sub = haveCharacter ? summaries[i] : "";
            StatPanel.text(
                    g,
                    font,
                    FitText.cut(font, sub == null ? "" : sub, leftW - 20 - ScrollBar.W),
                    px + 12,
                    y + 14,
                    StatPanel.LABEL,
                    false);
        }
    }

    private void drawRows(GuiGraphicsExtractor g, int mx, int my, int top, int bottom, int leftW) {
        int rx = px + leftW + 10, lastX = px + pw - 12 - ScrollBar.W - 2, ry = top + 4;
        if (!haveCharacter) {
            StatPanel.text(g, font, Lang.get("drtcompanion.dryScreen.joinAServerThe"), rx, ry, StatPanel.MUTED, false);
            return;
        }
        if (DryLive.seeding()) {
            StatPanel.text(
                    g, font, Lang.get("drtcompanion.dryScreen.readingYourHistory"), rx, ry, StatPanel.MUTED, false);
            return;
        }
        // The columns sit at the pane's right edge, each as wide as its widest text (heading, or "12 days ago") and a
        // gap: "Last drop"
        // touches the edge, "Drops" and "Dry" follow to its left. The widths are measured with the font in use, so a
        // wide font never overlaps them.
        long now = System.currentTimeMillis();
        int lastW = colW(Lang.get("drtcompanion.dryScreen.lastDrop"), "99 days ago"),
                dropsW = colW(Lang.get("drtcompanion.dryScreen.drops"), ""),
                dryW = colW(Lang.get("drtcompanion.dryScreen.dry"), "");
        for (DryView.Row r : rows) {
            lastW = Math.max(lastW, StatPanel.width(font, DryView.ago(now, r.last())) + COL_GAP);
            dropsW = Math.max(dropsW, StatPanel.width(font, DryView.number(r.drops())) + COL_GAP);
            dryW = Math.max(dryW, StatPanel.width(font, DryView.number(r.dry())) + COL_GAP);
        }
        int dropsRight = lastX - lastW, dryRight = dropsRight - dropsW, labelRight = dryRight - dryW;
        StatPanel.text(g, font, FitText.cut(font, section().about(), lastX - rx), rx, ry, StatPanel.LABEL, false);
        ry += 12;
        right(g, Lang.get("drtcompanion.dryScreen.dry"), dryRight, ry, StatPanel.LABEL);
        right(g, Lang.get("drtcompanion.dryScreen.drops"), dropsRight, ry, StatPanel.LABEL);
        right(g, Lang.get("drtcompanion.dryScreen.lastDrop"), lastX, ry, StatPanel.LABEL);
        ry += HEADING_H - 12;
        int visible = detailLines();
        list.detailScroll(Math.min(list.detailScroll(), Math.max(0, rows.size() - visible)));
        drawDetailBar(g, mx, my, px + pw - 6, ry - 2, bottom - 2, rows.size(), visible);
        for (int i = list.detailScroll(); i < rows.size() && ry + 10 <= bottom; i++) {
            DryView.Row r = rows.get(i);
            StatPanel.text(g, font, FitText.cut(font, r.label(), labelRight - rx), rx, ry, StatPanel.VALUE, false);
            right(g, DryView.number(r.dry()), dryRight, ry, r.dry() > 0 ? StatPanel.VALUE : StatPanel.LABEL);
            right(g, DryView.number(r.drops()), dropsRight, ry, StatPanel.LABEL);
            right(g, DryView.ago(now, r.last()), lastX, ry, r.last() > 0 ? StatPanel.VALUE : StatPanel.LABEL);
            ry += 10;
        }
    }

    /** A column's width: its widest text (the heading or a sample value) and the gap to the column before it. */
    private int colW(String heading, String sample) {
        return Math.max(StatPanel.width(font, heading), StatPanel.width(font, sample)) + COL_GAP;
    }

    private void right(GuiGraphicsExtractor g, String text, int rightEdge, int y, int colour) {
        StatPanel.text(g, font, text, rightEdge - StatPanel.width(font, text), y, colour, false);
    }

    /** Back and Escape close the menu. */
    @Override
    public void onClose() {
        minecraft.gui.setScreen(null);
    }
}
