package com.drtheory.companion.app.menu;

import static com.drtheory.companion.ui.Theme.ACCENT;
import static com.drtheory.companion.ui.Theme.BG;
import static com.drtheory.companion.ui.Theme.HOVER;
import static com.drtheory.companion.ui.Theme.ON;
import static com.drtheory.companion.ui.Theme.PANE;

import com.drtheory.companion.app.menu.SettingsTable.Category;
import com.drtheory.companion.app.menu.SettingsTable.Row;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.TextFit;
import com.drtheory.companion.feature.hud.HudLayout;
import com.drtheory.companion.feature.hud.StatPanel;
import com.drtheory.companion.ui.ScrollBar;
import com.drtheory.companion.ui.Theme;
import com.mojang.blaze3d.platform.InputConstants;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * DRT → Settings. One tab per module of the mod (HUD, Telemetry, Chats — add a {@link Category} to extend it), each with
 * a master switch that turns the whole module off (its parts keep their own switches for when it comes back on), then
 * its options in folding groups: a name and a one-line description each. The HUD tab also holds the stats-panel
 * presets and its sections / cells. Only what is shown or recorded changes; nothing is lost.
 */
public class GuiHudSettings extends Screen {

    private static String tab = "hud";

    private final Screen parent;
    private final List<Row> rows = new ArrayList<>();
    private final ScrollBar bar = new ScrollBar();
    private int scroll = 0, px, py, pw, ph, sessionTick = 0, tabPad = 16, tabGap = 4;
    private final SettingsDebug debug = new SettingsDebug(r -> minecraft.execute(r), Settings.DEBUG_KEEP_DAYS::get);
    private final SettingsWipes wipes = new SettingsWipes(r -> minecraft.execute(r));
    private SettingsRowPainter painter;
    private String wipeDate = LocalDate.now().toString(), wipeName = "";
    private EditBox dateBox, nameBox, searchBox;
    /** What the search field holds (kept across a rebuild of the widgets); empty = the normal paged view. */
    private String query = "";

    private Map<Row, Category> searchTabOf = Map.of();

    /** The settings that have a plain on/off row on some tab (the settings test checks the rest are named). */
    static List<Setting<Boolean>> toggleSettings() {
        return SettingsTable.toggleSettings();
    }

    public GuiHudSettings(Screen parent) {
        super(Component.literal(Lang.get("drtcompanion.hudSettings.drtCompanionSettings")));
        this.parent = parent;
        SettingsTable.categories();
        wipes.reload(tab);
        reloadSessions();
        refilter();
        debug.measure();
    }

    /** Re-read {@code wipes.json} (only while the Wipes tab shows it) and rebuild the rows. */
    private void reloadWipes() {
        if (wipes.reload(tab)) refilter();
    }

    /** Re-read the session folders (only while the Debug tab shows them) and rebuild the rows. */
    private void reloadSessions() {
        if (debug.reload(tab)) refilter();
    }

    @Override
    public void tick() {
        super.tick();
        if (++sessionTick % 20 == 0) {
            reloadSessions();
            reloadWipes();
        }
    }

    private Category current() {
        return SettingsTable.category(tab);
    }

    private boolean searching() {
        return SettingsSearch.active(query);
    }

    private void refilter() {
        rows.clear();
        if (searching()) {
            SettingsSearch.Result found = SettingsSearch.search(SettingsTable.categories(), query);
            rows.addAll(found.rows());
            searchTabOf = found.tabOf();
        } else {
            searchTabOf = Map.of();
            rows.addAll(SettingsLayout.visibleRows(
                    tab, current(), g -> SettingsTable.folded(tab, g), debug.sessions(), wipes.wipes()));
        }
        scroll = SettingsLayout.clampScroll(scroll, rows.size());
    }

    private int[] titleWidths() {
        List<Category> cats = SettingsTable.categories();
        int[] w = new int[cats.size()];
        for (int i = 0; i < w.length; i++) w[i] = font.width(cats.get(i).title());
        return w;
    }

