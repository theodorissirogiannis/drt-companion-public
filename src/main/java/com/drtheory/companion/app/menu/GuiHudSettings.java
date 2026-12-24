package com.drtheory.companion.app.menu;

import com.drtheory.companion.api.v0.Issue;
import com.drtheory.companion.app.SafetyControl;
import com.drtheory.companion.app.host.ModuleState;
import com.drtheory.companion.app.host.ModuleStates;
import com.drtheory.companion.app.host.UiHosts;
import com.drtheory.companion.app.menu.SettingsTable.Category;
import com.drtheory.companion.app.menu.SettingsTable.Row;
import com.drtheory.companion.core.config.ModuleSwitches;
import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.TextFit;
import com.drtheory.companion.core.theme.ThemeDef;
import com.drtheory.companion.platform.debug.DebugDisk;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.ModText;
import com.drtheory.companion.ui.ScaledText;
import com.drtheory.companion.ui.ScrollBar;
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
 * DRT → Settings. A scrolling list of tabs down the left (Modules first, where every module is switched; then one tab per
 * module that has settings, Wipes and Diagnostics last; add a {@link Category} to extend it), and the open tab's options at
 * the right in folding groups: a name and a one-line description each. A module that is off has no tab. Only what is shown or
 * recorded changes; nothing is lost.
 */
public class GuiHudSettings extends Screen implements com.drtheory.companion.ui.MenuPage {

    private static String tab = "modules";

    private final Screen parent;
    private final List<Row> rows = new ArrayList<>();
    private final ScrollBar bar = new ScrollBar(), tabBar = new ScrollBar();
    private int scroll = 0, px, py, pw, ph, sessionTick = 0, wx, ww, colW, tabScroll = 0;
    private final SettingsDebug debug = new SettingsDebug();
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

    /** The settings screen opened on the category {@code id} (as the last one used, when the id is unknown). */
    public static GuiHudSettings onTab(Screen parent, String id) {
        tab = id;
        return new GuiHudSettings(parent);
    }

    public GuiHudSettings(Screen parent) {
        super(Component.literal(Lang.get("drtcompanion.hudSettings.drtCompanionSettings")));
        this.parent = com.drtheory.companion.ui.MenuPage.resolve(parent);
        SettingsTable.categories();
        wipes.reload(tab);
        reloadSessions();
        refilter();
        DebugDisk.measure();
    }

    /** Re-read {@code wipes.json} (only while the Wipes tab shows it) and rebuild the rows. */
    private void reloadWipes() {
        if (wipes.reload(tab)) refilter();
    }

    /** Re-read the session folders (only while the Debug tab shows them) and rebuild the rows. */
    private void reloadSessions() {
        if (debug.reload(tab)) refilter();
    }

    /** The fix button {@code k} of the issue row {@code r} was clicked: its action runs on the game thread (a failing fix is logged, not thrown). */
    private static void runFix(Row r, int k) {
        Issue is = k < 0 ? null : ModuleStates.health().get(Id.parse(r.key()));
        if (is == null || k >= is.fixes().size()) return;
        try {
            is.fixes().get(k).action().run();
        } catch (RuntimeException | LinkageError x) {
            Failures.skipped("health fix " + r.key(), x);
        }
    }

    private long healthStamp = SettingsTable.diagnosticsStamp();

    @Override
    public void tick() {
        super.tick();
        long stamp = SettingsTable.diagnosticsStamp();
        if (stamp != healthStamp) {
            healthStamp = stamp;
            if (tab.equals("diagnostics") && !searching())
                refilter(); // an issue opened or closed while the tab is open
        }
        if (++sessionTick % 20 == 0) {
            reloadSessions();
            reloadWipes();
        }
    }

    /** The open tab as the player sees it: the Modules tab when the open one is hidden (its module is off). */
    private Category current() {
        return SettingsTable.shown(SettingsTable.shownCategory(tab));
    }

