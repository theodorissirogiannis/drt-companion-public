package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.Stamp;
import com.drtheory.companion.core.wipe.ArchiveView;
import com.drtheory.companion.core.wipe.Kind;
import com.drtheory.companion.core.wipe.StatsScope;
import com.drtheory.companion.core.wipe.WipeRows;
import com.drtheory.companion.feature.hud.StatPanel;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.CleanUpScreen;
import com.drtheory.companion.ui.Dropdown;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.IntField;
import com.drtheory.companion.ui.ListDetailScreen;
import com.drtheory.companion.ui.MainTabs;
import com.drtheory.companion.ui.MenuButtons;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * DRT window -> Shops tab: every item seen in a player shop (see {@link ShopLog}). A name search and category / tier / rarity / shop filters
 * on top, the items last seen first on the left (icon with tooltip, name, shop, price, first / last seen) and the selected
 * item's price history on the right; Delete drops an item from the log; Ignore hides it, stops it being recorded and drops its prices from every stat (Show ignored lists only those, greyed, with Unignore).
 */
public class GuiShops extends ListDetailScreen {

    private static final int HEADER_Y = 26, FILTER_H = 18, ROWS_OF_FILTERS = 2;
    private static final List<String> RARITIES = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC");

    /** Gem amounts are always green. */
    private static final String GEM = "§a";

    private static ShopFilter filter = ShopFilter.NONE;

    /** The Seen period the Shops tab is set to (the price help beside DR's Price dialog counts the same time). */
    static ShopPeriod period() {
        return filter.period();
    }

    /** One list row's entry with the history it was read from (the live one, or its archived wipe's). */
    private record Item(ShopHistory.Entry entry, ShopHistory history) {}

    /** The selected row: an item by key (in the archived wipe {@code selectedWipe}, null = live) or the group row of that wipe. */
    private String selectedKey, selectedWipe;

    private boolean selectedGroup;
    private ShopHistory history;
    private WipeRows<Item> view = new WipeRows<>(List.of(), List.of(), w -> List.of());
    /** The wipes whose group is open, kept while the filters rebuild the list. */
    private final Set<String> opened = new HashSet<>();
    /** Archived histories read so far, and the all-wipes history for the statistics (both dropped when the screen loads). */
    private final Map<String, ShopHistory> archives = new HashMap<>();

    private ShopHistory combined;
    private EditBox search;
    private Dropdown ddCat, ddTier, ddRarity, ddOwner, ddKind, ddSeen;
    private Button btnIgnore, btnShowIgnored, btnMark, btnTrades, btnTradeKind;
    private final Button[] btnMarks = new Button[ShopMark.values().length];
    private EditBox minLevel, maxLevel;
    /** Whether the mark buttons are narrow (a letter each) because the window is. */
    private boolean shortMarks;
    /** The kind drop-down's ids, parallel to its options (index 0 = any). */
    private List<String> kindIds = List.of();
    /** The Trades view: the purchases and sales instead of the items, with the list filtered by the search and the Seen period. */
    private boolean tradesView;

    private int tradeShow; // 0 all, 1 bought, 2 sold
    private int tradeSel;
    private List<ShopTrade> allTrades = List.of(), trades = List.of();