    @Override
    protected void init() {
        painter = new SettingsRowPainter(font, debug, wipes);
        SettingsLayout.TabFit fit = SettingsLayout.fitTabs(width, titleWidths());
        pw = fit.pw();
        ph = Math.min(height - 20, 380);
        tabPad = fit.tabPad();
        tabGap = fit.tabGap();
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        addRenderableWidget(Button.builder(
                        Component.literal(Lang.get("drtcompanion.hudSettings.doneButton")),
                        b -> minecraft.gui.setScreen(parent))
                .bounds(px + pw - 78, py + ph - 24, 70, 18)
                .build());
        searchBox = addRenderableWidget(new EditBox(
                font, px + pw - 138, py + 4, 128, 13, Component.literal(Lang.get("drtcompanion.hudSettings.search"))));
        searchBox.setMaxLength(40);
        searchBox.setHint(Component.literal(Lang.get("drtcompanion.hudSettings.searchSettings")));
        searchBox.setValue(query);
        searchWasOn = searching();
        searchBox.setResponder(t -> {
            query = t;
            scroll = 0;
            refilter();
            // the page's own bottom widgets are for the paged view only
            rebuildWidgetsKeepingSearch();
        });
        if (!searching() && tab.equals("wipes")) {
            int y = py + ph - 48;
            dateBox = addRenderableWidget(new EditBox(
                    font, px + 10, y, 76, 16, Component.literal(Lang.get("drtcompanion.hudSettings.date"))));
            dateBox.setMaxLength(10);
            dateBox.setHint(Component.literal("yyyy-mm-dd"));
            dateBox.setValue(wipeDate);
            dateBox.setResponder(t -> wipeDate = t);
            nameBox = addRenderableWidget(new EditBox(
                    font,
                    px + 92,
                    y,
                    pw - 92 - 10 - 80,
                    16,
                    Component.literal(Lang.get("drtcompanion.hudSettings.name"))));
            nameBox.setMaxLength(48);
            nameBox.setHint(Component.literal(Lang.get("drtcompanion.hudSettings.wipeName")));
            nameBox.setValue(wipeName);
            nameBox.setResponder(t -> wipeName = t);
            addRenderableWidget(Button.builder(Component.literal(Lang.get("drtcompanion.hudSettings.addWipe")), b -> {
                        wipes.add(wipeDate, wipeName);
                        wipeName = "";
                        reloadWipes();
                        rebuildWidgets();
                    })
                    .bounds(px + pw - 78, y - 1, 68, 18)
                    .build());
        }
        if (!searching() && tab.equals("hud")) {
            // Stats-panel presets: one click switches its sections / cells; "Custom" = your own switches (active =
            // green).
            List<String> names = HudLayout.presetNames();
            names.add(HudLayout.CUSTOM);
            String active = HudLayout.activePreset();
            // Own row above the bottom bar (they ran into Done), sized to the panel.
            int bx = px + 62, bw = (pw - 62 - 10) / names.size() - 2;
            for (String name : names) {
                addRenderableWidget(Button.builder(Component.literal((name.equals(active) ? "§a" : "") + name), b -> {
                            HudLayout.applyPreset(name, StatPanel.sections(SettingsTable.zeroSource(), 0, true));
                            rebuildWidgets();
                        })
                        .bounds(bx, py + ph - 48, bw, 18)
                        .build());
                bx += bw + 2;
            }
        }
    }

    /** Rebuilds the widgets after the query changed, keeping the search field and its cursor (it is rebuilt with the rest). */
    private void rebuildWidgetsKeepingSearch() {
        boolean wasSearching = searchWasOn;
        searchWasOn = searching();
        if (wasSearching == searchWasOn) return; // only the list changed: the page's widgets are the same
        int cursor = searchBox.getCursorPosition();
        rebuildWidgets();
        searchBox.setFocused(true);
        setFocused(searchBox);
        searchBox.setCursorPosition(Math.min(cursor, searchBox.getValue().length()));
    }

    private boolean searchWasOn;