    private boolean searching() {
        return SettingsSearch.active(query);
    }

    private void refilter() {
        if (!SettingsTable.tabShown(SettingsTable.category(tab))) tab = "modules";
        rows.clear();
        if (searching()) {
            SettingsSearch.Result found = SettingsSearch.search(SettingsTable.shownCategories(), query);
            rows.addAll(found.rows());
            searchTabOf = found.tabOf();
        } else {
            searchTabOf = Map.of();
            rows.addAll(SettingsLayout.visibleRows(
                    tab, current(), g -> SettingsTable.folded(tab, g), debug.sessions(), wipes.wipes()));
        }
        scroll = SettingsLayout.clampScroll(scroll, rows.size());
    }

    private List<Category> tabs() {
        return SettingsLayout.tabOrder(SettingsTable.visibleCategories());
    }

    private int[] titleWidths() {
        List<Category> cats = tabs();
        int[] w = new int[cats.size()];
        for (int i = 0; i < w.length; i++) w[i] = font.width(cats.get(i).title());
        return w;
    }

    @Override
    protected void init() {
        painter = new SettingsRowPainter(font, debug, wipes);
        colW = SettingsLayout.tabColumnW(titleWidths());
        ww = Math.min(width - 20, 380 + colW);
        pw = ww - colW; // the rows' panel, right of the tab column; px is its left edge
        ph = Math.min(height - 20, 380);
        wx = (width - ww) / 2;
        px = wx + colW;
        py = (height - ph) / 2;
        tabScroll = SettingsLayout.clampTabScroll(tabScroll, tabs().size(), tabViewH());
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
        if (SettingsActions.editKey(e.key())) return true;
        // like the mod's other text fields: Escape first leaves the field, the next one closes the screen
        if (e.key() == InputConstants.KEY_ESCAPE && searchBox != null && searchBox.isFocused()) {
            searchBox.setFocused(false);
            setFocused(null);
            return true;
        }
        if (e.key() == InputConstants.KEY_ESCAPE) {
            // Escape closes the menu to where it was opened from
            SettingsActions.commitEdit();
            onClose();
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharacterEvent e) {
        return SettingsActions.typed(e.codepoint()) || super.charTyped(e);
    }

    @Override
    public void removed() {
        SettingsActions.commitEdit();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public Screen origin() {
        return parent;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    /** Opens the bound host's layout editor from here (no host bound: nothing happens). */
    private void openLayoutEditor() {
        UiHosts h = ModuleStates.uiHosts();
        if (h != null) minecraft.gui.setScreen(h.layoutEditor(this));
    }

    private int listBottom() {
        return py + ph - (!searching() && tab.equals("wipes") ? 54 : 30);
    }

    /**
     * One line of small print at {@code y}, cut with an ellipsis to {@code maxPx} screen pixels; the tip to show is the full text while the
     * mouse is on a line that was cut, else {@code tip} as it was.
     */
    private String footLine(GuiGraphicsExtractor g, String text, int y, int maxPx, int mx, int my, String tip) {
        TextFit.Fitted f = TextFit.trim(text, maxPx, s -> ScaledText.width(font, s));
        ScaledText.text(g, font, f.text(), px + 10, y, CoreTokens.FAINT.argb(), false);
        boolean over = mx >= px + 10 && mx < px + 10 + maxPx && my >= y - 1 && my < y + 9;
        return f.cut() && over ? text : tip;
    }

    /** Whether the hue slider of the Theme tab is held (a drag moves it). */
    private boolean dragHue;

    /** Writes the accent of the slider's hue at {@code mx}. */
    private void setHue(double mx) {
        int hue = painter.themes().hueAt(mx);
        if (hue >= 0) ThemeTab.applyHue(hue);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (dragHue) {
            setHue(e.x());
            return true;
        }
        int v = bar.drag(e.y());
        if (v >= 0) {
            scroll = v;
            return true;
        }
        int t = tabBar.drag(e.y());
        if (t >= 0) {
            tabScroll = SettingsLayout.clampTabScroll(t, tabs().size(), tabViewH());
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        bar.release();
        tabBar.release();
        dragHue = false;
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx < px) {
            tabScroll = SettingsLayout.clampTabScroll(tabScroll + (sy > 0 ? -1 : 1), tabs().size(), tabViewH());
            return true;
        }
        scroll = Math.max(0, Math.min(Math.max(0, rows.size() - 3), scroll + (sy > 0 ? -2 : 2)));
        return true;
    }

    /** {index of the row under the mouse, or -1}. */
    private int rowAt(double mx, double my) {
        if (mx < px + 6 || mx > px + pw - 6) return -1;
        return SettingsLayout.rowAt(rows, scroll, py + SettingsLayout.TOP, listBottom(), my, pw, font::width);
    }

    /** The height of the tab column: from the tabs' top to the window's bottom edge. */
    private int tabViewH() {
        return ph - SettingsLayout.TAB_TOP - 6;
    }

    /** Tab under the mouse, or null. */
    private Category tabAt(double mx, double my) {
        List<Category> cats = tabs();
        int i = SettingsLayout.tabIndexAt(
                mx, my, wx + 4, py + SettingsLayout.TAB_TOP, colW - 8, tabViewH(), tabScroll, cats.size());
        return i < 0 ? null : cats.get(i);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        boolean handled = clicked(e, doubleClick);
        if (handled) refilter(); // a switch may have hidden a tab or a group
        return handled;
    }

    private boolean clicked(MouseButtonEvent e, boolean doubleClick) {
        SettingsActions.commitEdit(); // a click anywhere keeps what is typed in a text row
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int v = bar.press(e.x(), e.y());
            if (v >= 0) {
                scroll = v;
                return true;
            }
            int t = tabBar.press(e.x(), e.y());
            if (t >= 0) {
                tabScroll = SettingsLayout.clampTabScroll(t, tabs().size(), tabViewH());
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
            if (tab.equals("debug")) DebugDisk.measure();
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
                SettingsActions.toggle(r);
                return true;
            case 6:
                if (e.x() >= px + pw - 70
                        && !SettingsDebug.active(r.key())
                        && debug.deleteSession(r.key(), System.currentTimeMillis())) {
                    reloadSessions();
                    DebugDisk.measure();
                }
                return true;
            case 15:
                clickWipe(r.key(), e.x());
                return true;
            case 24:
                if (SettingsRowPainter.onReenable((int) e.x(), px, pw)
                        && ModuleStates.state(Id.parse(r.key())) == ModuleState.CRASHED) {
                    ModuleStates.reenable(Id.parse(r.key()));
                } else if (r.setting() != null) SettingsActions.toggle(r);
                else {
                    ModuleSwitches.set(
                            r.key(), !ModuleSwitches.enabled(r.key(), ModuleStates.defaultEnabled(Id.parse(r.key()))));
                    ModuleStates.switchesChanged();
                }
                return true;
            case SettingsTable.THEME_CARDS: {
                ThemeDef picked = painter.themes().cardAt(r, e.x(), e.y());
                if (picked != null) ThemeTab.apply(picked.id());
                return true;
            }
            case SettingsTable.THEME_HUE:
                dragHue = true;
                setHue(e.x());
                return true;
            case SettingsTable.THEME_PREVIEW:
                return true;
            case SettingsTable.MOVE_HUD:
                openLayoutEditor();
                return true;
            case SettingsTable.BUG_REPORT:
                minecraft.gui.setScreen(new GuiBugReport(this));
                return true;
            case SettingsTable.DIAG_ACTION:
                if (r.key().equals("safe")) SafetyControl.restartInSafeMode();
                else SafetyControl.startBisect();
                return true;
            case SettingsTable.VERBOSE:
                SafetyControl.setVerbose(r.key(), !SafetyControl.verbose(r.key()));
                return true;
            case SettingsTable.ISSUE:
                runFix(r, painter.fixAt(r, e.x()));
                return true;
            case 7:
            case 16:
                return true;
            case 10:
                SettingsActions.stepElement(r.key(), right);
                return true;
            case SettingsTable.STEPPER, SettingsTable.CHOICE, SettingsTable.CUSTOM, SettingsTable.ACTION:
                SettingsActions.clickEntry(r, !right, e.hasShiftDown());
                return true;
            case SettingsTable.TEXT, SettingsTable.COLOUR:
                SettingsActions.startEdit(r);
                return true;
            default:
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
        // Text rows take typed characters: text input stays on while the menu is open.
        com.drtheory.companion.ui.TextInput.sync(this, true);
        g.fill(wx, py, wx + ww, py + ph, CoreTokens.BG.argb());
        g.fill(wx, py, wx + 2, py + ph, CoreTokens.ACCENT.argb());
        ModText.text(
                g,
                font,
                Lang.get("drtcompanion.hudSettings.drtCompanionSettings2"),
                wx + 10,
                py + 7,
                CoreTokens.VALUE.argb(),
                true);
        // Tabs: a vertical list, scrolled by whole tabs.
        Category hoverTab = tabAt(mx, my);
        List<Category> cats = tabs();
        int shownTabs = Math.min(SettingsLayout.tabsVisible(tabViewH()), cats.size() - tabScroll);
        int tabTop = py + SettingsLayout.TAB_TOP, tabW = colW - 8 - ScrollBar.W - 1;
        for (int k = 0; k < shownTabs; k++) {
            Category c = cats.get(tabScroll + k);
            int ty = tabTop + k * SettingsLayout.TAB_H;
            boolean sel = c.id().equals(tab);
            g.fill(
                    wx + 4,
                    ty,
                    wx + 4 + tabW,
                    ty + SettingsLayout.TAB_H - 1,
                    sel
                            ? CoreTokens.ROW.argb()
                            : c == hoverTab ? CoreTokens.HOVER_STRONG.argb() : CoreTokens.TAB_IDLE.argb());
            if (sel) g.fill(wx + 4, ty, wx + 6, ty + SettingsLayout.TAB_H - 1, CoreTokens.ACCENT.argb());
            ModText.text(
                    g,
                    font,
                    TextFit.trim(c.title(), tabW - 12, font::width).text(),
                    wx + 10,
                    ty + 3,
                    sel ? CoreTokens.WHITE.argb() : CoreTokens.TAB_TEXT.argb(),
                    false);
        }
        tabBar.hide();
        tabBar.update(wx + colW - ScrollBar.W - 1, tabTop, tabViewH(), cats.size(), Math.max(1, shownTabs), tabScroll);
        tabBar.draw(g, mx, my);
        int top = py + SettingsLayout.TOP;
        g.fill(px + 6, top - 2, px + pw - 6, listBottom(), CoreTokens.PANE.argb());
        int hover = rowAt(mx, my);
        painter.themes().mouse(mx, my);
        int y = top, drawn = 0;
        bar.hide();
        for (int i = scroll; i < rows.size(); i++) {
            Row r = rows.get(i);
            int h = SettingsLayout.rowH(r, pw, font::width);
            if (y + h > listBottom()) break;
            drawn++;
            if (i == hover) g.fill(px + 6, y, px + pw - 6, y + h - 1, CoreTokens.HOVER.argb());
            painter.draw(g, r, px, pw, y, h, tab);
            y += h;
        }
        bar.update(px + pw - ScrollBar.W - 1, top - 2, listBottom() - top + 2, rows.size(), Math.max(1, drawn), scroll);
        bar.draw(g, mx, my);
        String clippedTip = hover >= 0 && hover < rows.size() ? painter.clippedText(rows.get(hover)) : null;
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