    @Override
    protected void init() {
        layoutFrame(640);
        history = ShopLog.history(); // null while the log is still being read
        archives.clear();
        combined = null;
        MenuButtons.addModule(this, px, py, pw, this::addRenderableWidget);
        int fy = py + HEADER_Y + 2, x = px + 8;
        search = addRenderableWidget(
                new EditBox(font, x, fy, 130, 14, Component.literal(Lang.get("drtcompanion.shopsScreen.search"))));
        search.setHint(Component.literal(Lang.get("drtcompanion.shopsScreen.searchName")));
        search.setMaxLength(40);
        search.setValue(filter.query());
        search.setResponder(t -> {
            filter = filter.withQuery(t);
            refresh();
        });
        x += 136;
        int toggleW = 78;
        int bw = Math.max(50, (px + pw - 8 - x - 12 - toggleW - 4) / 4);
        ddCat = new Dropdown(Lang.get("drtcompanion.shopsScreen.type"), i -> {
            filter = filter.withCategory(i == 0 ? null : ShopCategory.values()[i - 1].name());
            refresh();
        });
        ddTier = new Dropdown(Lang.get("drtcompanion.shopsScreen.tier"), i -> {
            filter = filter.withTier(i);
            refresh();
        });
        ddRarity = new Dropdown(Lang.get("drtcompanion.shopsScreen.rarity"), i -> {
            filter = filter.withRarity(i == 0 ? null : RARITIES.get(i - 1));
            refresh();
        });
        ddOwner = new Dropdown(Lang.get("drtcompanion.shopsScreen.shop"), i -> {
            filter = filter.withOwner(i == 0 ? null : ddOwner.model().options().get(i));
            refresh();
        });
        Dropdown[] firstRow = {ddCat, ddTier, ddRarity, ddOwner};
        for (int i = 0; i < firstRow.length; i++) firstRow[i].place(x + i * (bw + 4), fy - 1, bw);
        btnShowIgnored = addRenderableWidget(Button.builder(Component.empty(), b -> {
                    filter = filter.withShowIgnored(!filter.showIgnored());
                    refresh();
                })
                .bounds(x + 4 * (bw + 4), fy - 1, toggleW, 16)
                .build());
        initSecondRow(fy + FILTER_H);
        int by = py + ph - 24;
        addScopeButton(px + 8, by + 2, 120);
        addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.shopsScreen.cleanUp")), b -> cleanUp())
                        .bounds(px + 132, by, 70, 18)
                        .build());
        btnDelete = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.shopsScreen.delete")), b -> delete())
                        .bounds(px + pw - 8 - 70 * 2 - 4, by, 70, 18)
                        .build());
        btnIgnore = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.shopsScreen.ignore")), b -> toggleIgnore())
                        .bounds(px + pw - 8 - 70 * 3 - 8, by, 70, 18)
                        .build());
        btnMark = addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.shopsScreen.markShop")), b -> toggleMark())
                        .bounds(px + pw - 8 - 70 * 4 - 12, by, 70, 18)
                        .build());
        addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.shopsScreen.close")), b -> onClose())
                        .bounds(px + pw - 8 - 70, by, 70, 18)
                        .build());
        refresh();
    }

    /** Opens the shared clean-up window; the history is read again when it closes. */
    private void cleanUp() {
        minecraft.gui.setScreen(new CleanUpScreen(this, new ShopCleanUp()));
    }

    /** The second filter row: kind, Seen period, level range, the marks, and the Trades view. */
    private void initSecondRow(int fy) {
        int[] names = new int[ShopMark.values().length];
        for (ShopMark m : ShopMark.values()) names[m.ordinal()] = font.width(m.label);
        FilterRowLayout lay = FilterRowLayout.plan(
                pw - 16,
                Math.max(
                        font.width(Lang.get("drtcompanion.shopsScreen.lvMin")),
                        font.width(Lang.get("drtcompanion.shopsScreen.lvMax"))),
                names);
        shortMarks = lay.shortMarks();
        int x = px + 8, ddW = lay.ddW();
        ddKind = new Dropdown(Lang.get("drtcompanion.shopsScreen.kind"), i -> {
            filter = filter.withKind(i <= 0 || i > kindIds.size() ? null : kindIds.get(i - 1));
            refresh();
        });
        ddSeen = new Dropdown(Lang.get("drtcompanion.shopsScreen.seen"), i -> {
            filter = filter.withPeriod(ShopPeriod.values()[i]);
            refresh();
        });
        ddKind.place(x, fy - 1, ddW);
        ddSeen.place(x + ddW + FilterRowLayout.GAP, fy - 1, ddW);
        x += 2 * ddW + FilterRowLayout.GAP + FilterRowLayout.SECTION_GAP;
        int tradeKindX = x;
        minLevel = levelBox(x, fy, lay.levelW(), Lang.get("drtcompanion.shopsScreen.minLevel"), true);
        maxLevel =
                levelBox(x + lay.levelW() + 2, fy, lay.levelW(), Lang.get("drtcompanion.shopsScreen.maxLevel"), false);
        x += 2 * lay.levelW() + FilterRowLayout.GAP + FilterRowLayout.SECTION_GAP;
        for (ShopMark m : ShopMark.values()) {
            btnMarks[m.ordinal()] = addRenderableWidget(Button.builder(Component.empty(), b -> {
                        filter = filter.toggled(m);
                        refresh();
                    })
                    .bounds(x, fy - 1, lay.markW()[m.ordinal()], 16)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(m.label)))
                    .build());
            x += lay.markW()[m.ordinal()] + FilterRowLayout.MARK_GAP;
        }
        btnTrades = addRenderableWidget(Button.builder(Component.empty(), b -> toggleTrades())
                .bounds(px + pw - 8 - FilterRowLayout.TRADES_W, fy - 1, FilterRowLayout.TRADES_W, 16)
                .build());
        btnTradeKind = addRenderableWidget(Button.builder(Component.empty(), b -> {
                    tradeShow = (tradeShow + 1) % 3;
                    refresh();
                })
                .bounds(tradeKindX, fy - 1, 80, 16)
                .build());
    }

    private EditBox levelBox(int x, int y, int w, String hint, boolean min) {
        EditBox b = addRenderableWidget(new EditBox(font, x, y, w, 14, Component.literal(hint)));
        b.setHint(Component.literal(
                min ? Lang.get("drtcompanion.shopsScreen.lvMin") : Lang.get("drtcompanion.shopsScreen.lvMax")));
        b.setMaxLength(3);
        int v = min ? filter.minLevel() : filter.maxLevel();
        b.setValue(v > 0 ? String.valueOf(v) : "");
        b.setResponder(t -> {
            int n = IntField.parse(t, 999);
            filter = min ? filter.withLevels(n, filter.maxLevel()) : filter.withLevels(filter.minLevel(), n);
            refresh();
        });
        return b;
    }

    private Dropdown[] drops() {
        return tradesView ? new Dropdown[] {ddSeen} : new Dropdown[] {ddCat, ddTier, ddRarity, ddOwner, ddKind, ddSeen};
    }

    private Dropdown openDrop() {
        for (Dropdown d : drops()) if (d.isOpen()) return d;
        return null;
    }

    private static List<String> labels(String all, List<String> rest) {
        List<String> l = new ArrayList<>();
        l.add(all);
        l.addAll(rest);
        return l;
    }

    private void refresh() {
        if (history == null) history = ShopLog.history();
        buildView();
        list.clampListScroll(view.size(), visibleItems());
        if (indexOfSelected() < 0) {
            WipeRows.Row<Item> first = view.size() == 0 ? null : view.rows().get(0);
            remember(first);
            list.detailScroll(0);
        }
        List<String> cats = new ArrayList<>();
        for (ShopCategory c : ShopCategory.values()) cats.add(c.label);
        ShopCategory cur = ShopCategory.byName(filter.category());
        ddCat.model().set(labels(Lang.get("drtcompanion.shopsScreen.all"), cats), cur == null ? 0 : cur.ordinal() + 1);
        ddTier.model()
                .set(List.of(Lang.get("drtcompanion.shopsScreen.all"), "T1", "T2", "T3", "T4", "T5"), filter.tier());
        List<String> rars = new ArrayList<>();
        for (String r : RARITIES) rars.add(cap(r));
        ddRarity.model()
                .set(
                        labels(Lang.get("drtcompanion.shopsScreen.all"), rars),
                        filter.rarity() == null
                                ? 0
                                : RARITIES.indexOf(filter.rarity().toUpperCase(Locale.ROOT)) + 1);
        List<String> owners =
                labels(Lang.get("drtcompanion.shopsScreen.all"), history == null ? List.of() : history.owners());
        ddOwner.model().set(owners, filter.owner() == null ? 0 : Math.max(0, owners.indexOf(filter.owner())));
        refreshKinds();
        List<String> seen = new ArrayList<>();
        for (ShopPeriod p : ShopPeriod.values()) seen.add(p.label);
        ddSeen.model().set(seen, filter.period().ordinal());
        if (tradesView) buildTrades();
        updateButtons();
    }

    /** The Kind drop-down: the gear kinds for gear and elite drops, the kinds of the chosen type for the others, nothing before a type is chosen. */
    private void refreshKinds() {
        ShopCategory c = ShopCategory.byName(filter.category());
        List<ShopCatalog.Option> opts = c == null
                ? List.of()
                : ShopKinds.hasGearKind(c)
                        ? ShopKinds.GEAR
                        : ShopCatalog.group(c) == null
                                ? List.of()
                                : ShopCatalog.group(c).subtypes();
        List<String> ids = new ArrayList<>(), labels = new ArrayList<>();
        labels.add(Lang.get("drtcompanion.shopsScreen.all"));
        for (ShopCatalog.Option o : opts) {
            ids.add(o.id());
            labels.add(o.label());
        }
        kindIds = ids;
        int sel = filter.kind() == null ? 0 : ids.indexOf(filter.kind()) + 1;
        ddKind.model().set(labels, Math.max(0, sel));
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : s.charAt(0) + s.substring(1).toLowerCase(Locale.ROOT);
    }

    /** The live items matching the filters, then a group row per archived wipe (its matching items under it when open). */
    private void buildView() {
        File dir = Session.baseDir();
        ShopHistory live = history;
        List<Item> items = new ArrayList<>();
        long now = System.currentTimeMillis();
        if (live != null) for (ShopHistory.Entry e : live.list(filter, now)) items.add(new Item(e, live));
        view = new WipeRows<>(items, ArchiveView.groups(dir, Kind.SHOPS), w -> {
            ShopHistory a = archives.computeIfAbsent(w.id(), id -> {
                ShopHistory h = ShopLog.loadArchived(dir, id);
                if (live != null) h.setIgnored(live.ignored());
                return h;
            });
            List<Item> out = new ArrayList<>();
            for (ShopHistory.Entry e : a.list(filter, now)) out.add(new Item(e, a));
            return out;
        });
        for (String id : opened) if (!view.isOpen(id)) view.toggle(id);
    }

    private boolean isSelected(WipeRows.Row<Item> r) {
        String wipe = r.wipe() == null ? null : r.wipe().id();
        if (r.isGroup()) return selectedGroup && wipe.equals(selectedWipe);
        return !selectedGroup && r.item().entry().key.equals(selectedKey) && Objects.equals(wipe, selectedWipe);
    }

    private void remember(WipeRows.Row<Item> r) {
        selectedGroup = r != null && r.isGroup();
        selectedKey = r == null || r.isGroup() ? null : r.item().entry().key;
        selectedWipe = r == null || r.wipe() == null ? null : r.wipe().id();
    }

    /** The selected row, or null. */
    private WipeRows.Row<Item> selectedRow() {
        for (WipeRows.Row<Item> r : view.rows()) if (isSelected(r)) return r;
        return null;
    }

    /** The selected live item's entry, null on a group row or an archived item (read-only). */
    private ShopHistory.Entry selected() {
        WipeRows.Row<Item> r = selectedRow();
        return r == null || r.isGroup() || r.archived() ? null : r.item().entry();
    }

    /** The history the selected item's statistics are read from: all wipes' with "All wipes", else the one it came from. */
    private ShopHistory statsHistory(Item it) {
        if (!StatsScope.allWipes() || history == null) return it.history();
        if (combined == null) combined = ShopLog.loadAll(Session.baseDir(), history);
        return combined;
    }

    private ShopHistory.Entry statsEntry(Item it) {
        ShopHistory.Entry e = statsHistory(it).entries().get(it.entry().key);
        return e != null ? e : it.entry();
    }

    @Override
    protected void reloadForWipes() {
        rebuildWidgets();
    }

    @Override
    protected void updateButtons() {
        btnDelete.active = selected() != null;
        btnIgnore.active = selected() != null && history != null;
        btnIgnore.setMessage(Component.literal(
                selected() != null && history != null && history.isIgnored(selectedKey)
                        ? Lang.get("drtcompanion.shopsScreen.unignore")
                        : Lang.get("drtcompanion.shopsScreen.ignore")));
        btnShowIgnored.setMessage(Component.literal(
                filter.showIgnored()
                        ? Lang.get("drtcompanion.shopsScreen.showIgnored")
                        : Lang.get("drtcompanion.shopsScreen.showIgnored2")));
        btnDelete.setMessage(Component.literal(
                armedFor(selectedKey)
                        ? Lang.get("drtcompanion.shopsScreen.confirm")
                        : Lang.get("drtcompanion.shopsScreen.delete")));
        updateMarkButton();
        boolean tr = tradesView;
        btnDelete.active &= !tr;
        btnIgnore.active &= !tr;
        btnShowIgnored.visible = !tr;
        minLevel.visible = maxLevel.visible = !tr;
        for (Button b : btnMarks) b.visible = !tr;
        btnTradeKind.visible = tr;
        btnTradeKind.setMessage(Component.literal(
                switch (tradeShow) {
                    case 1 -> Lang.get("drtcompanion.shopsScreen.showBought");
                    case 2 -> Lang.get("drtcompanion.shopsScreen.showSold");
                    default -> Lang.get("drtcompanion.shopsScreen.showAll");
                }));
        btnTrades.setMessage(Component.literal(
                tr ? Lang.get("drtcompanion.shopsScreen.trades") : Lang.get("drtcompanion.shopsScreen.trades2")));
        for (ShopMark m : ShopMark.values())
            btnMarks[m.ordinal()].setMessage(Component.literal(
                    shortMarks
                            ? (filter.marks().contains(m) ? "§a" : m.colour()) + m.badge
                            : (filter.marks().contains(m) ? "§a" : "") + m.label));
    }

    /** "Mark shop" is for the selected item's shop when its place is known; "Unmark shop" while it is marked. */
    private void updateMarkButton() {
        ShopHistory.Entry e = selected();
        ShopPlace p = e == null || tradesView ? null : ShopPlaceStore.latest(e.last.owner());
        btnMark.active = p != null;
        boolean marked = p != null && ShopMarkerStore.isMarked(p.owner(), p.world());
        btnMark.setMessage(Component.literal(
                marked
                        ? Lang.get("drtcompanion.shopsScreen.unmarkShop")
                        : Lang.get("drtcompanion.shopsScreen.markShop")));
        btnMark.setTooltip(
                p == null && e != null && !tradesView
                        ? net.minecraft.client.gui.components.Tooltip.create(
                                Component.literal(Lang.get("drtcompanion.shopsScreen.openThisShopOnce")))
                        : null);
    }

    /** Marks the selected item's shop (a floating frame and a waypoint at its chest until you open it), or takes the mark off. */
    private void toggleMark() {
        ShopHistory.Entry e = selected();
        ShopPlace p = e == null ? null : ShopPlaceStore.latest(e.last.owner());
        if (p == null) return;
        if (ShopMarkerStore.isMarked(p.owner(), p.world())) ShopMarkerStore.unmark(p.owner(), p.world());
        else ShopMarkerStore.mark(p, System.currentTimeMillis());
        updateButtons();
    }

    private void toggleTrades() {
        tradesView = !tradesView;
        if (tradesView) {
            allTrades = ShopTrades.load();
            tradeSel = 0;
            list.detailScroll(0);
        }
        for (Dropdown d : drops()) d.close();
        refresh();
    }

    /** The trades matching the search, the Seen period and the Bought / Sold switch, newest first. */
    private void buildTrades() {
        long since = filter.period().since(System.currentTimeMillis());
        String q = filter.query() == null ? "" : filter.query().strip().toLowerCase(Locale.ROOT);
        List<ShopTrade> out = new ArrayList<>();
        for (int i = allTrades.size() - 1; i >= 0; i--) {
            ShopTrade t = allTrades.get(i);
            if (t.t() < since || (tradeShow == 1 && t.sale()) || (tradeShow == 2 && !t.sale())) continue;
            if (!q.isEmpty() && !t.item().toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(t);
        }
        trades = out;
        tradeSel = Math.max(0, Math.min(tradeSel, trades.size() - 1));
        list.clampListScroll(trades.size(), visibleItems());
    }

    /** Ignore hides the entry and stops future scans recording it (existing rows stay); Unignore undoes that. */
    private void toggleIgnore() {
        ShopHistory.Entry e = selected();
        if (e == null || history == null) return;
        ShopLog.ignore(e.key, !history.isIgnored(e.key));
        refresh();
    }

    private void delete() {
        ShopHistory.Entry e = selected();
        if (e == null) return;
        if (!confirm(e.key)) return;
        ShopLog.delete(e.key);
        selectedKey = null;
        refresh();
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        Dropdown open = openDrop();
        if (open != null && e.key() == InputConstants.KEY_ESCAPE) { // Esc closes the list only, not the menu
            open.close();
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    protected boolean navKeys() {
        return !search.isFocused() && !minLevel.isFocused() && !maxLevel.isFocused();
    }

    @Override
    protected int itemCount() {
        return tradesView ? trades.size() : view.size();
    }

    @Override
    protected int selectedIndex() {
        return tradesView ? (trades.isEmpty() ? -1 : tradeSel) : indexOfSelected();
    }

    @Override
    protected void onSelect(int i, boolean fromKey) {
        select(i);
    }

    private int indexOfSelected() {
        for (int i = 0; i < view.size(); i++) if (isSelected(view.rows().get(i))) return i;
        return -1;
    }

    private void select(int i) {
        if (tradesView) {
            tradeSel = i;
            list.detailScroll(0);
            list.reveal(i, visibleItems());
            return;
        }
        WipeRows.Row<Item> r = view.rows().get(i);
        remember(r);
        if (r.isGroup()) {
            String id = r.wipe().id();
            if (!opened.remove(id)) opened.add(id);
            view.toggle(id);
        }
        list.detailScroll(0);
        list.reveal(i, visibleItems());
        updateButtons();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        Dropdown open = openDrop();
        if (open != null) { // an open list takes every click: a row picks, anything else closes it
            if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) open.click(e.x(), e.y());
            else open.close();
            return true;
        }
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT)
            for (Dropdown d : drops()) if (d.click(e.x(), e.y())) return true;
        if (super.mouseClicked(e, doubleClick)) return true;
        if (MainTabs.click(minecraft, font, px, py, pw, e.x(), e.y(), "shops")) return true;
        int i = listIndexAt(e.x(), e.y());
        if (i >= 0) {
            select(i);
            return true;
        }
        return false;
    }

    @Override
    protected int top() {
        return py + HEADER_Y + ROWS_OF_FILTERS * FILTER_H + 6;
    }

    @Override
    protected int leftW() {
        return Math.max(240, pw * 11 / 20);
    }

    @Override
    protected int listHitBottom() {
        return bottom();
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int dir = sy > 0 ? -1 : 1;
        for (Dropdown d : drops()) if (d.scroll(mx, my, sy)) return true;
        if (mx < px + leftW()) scrollList(dir);
        else list.scrollDetail(dir * 20, Integer.MAX_VALUE);
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        drawFrame(g);
        MainTabs.draw(g, font, px, py, pw, "shops", mx, my);
        expireArmed();
        int top = top(), bottom = bottom(), leftW = leftW();
        fillPanes(g, top, bottom);
        ItemStack tip = ItemStack.EMPTY;
        if (history == null && ShopLog.history() != null) { // the background read finished
            history = ShopLog.history();
            refresh();
        }
        if (tradesView) {
            drawTrades(g, top, bottom, leftW, mx, my);
        } else if (history == null) {
            StatPanel.text(
                    g, font, Lang.get("drtcompanion.shopsScreen.loading"), px + 12, top + 6, StatPanel.MUTED, false);
        } else if (history.entries().isEmpty() && view.size() == 0) {
            StatPanel.text(
                    g,
                    font,
                    Lang.get("drtcompanion.shopsScreen.openAPlayerShop"),
                    px + 12,
                    top + 6,
                    StatPanel.MUTED,
                    false);
        } else if (view.size() == 0) {
            StatPanel.text(
                    g,
                    font,
                    Lang.get("drtcompanion.shopsScreen.nothingMatchesTheFilters"),
                    px + 12,
                    top + 6,
                    StatPanel.MUTED,
                    false);
        } else {
            tip = drawList(g, mx, my, top, leftW);
            drawListBar(g, mx, my);
            drawDetail(g, mx, my, top, bottom, leftW);
        }
        drawBusy(g, px + 208, py + ph - 19);
        super.extractRenderState(g, mx, my, pt);
        Dropdown open = openDrop();
        for (Dropdown d : drops()) d.drawHead(g, font, mx, my, d.model().selected() != 0);
        for (Dropdown d : drops()) d.drawList(g, font, mx, my);
        if (!tip.isEmpty() && (open == null || !open.overList(mx, my))) g.setTooltipForNextFrame(font, tip, mx, my);
    }

    /** The Trades view: the purchases and sales on the left, the totals and the selected trade on the right. */
    private void drawTrades(GuiGraphicsExtractor g, int top, int bottom, int leftW, int mx, int my) {
        if (trades.isEmpty()) {
            StatPanel.text(
                    g,
                    font,
                    allTrades.isEmpty()
                            ? Lang.get("drtcompanion.shopsScreen.nothingTradedYetPurchases")
                            : Lang.get("drtcompanion.shopsScreen.noTradeMatchesThe"),
                    px + 12,
                    top + 6,
                    StatPanel.MUTED,
                    false);
            return;
        }
        ItemStack tip = ItemStack.EMPTY;
        int hover = listIndexAt(mx, my);
        for (int row = 0; row < visibleItems() && row + list.listScroll() < trades.size(); row++) {
            int i = row + list.listScroll();
            ShopTrade t = trades.get(i);
            int y = top + row * ITEM_H;
            rowBackground(g, y, i == tradeSel, i == hover);
            ItemStack st = t.snbt() == null ? ItemStack.EMPTY : ItemSnbt.decode(t.snbt());
            if (!st.isEmpty()) {
                g.pose().pushMatrix();
                g.pose().translate(px + 9, y + 4);
                g.pose().scale(0.95F, 0.95F);
                g.item(st, 0, 0);
                g.pose().popMatrix();
                if (mx >= px + 8 && mx < px + 25 && my >= y + 3 && my < y + 20 && tip.isEmpty()) tip = st;
            } else {
                g.text(font, t.sale() ? "§6▲" : "§a▼", px + 13, y + 8, StatPanel.VALUE, true);
            }
            String price = String.format("%,d", t.price()) + "g";
            int pwid = font.width(price);
            g.text(
                    font,
                    FitText.cut(
                            font,
                            (t.sale()
                                            ? Lang.get("drtcompanion.shopsScreen.sold")
                                            : Lang.get("drtcompanion.shopsScreen.bought"))
                                    + "§f" + t.count() + "× " + t.item(),
                            leftW - 36 - pwid - 20),
                    px + 30,
                    y + 3,
                    StatPanel.VALUE,
                    true);
            g.text(font, GEM + price, px + leftW - 12 - pwid, y + 3, StatPanel.VALUE, true);
            StatPanel.text(
                    g,
                    font,
                    FitText.cut(font, "§7" + peerText(t) + "  " + Stamp.dateTime(t.t()), leftW - 36 - 20),
                    px + 30,
                    y + 14,
                    StatPanel.LABEL,
                    false);
        }
        drawListBar(g, mx, my);
        drawTradeDetail(g, top, leftW);
        if (!tip.isEmpty()) g.setTooltipForNextFrame(font, tip, mx, my);
    }

    private static String peerText(ShopTrade t) {
        if (t.sale()) return "to " + (t.peer() == null ? "?" : t.peer());
        String shop = t.shop() == null || t.shop().isEmpty() ? "" : " (" + t.shop() + ")";
        return Lang.get("drtcompanion.shopsScreen.from") + (t.peer() == null ? "?" : t.peer()) + shop;
    }

    private void drawTradeDetail(GuiGraphicsExtractor g, int top, int leftW) {
        int rx = px + leftW + 10, rw = pw - leftW - 22, vx = rx + 62, ry = top + 4;
        long bought = 0, sold = 0;
        int nb = 0, ns = 0;
        for (ShopTrade t : trades) {
            if (t.sale()) {
                sold += t.price();
                ns++;
            } else {
                bought += t.price();
                nb++;
            }
        }
        StatPanel.text(g, font, Lang.get("drtcompanion.shopsScreen.tradesShown"), rx, ry, StatPanel.LABEL, false);
        ry += 10;
        ry = row(
                g,
                rx,
                vx,
                rw,
                ry,
                Lang.get("drtcompanion.shopsScreen.bought2"),
                "§f" + nb + "  " + GEM + String.format("%,d", bought) + "g");
        ry = row(
                g,
                rx,
                vx,
                rw,
                ry,
                Lang.get("drtcompanion.shopsScreen.sold2"),
                "§f" + ns + "  " + GEM + String.format("%,d", sold) + "g");
        long net = sold - bought;
        ry = row(
                g,
                rx,
                vx,
                rw,
                ry,
                Lang.get("drtcompanion.shopsScreen.net"),
                (net < 0 ? "§c-" : GEM) + String.format("%,d", Math.abs(net)) + "g");
        ry += 4;
        if (trades.isEmpty()) return;
        ShopTrade t = trades.get(Math.max(0, Math.min(tradeSel, trades.size() - 1)));
        StatPanel.text(g, font, FitText.cut(font, "§f" + t.item(), rw), rx, ry, StatPanel.VALUE, false);
        ry += 11;
        ry = row(
                g,
                rx,
                vx,
                rw,
                ry,
                t.sale() ? Lang.get("drtcompanion.shopsScreen.sold2") : Lang.get("drtcompanion.shopsScreen.bought2"),
                "§f" + t.count() + "×");
        ry = row(
                g,
                rx,
                vx,
                rw,
                ry,
                Lang.get("drtcompanion.shopsScreen.price"),
                GEM + String.format("%,d", t.price()) + "g");
        if (t.count() > 1)
            ry = row(
                    g,
                    rx,
                    vx,
                    rw,
                    ry,
                    Lang.get("drtcompanion.shopsScreen.each"),
                    GEM + String.format("%,d", t.price() / t.count()) + "g");
        ry = row(
                g,
                rx,
                vx,
                rw,
                ry,
                t.sale() ? Lang.get("drtcompanion.shopsScreen.buyer") : Lang.get("drtcompanion.shopsScreen.shopOwner"),
                "§f" + (t.peer() == null ? "?" : t.peer()));
        if (t.shop() != null && !t.shop().isEmpty())
            ry = row(g, rx, vx, rw, ry, Lang.get("drtcompanion.shopsScreen.shop"), "§f" + t.shop());
        row(g, rx, vx, rw, ry, Lang.get("drtcompanion.shopsScreen.when"), "§f" + Stamp.dateTime(t.t()));
    }

    private ItemStack drawList(GuiGraphicsExtractor g, int mx, int my, int top, int leftW) {
        ItemStack tip = ItemStack.EMPTY;
        int hover = listIndexAt(mx, my);
        for (int row = 0; row < visibleItems() && row + list.listScroll() < view.size(); row++) {
            int i = row + list.listScroll();
            WipeRows.Row<Item> wr = view.rows().get(i);
            int y = top + row * ITEM_H;
            rowBackground(g, y, isSelected(wr), i == hover);
            if (wr.isGroup()) {
                drawGroupRow(
                        g,
                        y,
                        wr.wipe().name(),
                        "up to " + wr.wipe().date() + " \u00b7 " + wr.count()
                                + Lang.get("drtcompanion.shopsScreen.rows"),
                        wr.open());
                continue;
            }
            ShopHistory.Entry e = wr.item().entry();
            ShopRow r = e.last;
            ItemStack st = ItemSnbt.decode(r.snbt());
            if (!st.isEmpty()) {
                g.pose().pushMatrix();
                g.pose().translate(px + 9, y + 4);
                g.pose().scale(0.95F, 0.95F);
                g.item(st, 0, 0);
                g.pose().popMatrix();
                if (mx >= px + 8 && mx < px + 25 && my >= y + 3 && my < y + 20) tip = st;
            }
            boolean off = wr.item().history().isIgnored(e.key);
            String price = String.format("%,d", r.price()) + "g";
            int pwid = font.width(price);
            String marks = off ? "" : badges(r);
            g.text(
                    font,
                    FitText.cut(
                                    font,
                                    (off ? "§8" : "§f") + (r.count() > 1 ? r.count() + "× " : "") + r.name(),
                                    leftW - 36 - pwid - 20 - font.width(marks))
                            + marks, // the name gives way, the badges always show
                    px + 30,
                    y + 3,
                    StatPanel.VALUE,
                    true);
            g.text(font, (off ? "§8" : GEM) + price, px + leftW - 12 - pwid, y + 3, StatPanel.VALUE, true);
            StatPanel.text(
                    g,
                    font,
                    FitText.cut(
                            font,
                            (off ? "§8" : "§7") + r.owner()
                                    + (off ? Lang.get("drtcompanion.shopsScreen.ignored") : "  ")
                                    + Stamp.dateTime(e.firstSeen) + " to " + Stamp.dateTime(e.lastSeen),
                            leftW - 36 - 20),
                    px + 30,
                    y + 14,
                    StatPanel.LABEL,
                    false);
        }
        return tip;
    }

    /** A coloured letter per mark of the row's item (C chaosed, D duplicated, T transmuted, R transcended / red mythic), with a leading space; "" when none. */
    private static String badges(ShopRow r) {
        StringBuilder b = new StringBuilder();
        for (ShopMark m : r.marks())
            b.append(' ').append(m.colour()).append('[').append(m.badge).append(']');
        return b.toString();
    }

    private void drawDetail(GuiGraphicsExtractor g, int mx, int my, int top, int bottom, int leftW) {
        WipeRows.Row<Item> sel = selectedRow();
        if (sel == null) return;
        if (sel.isGroup()) {
            StatPanel.text(g, font, "\u00a7l" + sel.wipe().name(), px + leftW + 10, top + 4, StatPanel.VALUE, false);
            StatPanel.text(
                    g,
                    font,
                    Lang.get("drtcompanion.shopsScreen.archivedWipeUpTo")
                            + sel.wipe().date() + ", " + sel.count()
                            + Lang.get("drtcompanion.shopsScreen.rowsClickTheRow"),
                    px + leftW + 10,
                    top + 16,
                    StatPanel.MUTED,
                    false);
            return;
        }
        ShopHistory.Entry e = sel.item().entry();
        ShopHistory stats = statsHistory(sel.item());
        ShopHistory.Entry se = statsEntry(sel.item());
        ShopRow r = e.last;
        int rx = px + leftW + 10,
                rw = pw - leftW - 22,
                vx = rx + 62,
                startY = top + 4,
                ry = startY - list.detailScroll();
        g.enableScissor(px + leftW + 4, top - 2, px + pw - 6, bottom); // the whole pane scrolls
        StatPanel.text(g, font, FitText.cut(font, "§f" + r.name(), rw), rx, ry, StatPanel.VALUE, false);
        ry += 11;
        String meta = (r.category() == null ? "" : categoryLabel(r.category()))
                + (r.tier() > 0 ? " T" + r.tier() : "")
                + (r.rarity() == null ? "" : " " + cap(r.rarity()))
                + (r.gearKind() == null ? "" : " " + ShopKinds.gearLabel(r.gearKind()))
                + (r.level() > 0 ? " Lv " + r.level() : "")
                + (r.variants().isEmpty() ? "" : " " + r.variants());
        StatPanel.text(g, font, FitText.cut(font, "§7" + meta.strip(), rw), rx, ry, StatPanel.LABEL, false);
        ry += 12;
        ry = row(
                g,
                rx,
                vx,
                rw,
                ry,
                Lang.get("drtcompanion.shopsScreen.shop"),
                "§f" + r.owner() + Lang.get("drtcompanion.shopsScreen.slot") + (r.slot() + 1));
        ShopPlace place = ShopPlaceStore.latest(r.owner());
        if (place != null) {
            if (place.name() != null
                    && !place.name().isEmpty()
                    && !place.name().contains(r.owner() + Lang.get("drtcompanion.shopsScreen.sShop")))
                ry = row(g, rx, vx, rw, ry, Lang.get("drtcompanion.shopsScreen.shopName"), "§f" + place.name());
            ry = row(
                    g,
                    rx,
                    vx,
                    rw,
                    ry,
                    Lang.get("drtcompanion.shopsScreen.place"),
                    "§f" + Math.round(place.x()) + ", " + Math.round(place.y()) + ", " + Math.round(place.z())
                            + (ShopMarkerStore.isMarked(place.owner(), place.world())
                                    ? Lang.get("drtcompanion.shopsScreen.marked")
                                    : ""));
        }
        ry = row(g, rx, vx, rw, ry, Lang.get("drtcompanion.shopsScreen.firstSeen"), "§f" + Stamp.dateTime(e.firstSeen));
        ry = row(g, rx, vx, rw, ry, Lang.get("drtcompanion.shopsScreen.lastSeen"), "§f" + Stamp.dateTime(e.lastSeen));
        ry += 3;
        StatPanel.text(g, font, Lang.get("drtcompanion.shopsScreen.thisListing"), rx, ry, StatPanel.LABEL, false);
        ry += 10;
        ry = note(g, rx, rw, ry, ShopHistory.listingNote(r));
        long since = filter.period().since(System.currentTimeMillis());
        ry = stats(g, rx, vx, rw, ry, ShopStats.of(stats.ownPrices(se, since)));
        ry += 3;
        StatPanel.text(
                g,
                font,
                Lang.get("drtcompanion.shopsScreen.sameKindAllShops")
                        + (filter.period() == ShopPeriod.ANY ? "" : " · " + filter.period().label),
                rx,
                ry,
                StatPanel.LABEL,
                false);
        ry += 10;
        ry = note(g, rx, rw, ry, ShopHistory.kindNote(r));
        ry = stats(g, rx, vx, rw, ry, ShopStats.of(stats.similarPrices(se, since)));
        ry += 3;
        StatPanel.text(g, font, Lang.get("drtcompanion.shopsScreen.priceHistory"), rx, ry, StatPanel.LABEL, false);
        ry += 11;
        List<ShopRow> rows = new ArrayList<>(stats.history(se));
        Collections.reverse(rows);
        int priceX = rx + font.width("May 30  00:00") + 8,
                countX = priceX + font.width("999,999,999g") + 6,
                ownerX = countX + font.width("×99") + 8;
        for (ShopRow h : rows) {
            if (ry + 10 > top && ry < bottom) {
                StatPanel.text(g, font, "§7" + Stamp.dateTime(h.t()), rx, ry, StatPanel.VALUE, false);
                String price = String.format("%,d", h.price()) + "g";
                StatPanel.text(
                        g,
                        font,
                        GEM + price,
                        priceX + font.width("999,999,999g") - font.width(price),
                        ry,
                        StatPanel.VALUE,
                        false);
                StatPanel.text(g, font, "§7×" + h.count(), countX, ry, StatPanel.VALUE, false);
                StatPanel.text(
                        g,
                        font,
                        FitText.cut(font, "§f" + h.owner(), Math.max(0, rx + rw - ownerX)),
                        ownerX,
                        ry,
                        StatPanel.VALUE,
                        false);
            }
            ry += 10;
        }
        g.disableScissor();
        int content = ry + list.detailScroll() - startY, view = bottom - startY - 2;
        list.detailScroll(Math.max(0, Math.min(list.detailScroll(), content - view))); // clamped for the next frame
        drawDetailBar(g, mx, my, px + pw - 6, top, bottom - 2, content, view);
    }

    /** A grey explanation, wrapped to the pane; returns the next y. */
    private int note(GuiGraphicsExtractor g, int rx, int rw, int ry, String text) {
        for (String line : StatPanel.wrap(font, "§8" + text, rw)) {
            StatPanel.text(g, font, line, rx, ry, StatPanel.LABEL, false);
            ry += 10;
        }
        return ry + 1;
    }

    /** A "Label   value" row, the value column at {@code vx}; returns the next y. */
    private int row(GuiGraphicsExtractor g, int rx, int vx, int rw, int ry, String label, String value) {
        StatPanel.text(g, font, "§7" + label, rx, ry, StatPanel.LABEL, false);
        StatPanel.text(g, font, FitText.cut(font, value, Math.max(0, rx + rw - vx)), vx, ry, StatPanel.VALUE, false);
        return ry + 10;
    }

    /** Lowest / Median / Highest (gems green) and Seen rows of a price block; returns the next y. */
    private int stats(GuiGraphicsExtractor g, int rx, int vx, int rw, int ry, ShopStats s) {
        for (String[] r : s.rows()) ry = row(g, rx, vx, rw, ry, r[0], (r[1].endsWith("g") ? GEM : "§f") + r[1]);
        return ry;
    }

    private static String categoryLabel(String name) {
        ShopCategory c = ShopCategory.byName(name);
        return c == null ? name : c.label;
    }

    /** Back and Escape close the menu. */
    @Override
    public void onClose() {
        minecraft.gui.setScreen(null);
    }
}