    @Override
    public boolean keyPressed(KeyEvent e) {
        // like the mod's other text fields: Escape first leaves the field, the next one closes the screen
        if (e.key() == InputConstants.KEY_ESCAPE && searchBox != null && searchBox.isFocused()) {
            searchBox.setFocused(false);
            setFocused(null);
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    private int listBottom() {
        return py + ph - (!searching() && (tab.equals("hud") || tab.equals("wipes")) ? 54 : 30);
    }

    /**
     * One line of small print at {@code y}, cut with an ellipsis to {@code maxPx} screen pixels; the tip to show is the full text while the
     * mouse is on a line that was cut, else {@code tip} as it was.
     */
    private String footLine(GuiGraphicsExtractor g, String text, int y, int maxPx, int mx, int my, String tip) {
        TextFit.Fitted f = TextFit.trim(text, maxPx, s -> StatPanel.width(font, s));
        StatPanel.text(g, font, f.text(), px + 10, y, StatPanel.MUTED, false);
        boolean over = mx >= px + 10 && mx < px + 10 + maxPx && my >= y - 1 && my < y + 9;
        return f.cut() && over ? text : tip;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        int v = bar.drag(e.y());
        if (v >= 0) {
            scroll = v;
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        bar.release();
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.max(0, Math.min(Math.max(0, rows.size() - 3), scroll + (sy > 0 ? -2 : 2)));
        return true;
    }

    /** {index of the row under the mouse, or -1}. */
    private int rowAt(double mx, double my) {
        if (mx < px + 6 || mx > px + pw - 6) return -1;
        return SettingsLayout.rowAt(rows, scroll, py + SettingsLayout.TOP, listBottom(), my, pw, font::width);
    }

    /** Tab under the mouse, or null. */
    private Category tabAt(double mx, double my) {
        if (my < py + 20 || my >= py + 34) return null;
        int i = SettingsLayout.tabIndexAt(mx, px + 10, titleWidths(), tabPad, tabGap);
        return i < 0 ? null : SettingsTable.categories().get(i);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int v = bar.press(e.x(), e.y());
            if (v >= 0) {
                scroll = v;
                return true;
            }
        }
        if (super.mouseClicked(e, doubleClick)) return true;
        if (searchBox != null && searchBox.isFocused()) {
            searchBox.setFocused(false); // a click outside the field leaves it
            setFocused(null);
        }
        Category t = tabAt(e.x(), e.y());
        if (t != null) {
            tab = t.id();
            query = "";
            scroll = 0;
            if (tab.equals("debug")) debug.measure();
            reloadSessions();
            reloadWipes();
            refilter();
            rebuildWidgets();
            return true;
        }
        int i = rowAt(e.x(), e.y());
        if (i < 0) return false;
        Row r = rows.get(i);
        boolean right = e.button() == InputConstants.MOUSE_BUTTON_RIGHT
                || e.button() == InputConstants.MOUSE_BUTTON_LEFT
                        && !painter.stepsUp(r, e.x(), px, pw)
                        && SettingsRowPainter.stepperValue(r) != null;
        switch (r.kind()) {
            case 0:
                SettingsTable.toggleFold(tab, r.key());
                refilter();
                return true;
            case 1:
            case 4:
                SettingsActions.toggle(r);
                return true;
            case 6:
                if (e.x() >= px + pw - 70
                        && !SettingsDebug.active(r.key())
                        && debug.deleteSession(r.key(), System.currentTimeMillis())) {
                    reloadSessions();
                    debug.measure();
                }
                return true;
            case 15:
                clickWipe(r.key(), e.x());
                return true;
            case 7:
            case 16:
                return true;
            case 12:
                SettingsActions.stepKeepDays(right, e.hasShiftDown());
                debug.measure();
                return true;
            case 21:
                SettingsActions.stepDebugRadius(right, e.hasShiftDown());
                return true;
            case 22:
                SettingsActions.stepDebugCap(right, e.hasShiftDown());
                return true;
            case 13:
                if (debug.pruneClick(System.currentTimeMillis())) debug.pruneNow(this::reloadSessions);
                return true;
            case 14:
                if (r.key().equals("clearChatHistory")) SettingsActions.clearChatHistory();
                else SettingsActions.resetTrinkets();
                return true;
            case 8:
                if (r.key().equals("mmNames")) SettingsActions.stepNames(right);
                else SettingsActions.stepCaves(right);
                return true;
            case 10:
                SettingsActions.stepElement(r.key(), right);
                return true;
            case 11:
                SettingsActions.stepOrb(r.key(), right, e.hasShiftDown());
                return true;
            case 9:
                SettingsActions.stepMinimap(r.key(), right);
                return true;
            case 5:
                SettingsActions.stepPlate(right);
                return true;
            case 17:
                SettingsActions.stepEventTier(right);
                return true;
            case 18:
                SettingsActions.stepCombatDetail();
                return true;
            case 19:
                if (e.x() >= px + pw - 64) SettingsActions.playProcSound(r.key());
                else SettingsActions.toggle(r);
                return true;
            case 20:
                SettingsActions.stepProcLine(r.key(), right);
                return true;
            case 23:
                SettingsActions.stepSoundFile(r.key(), right);
                return true;
            default:
                if (SettingsActions.toggleStatsRow(r)) rebuildWidgets();
                return true;
        }
    }

    /** A click on a wipe row: the right edge deletes, the zone before it archives or restores. */
    private void clickWipe(String id, double mx) {
        long now = System.currentTimeMillis();
        Runnable reload = () -> {
            reloadWipes();
            refilter();
        };
        if (mx >= px + pw - 62) wipes.delete(id, now, reload);
        else if (mx >= px + pw - 142) wipes.toggleArchive(id, now, reload);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        g.fill(px, py, px + pw, py + ph, BG);
        g.fill(px, py, px + 2, py + ph, ACCENT);
        g.text(
                font,
                Lang.get("drtcompanion.hudSettings.drtCompanionSettings2"),
                px + 10,
                py + 7,
                StatPanel.VALUE,
                true);
        // Tabs.
        int tx = px + 10;
        Category hoverTab = tabAt(mx, my);
        for (Category c : SettingsTable.categories()) {
            int w = font.width(c.title()) + tabPad;
            boolean sel = c.id().equals(tab), modOn = SettingsActions.masterOn(c);
            g.fill(tx, py + 20, tx + w, py + 34, sel ? Theme.ROW : c == hoverTab ? Theme.HOVER_STRONG : 0x40141923);
            if (sel) g.fill(tx, py + 32, tx + w, py + 34, ACCENT);
            g.fill(tx + 4, py + 25, tx + 7, py + 28, modOn ? ON : 0xFFF87171);
            g.text(font, c.title(), tx + tabPad - 6, py + 23, sel ? 0xFFFFFFFF : 0xFFA0A8B8, false);
            tx += w + tabGap;
        }
        int top = py + SettingsLayout.TOP;
        g.fill(px + 6, top - 2, px + pw - 6, listBottom(), PANE);
        int hover = rowAt(mx, my);
        int y = top, drawn = 0;
        bar.hide();
        for (int i = scroll; i < rows.size(); i++) {
            Row r = rows.get(i);
            int h = SettingsLayout.rowH(r, pw, font::width);
            if (y + h > listBottom()) break;
            drawn++;
            if (i == hover) g.fill(px + 6, y, px + pw - 6, y + h - 1, HOVER);
            Category own = searchTabOf.get(r);
            Category gate = SettingsTable.gateOf(own != null ? own : current(), r);
            painter.draw(g, r, px, pw, y, h, SettingsActions.masterOn(gate), tab);
            y += h;
        }
        bar.update(px + pw - ScrollBar.W - 1, top - 2, listBottom() - top + 2, rows.size(), Math.max(1, drawn), scroll);
        bar.draw(g, mx, my);
        String clippedTip = hover >= 0 && hover < rows.size() ? painter.clippedText(rows.get(hover)) : null;
        if (tab.equals("hud")) {
            String stats = Lang.get("drtcompanion.hudSettings.statsPanel");
            clippedTip = footLine(g, stats, py + ph - 43, pw - 20, mx, my, clippedTip);
        }
        // Footer, kept clear of the Done button.
        clippedTip = footLine(
                g,
                Lang.get("drtcompanion.hudSettings.nothingIsLostSwitches"),
                py + ph - 19,
                pw - 100,
                mx,
                my,
                clippedTip);
        if (clippedTip != null) g.setComponentTooltipForNextFrame(font, List.of(Component.literal(clippedTip)), mx, my);
        super.extractRenderState(g, mx, my, pt);
    }
}
