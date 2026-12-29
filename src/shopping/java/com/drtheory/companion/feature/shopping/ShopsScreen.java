package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ui.CanvasDraw;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiScreenModel;
import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.Stamp;
import com.drtheory.companion.core.wipe.ArchiveView;
import com.drtheory.companion.core.wipe.Kind;
import com.drtheory.companion.core.wipe.StatsScope;
import com.drtheory.companion.core.wipe.WipeRows;
import com.drtheory.companion.feature.shopping.markers.api.ShopMarkerStore;
import com.drtheory.companion.feature.shopping.markers.api.ShopPlace;
import com.drtheory.companion.feature.shopping.markers.api.ShopPlaceStore;
import com.drtheory.companion.feature.shopping.prices.api.Prices;
import com.drtheory.companion.feature.shopping.prices.api.ShopPriceSeries;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.CleanUpScreen;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.IntField;
import com.drtheory.companion.ui.ListScreenParts;
import com.drtheory.companion.ui.ListScreenParts.TwoClick;
import com.drtheory.companion.ui.ListScreenParts.WipeWatch;
import com.drtheory.companion.ui.MeasurePainter;
import com.drtheory.companion.ui.SharedTable;
import com.drtheory.companion.ui.SharedTable.Align;
import com.drtheory.companion.ui.SharedTable.Column;
import com.drtheory.companion.ui.SharedTable.Row;
import com.drtheory.companion.ui.SharedTable.Width;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.LongSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The Shops screen as a SCREEN contribution, drawn by the UI host: every item seen in a player shop (see {@link ShopLog}). Filters
 * on top (a name search, drop-downs for the type, tier, rarity, shop, kind and Seen period, a level range, a switch per mark), the
 * items last seen first on the left (icon with tooltip, name, badges, price, first and last seen) with a group row per archived
 * wipe, and the selected item's price history on the right. Delete drops an item from the log (a second click confirms); Leave out of
 * prices keeps it recorded and listed (greyed, tagged) but drops its prices from every stat (the Left out of prices filter lists only those;
 * Count in prices undoes it);
 * Mark shop puts a frame and a waypoint on the item's shop. The Trades view replaces the items with the purchases and sales.
 * The filter is kept while the game runs; the rest is forgotten when the screen closes.
 */
public final class ShopsScreen implements UiInput {

    static final Id ID = Id.of("shopping", "screen");

    static final int ROW_H = 24, LIST_W = 300, MEASURE_W = 220;
    private static final List<String> RARITIES = Rarity.names(Rarity.LISTED);

    /** Gem amounts are always green. */
    private static final String GEM = "§a";

    private static final String SEARCH = "search",
            LV_MIN = "lv_min",
            LV_MAX = "lv_max",
            MARK = "mark:",
            RANGE = "graphdays:";

    /** The screen of the running game, for the Seen period the price help beside DR's Price dialog counts. */
    private static @Nullable ShopsScreen running;

    /** The Seen period the Shops screen is set to (the price help beside DR's Price dialog counts the same time). */
    public static ShopPeriod period() {
        ShopsScreen s = running;
        return (s == null ? ShopFilter.NONE : s.filter).period();
    }

    /** One list row's entry with the history it was read from (the live one, or its archived wipe's). */
    record Item(ShopHistory.Entry entry, ShopHistory history) {}

    /** What the screen reads and changes. */
    interface Store {
        /** The live history, or null while it is still being read. */
        @Nullable
        ShopHistory history();

        /** The archived wipe's history (read-only; the live ignore list applies). */
        ShopHistory archived(String wipeId, ShopHistory live);

        /** The history of every wipe together, for the statistics with "All wipes". */
        ShopHistory all(ShopHistory live);

        List<ArchiveView.Group> groups();

        /** Every purchase and sale, oldest first. */
        List<ShopTrade> trades();

        void ignore(String key, boolean on);

        void delete(String key);

        /** Where the owner's shop was last seen, or null. */
        @Nullable
        ShopPlace place(String owner);

        boolean marked(ShopPlace p);

        /** Marks the shop, or takes the mark off when it is marked. */
        void toggleMark(ShopPlace p);
    }

    /** One line of a detail pane, drawn by {@link #paint}. */
    private enum K {
        TITLE,
        META,
        ROW,
        SECTION,
        NOTE,
        FAINT,
        GAP,
        HIST,
        /** Where the price graph and its range buttons go (nothing is drawn here; the pane is split at this line). */
        GRAPH
    }

    private record DLine(K kind, String a, String b, String c, String d) {
        static DLine of(K kind, String a) {
            return new DLine(kind, a, "", "", "");
        }

        static DLine row(String label, String value) {
            return new DLine(K.ROW, label, value, "", "");
        }
    }

    private final Store store;
    private final Painter measure;
    private final Runnable cleanUp;
    private final TwoClick confirm;
    private final WipeWatch watch = new WipeWatch();

    private ShopFilter filter = ShopFilter.NONE;
    private @Nullable ShopHistory history;
    private WipeRows<Item> view = new WipeRows<>(List.of(), List.of(), w -> List.of());
    /** The wipes whose group is open, kept while the filters rebuild the list. */
    private final Set<String> opened = new HashSet<>();
    /** Archived histories read so far, and the all-wipes history for the statistics (both dropped when the data changes). */
    private final Map<String, ShopHistory> archives = new HashMap<>();

    private @Nullable ShopHistory combined;
    /** The selected row: an item by key (in the archived wipe {@code selectedWipe}, null = live) or the group row of that wipe. */
    private @Nullable String selectedKey, selectedWipe;

    private boolean selectedGroup;
    private boolean tradesView;
    private int tradeShow; // 0 all, 1 bought, 2 sold
    private int tradeSel;
    private List<ShopTrade> allTrades = List.of(), trades = List.of();
    /** The drop-downs' ids, parallel to their options (index 0 = any). */
    private List<String> kindIds = List.of(), ownerIds = List.of();

    private boolean dirty = true;
    private List<UiNode.ListView.Row> rows = List.of();
    private List<DLine> detail = List.of();
    /** The selected item’s price graph (null when the detail has none). */
    private ShopPriceSeries.@Nullable Series graph;

    private @Nullable List<ShopTrade> graphTrades;
    private List<Component> catOpts = List.of(), tierOpts = List.of(), rarityOpts = List.of(), ownerOpts = List.of();
    private List<Component> kindOpts = List.of(), seenOpts = List.of();

    ShopsScreen(LongSupplier clock, Store store, Painter measure, Runnable cleanUp) {
        this.store = store;
        this.measure = measure;
        this.cleanUp = cleanUp;
        this.confirm = new TwoClick(clock);
    }

    /** The screen of the running game. */
    static ShopsScreen running() {
        return new ShopsScreen(System::currentTimeMillis, new LogStore(), MeasurePainter.INSTANCE, () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.gui.setScreen(new CleanUpScreen(mc.gui.screen(), new ShopCleanUp()));
        });
    }

    /** Registers the screen's contribution. */
    static void register(ModuleContext ctx) {
        ShopsScreen s = running();
        running = s;
        ctx.ui().contribute(UiContribution.screen(ID, 0, s::model, s));
    }

    // ------------------------------------------------------------------ data

    private static List<Component> options(String all, List<String> rest) {
        List<Component> l = new ArrayList<>();
        l.add(Component.literal(all));
        for (String s : rest) l.add(Component.literal(s));
        return l;
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : s.charAt(0) + s.substring(1).toLowerCase(Locale.ROOT);
    }

    private static String categoryLabel(String name) {
        ShopCategory c = ShopCategory.byName(name);
        return c == null ? name : c.label;
    }

    /** Rebuilds the lists, the options and the detail pane after anything changed. */
    private void rebuild() {
        dirty = false;
        if (history == null) history = store.history();
        buildView();
        if (tradesView) buildTrades();
        if (indexOfSelected() < 0)
            remember(view.size() == 0 ? null : view.rows().get(0));
        String all = Lang.get("drtcompanion.shopsScreen.all");
        List<String> cats = new ArrayList<>();
        for (ShopCategory c : ShopCategory.values()) cats.add(c.label);
        catOpts = options(all, cats);
        tierOpts = options(all, List.of("T1", "T2", "T3", "T4", "T5"));
        List<String> rars = new ArrayList<>();
        for (String r : RARITIES) rars.add(cap(r));
        rarityOpts = options(all, rars);
        List<String> owners = history == null ? List.of() : history.owners();
        List<String> ids = new ArrayList<>();
        ids.add(null);
        ids.addAll(owners);
        ownerIds = ids;
        ownerOpts = options(all, owners);
        refreshKinds(all);
        List<Component> seen = new ArrayList<>();
        for (ShopPeriod p : ShopPeriod.values()) seen.add(Component.literal(p.label));
        seenOpts = seen;
        rows = tradesView ? tradeRows() : itemRows();
        graph = null;
        detail = tradesView ? tradeDetail() : itemDetail();
    }

    /** The Kind drop-down: the gear kinds for gear and elite drops, the kinds of the chosen type for the others, nothing before a type is chosen. */
    private void refreshKinds(String all) {
        ShopCategory c = ShopCategory.byName(filter.category());
        List<ShopCatalog.Option> opts = c == null
                ? List.of()
                : ShopKinds.hasGearKind(c)
                        ? ShopKinds.GEAR
                        : ShopCatalog.group(c) == null
                                ? List.of()
                                : ShopCatalog.group(c).subtypes();
        List<String> ids = new ArrayList<>(), labels = new ArrayList<>();
        for (ShopCatalog.Option o : opts) {
            ids.add(o.id());
            labels.add(o.label());
        }
        kindIds = ids;
        kindOpts = options(all, labels);
    }

    /** The live items matching the filters, then a group row per archived wipe (its matching items under it when open). */
    private void buildView() {
        ShopHistory live = history;
        List<Item> items = new ArrayList<>();
        long now = System.currentTimeMillis();
        if (live != null) for (ShopHistory.Entry e : live.list(filter, now)) items.add(new Item(e, live));
        view = new WipeRows<>(items, store.groups(), w -> {
            ShopHistory a = archives.computeIfAbsent(w.id(), id -> store.archived(id, live));
            List<Item> out = new ArrayList<>();
            for (ShopHistory.Entry e : a.list(filter, now)) out.add(new Item(e, a));
            return out;
        });
        for (String id : opened) if (!view.isOpen(id)) view.toggle(id);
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
    }

    private boolean isSelected(WipeRows.Row<Item> r) {
        String wipe = r.wipe() == null ? null : r.wipe().id();
        if (r.isGroup()) return selectedGroup && Objects.equals(wipe, selectedWipe);
        return !selectedGroup && r.item().entry().key.equals(selectedKey) && Objects.equals(wipe, selectedWipe);
    }

    private void remember(WipeRows.@Nullable Row<Item> r) {
        selectedGroup = r != null && r.isGroup();
        selectedKey = r == null || r.isGroup() ? null : r.item().entry().key;
        selectedWipe = r == null || r.wipe() == null ? null : r.wipe().id();
    }

    private int indexOfSelected() {
        for (int i = 0; i < view.size(); i++) if (isSelected(view.rows().get(i))) return i;
        return -1;
    }

    private WipeRows.@Nullable Row<Item> selectedRow() {
        int i = indexOfSelected();
        return i < 0 ? null : view.rows().get(i);
    }

    /** The selected live item's entry, null on a group row, an archived item (read-only) or in the Trades view. */
    private ShopHistory.@Nullable Entry selected() {
        if (tradesView) return null;
        WipeRows.Row<Item> r = selectedRow();
        return r == null || r.isGroup() || r.archived() ? null : r.item().entry();
    }

    /** The history the selected item's statistics are read from: all wipes' with "All wipes", else the one it came from. */
    private ShopHistory statsHistory(Item it) {
        if (!StatsScope.allWipes() || history == null) return it.history();
        if (combined == null) combined = store.all(history);
        return combined;
    }

    private ShopHistory.Entry statsEntry(Item it) {
        ShopHistory.Entry e = statsHistory(it).entries().get(it.entry().key);
        return e != null ? e : it.entry();
    }

    // ------------------------------------------------------------------ model

    UiScreenModel model() {
        ShopHistory now = store.history();
        if (now != history) { // the background read finished, or a wipe restore read it again
            history = now;
            archives.clear();
            combined = null;
            graphTrades = null;
            dirty = true;
        }
        if (watch.changed()) {
            archives.clear();
            combined = null;
            dirty = true;
        }
        if (dirty) rebuild();
        return new UiScreenModel(
                Component.translatable("drtcompanion.tab.shops"), List.of(), null, "shops", body(), footer());
    }

    private UiNode body() {
        UiNode header = header();
        UiNode content;
        if (tradesView) content = trades.isEmpty() ? tradesEmpty() : split(tradeDetailPane());
        else if (history == null) content = line(Lang.get("drtcompanion.shopsScreen.loading"), CoreTokens.FAINT);
        else if (history.entries().isEmpty() && view.size() == 0)
            content = line(Lang.get("drtcompanion.shopsScreen.openAPlayerShop"), CoreTokens.FAINT);
        else if (view.size() == 0)
            content = line(Lang.get("drtcompanion.shopsScreen.nothingMatchesTheFilters"), CoreTokens.FAINT);
        else content = split(detailPane());
        return new UiNode.Stack(header, content);
    }

    private UiNode tradesEmpty() {
        return line(
                allTrades.isEmpty()
                        ? Lang.get("drtcompanion.shopsScreen.nothingTradedYetPurchases")
                        : Lang.get("drtcompanion.shopsScreen.noTradeMatchesThe"),
                CoreTokens.FAINT);
    }

    private UiNode split(UiNode right) {
        List<UiNode.ListView.Row> all = new ArrayList<>();
        UiNode.ListView.Row busy = ListScreenParts.busyRow();
        if (busy != null) all.add(busy);
        int offset = all.size();
        all.addAll(rows);
        int sel = tradesView ? tradeSel : indexOfSelected();
        return new UiNode.Split(new UiNode.ListView("list", all, sel < 0 ? -1 : sel + offset, ROW_H), LIST_W, right);
    }

    // ---- the filters

    private UiNode header() {
        List<UiNode> out = new ArrayList<>();
        List<UiNode> first = new ArrayList<>();
        first.add(new UiNode.Field(SEARCH, searchState()));
        if (tradesView) {
            first.add(choice(
                    "seen",
                    "drtcompanion.shopsScreen.seen",
                    seenOpts,
                    filter.period().ordinal()));
            first.add(new UiNode.Button(
                    "tradekind",
                    Component.literal(
                            switch (tradeShow) {
                                case 1 -> Lang.get("drtcompanion.shopsScreen.showBought");
                                case 2 -> Lang.get("drtcompanion.shopsScreen.showSold");
                                default -> Lang.get("drtcompanion.shopsScreen.showAll");
                            })));
            first.add(tradesButton());
            out.add(UiNode.Grid.packed(first.size(), first));
            return new UiNode.Grid(1, out);
        }
        ShopCategory cur = ShopCategory.byName(filter.category());
        first.add(choice("cat", "drtcompanion.shopsScreen.type", catOpts, cur == null ? 0 : cur.ordinal() + 1));
        first.add(choice("tier", "drtcompanion.shopsScreen.tier", tierOpts, filter.tier()));
        first.add(choice(
                "rarity",
                "drtcompanion.shopsScreen.rarity",
                rarityOpts,
                filter.rarity() == null ? 0 : RARITIES.indexOf(filter.rarity().toUpperCase(Locale.ROOT)) + 1));
        first.add(choice(
                "owner",
                "drtcompanion.shopsScreen.shop",
                ownerOpts,
                filter.owner() == null ? 0 : Math.max(0, ownerIds.indexOf(filter.owner()))));
        out.add(UiNode.Grid.packed(first.size(), first));
        List<UiNode> second = new ArrayList<>();
        second.add(choice(
                "kind",
                "drtcompanion.shopsScreen.kind",
                kindOpts,
                filter.kind() == null ? 0 : Math.max(0, kindIds.indexOf(filter.kind()) + 1)));
        second.add(choice(
                "seen",
                "drtcompanion.shopsScreen.seen",
                seenOpts,
                filter.period().ordinal()));
        second.add(new UiNode.Field(LV_MIN, levelState(true))
                .withHint(Component.literal(Lang.get("drtcompanion.shopsScreen.lvMin"))));
        second.add(new UiNode.Field(LV_MAX, levelState(false))
                .withHint(Component.literal(Lang.get("drtcompanion.shopsScreen.lvMax"))));
        second.add(tradesButton());
        out.add(UiNode.Grid.packed(second.size(), second));
        List<UiNode> marks = new ArrayList<>();
        for (ShopMark m : ShopMark.values())
            marks.add(new UiNode.Button(
                            MARK + m.name(), Component.literal((filter.marks().contains(m) ? "§a" : "") + m.label))
                    .withTooltip(Component.literal(m.label)));
        marks.add(new UiNode.Button(
                "show_ignored",
                Component.literal(
                        (filter.showIgnored() ? "§a" : "") + Lang.get("drtcompanion.shopsScreen.showIgnored"))));
        out.add(UiNode.Grid.packed(marks.size(), marks));
        return new UiNode.Grid(1, out);
    }

    private UiNode.Button tradesButton() {
        return new UiNode.Button(
                "trades",
                Component.literal(
                        tradesView
                                ? Lang.get("drtcompanion.shopsScreen.trades")
                                : Lang.get("drtcompanion.shopsScreen.trades2")));
    }

    private static UiNode.Choice choice(String key, String label, List<Component> options, int selected) {
        return new UiNode.Choice(
                key, Component.literal(Lang.get(label)), options, Math.max(-1, Math.min(selected, options.size() - 1)));
    }

    private UiNode.FieldState searchState() {
        return new UiNode.FieldState() {
            @Override
            public String text() {
                return filter.query() == null ? "" : filter.query();
            }

            @Override
            public void set(String text) {
                String t = text.length() > 40 ? text.substring(0, 40) : text;
                filter = filter.withQuery(t);
                dirty = true;
            }
        };
    }

    /** A level box: up to three digits; empty is no limit. */
    private UiNode.FieldState levelState(boolean min) {
        return new UiNode.FieldState() {
            @Override
            public String text() {
                int v = min ? filter.minLevel() : filter.maxLevel();
                return v > 0 ? String.valueOf(v) : "";
            }

            @Override
            public void set(String text) {
                int n = IntField.parse(text.length() > 3 ? text.substring(0, 3) : text, 999);
                filter = min ? filter.withLevels(n, filter.maxLevel()) : filter.withLevels(filter.minLevel(), n);
                dirty = true;
            }
        };
    }

    // ---- the footer

    private List<UiNode.Button> footer() {
        List<UiNode.Button> out = new ArrayList<>();
        out.add(ListScreenParts.scopeButton());
        out.add(new UiNode.Button("clean_up", Component.literal(Lang.get("drtcompanion.shopsScreen.cleanUp"))));
        ShopHistory.Entry e = selected();
        if (e != null) {
            ShopPlace p = store.place(e.last.owner());
            UiNode.Button mark = new UiNode.Button(
                    "mark_shop",
                    Component.literal(
                            p != null && store.marked(p)
                                    ? Lang.get("drtcompanion.shopsScreen.unmarkShop")
                                    : Lang.get("drtcompanion.shopsScreen.markShop")));
            out.add(
                    p == null
                            ? mark.withTooltip(Component.literal(Lang.get("drtcompanion.shopsScreen.openThisShopOnce")))
                            : mark);
            out.add(new UiNode.Button(
                    "ignore",
                    Component.literal(
                            history != null && history.isIgnored(e.key)
                                    ? Lang.get("drtcompanion.shopsScreen.unignore")
                                    : Lang.get("drtcompanion.shopsScreen.ignore"))));
            out.add(new UiNode.Button(
                    "delete",
                    Component.literal(
                            confirm.armedFor(e.key)
                                    ? Lang.get("drtcompanion.shopsScreen.confirm")
                                    : Lang.get("drtcompanion.shopsScreen.delete"))));
        }
        out.add(new UiNode.Button(UiScreenModel.CLOSE, Component.literal(Lang.get("drtcompanion.shopsScreen.close"))));
        return out;
    }

    // ---- the list

    private static UiNode line(String text, ColourToken token) {
        Component c = Component.literal(text);
        return new UiNode.Line(() -> c, Component::empty, token, null);
    }

    private List<UiNode.ListView.Row> itemRows() {
        List<UiNode.ListView.Row> out = new ArrayList<>();
        for (int i = 0; i < view.size(); i++) {
            WipeRows.Row<Item> wr = view.rows().get(i);
            String key = "row:" + i;
            if (wr.isGroup()) {
                out.add(ListScreenParts.groupRow(
                        key,
                        wr.wipe().name(),
                        "up to " + wr.wipe().date() + " · " + wr.count() + Lang.get("drtcompanion.shopsScreen.rows"),
                        wr.open()));
                continue;
            }
            Item it = wr.item();
            ShopRow r = it.entry().last;
            boolean off = it.history().isIgnored(it.entry().key) || ShopHistory.placeholder(r.price());
            String price = String.format(Locale.ROOT, "%,d", r.price()) + "g";
            String marks = badges(r);
            String name = (off ? "§8" : "§f") + (r.count() > 1 ? r.count() + "× " : "") + r.name();
            String sub = (off ? "§8" : "§7") + r.owner()
                    + (off ? Lang.get("drtcompanion.shopsScreen.ignored") : "  ")
                    + Stamp.dateTime(it.entry().firstSeen) + " to " + Stamp.dateTime(it.entry().lastSeen);
            out.add(new UiNode.ListView.Row(
                    key, rowCanvas("r" + i, lazyStack(r.snbt()), name, marks, (off ? "§8" : GEM) + price, sub)));
        }
        return out;
    }

    private List<UiNode.ListView.Row> tradeRows() {
        List<UiNode.ListView.Row> out = new ArrayList<>();
        for (int i = 0; i < trades.size(); i++) {
            ShopTrade t = trades.get(i);
            String name =
                    (t.sale() ? Lang.get("drtcompanion.shopsScreen.sold") : Lang.get("drtcompanion.shopsScreen.bought"))
                            + "§f" + t.count() + "× " + t.item();
            String sub = "§7" + peerText(t) + "  " + Stamp.dateTime(t.t());
            out.add(new UiNode.ListView.Row(
                    "row:" + i,
                    rowCanvas(
                            "t" + i,
                            lazyStack(t.snbt()),
                            name,
                            "",
                            GEM + String.format(Locale.ROOT, "%,d", t.price()) + "g",
                            sub,
                            t.sale() ? "§6▲" : "§a▼")));
        }
        return out;
    }

    private static java.util.function.Supplier<ItemStack> lazyStack(@Nullable String snbt) {
        ItemStack[] cache = new ItemStack[1];
        return () -> {
            if (cache[0] == null) cache[0] = ItemSnbt.decode(snbt);
            return cache[0];
        };
    }

    private static UiNode rowCanvas(
            String key,
            java.util.function.Supplier<ItemStack> stack,
            String name,
            String marks,
            String price,
            String sub) {
        return rowCanvas(key, stack, name, marks, price, sub, "");
    }

    /** One list row: the item's icon (its tooltip on hover; {@code glyph} when there is none), name and badges, price, and a second line. */
    private static UiNode rowCanvas(
            String key,
            java.util.function.Supplier<ItemStack> stack,
            String name,
            String marks,
            String price,
            String sub,
            String glyph) {
        return new UiNode.Canvas(key, UiNode.Canvas.FILL, ROW_H, CanvasDraw.hover((p, w, h, pt, mx, my) -> {
            ItemStack st = stack.get();
            if (!st.isEmpty()) {
                p.stack(st, 3, 4);
                if (mx >= 0 && mx < 22 && my >= 0 && my < h) p.stackTooltip(st, mx, my);
            } else if (!glyph.isEmpty()) {
                p.text(Component.literal(glyph), 8, 8, CoreTokens.VALUE);
            }
            int pw = wd(p, price);
            p.text(Component.literal(price), w - 6 - pw, 3, CoreTokens.VALUE);
            p.text(
                    Component.literal(FitText.cut(p, name, w - 26 - pw - 12 - wd(p, marks), 1F) + marks),
                    24,
                    3,
                    CoreTokens.VALUE);
            p.text(Component.literal(FitText.cut(p, sub, w - 30, 1F)), 24, 13, CoreTokens.MUTED);
        }));
    }

    private static int wd(Painter p, String s) {
        return p.width(Component.literal(s));
    }

    private static String peerText(ShopTrade t) {
        if (t.sale()) return "to " + (t.peer() == null ? "?" : t.peer());
        String shop = t.shop() == null || t.shop().isEmpty() ? "" : " (" + t.shop() + ")";
        return Lang.get("drtcompanion.shopsScreen.from") + (t.peer() == null ? "?" : t.peer()) + shop;
    }

    /** A coloured letter per mark of the row's item (C chaosed, D duplicated, T transmuted, R transcended / red mythic), with a leading space; "" when none. */
    private static String badges(ShopRow r) {
        StringBuilder b = new StringBuilder();
        for (ShopMark m : r.marks())
            b.append(' ').append(m.colour()).append('[').append(m.badge).append(']');
        return b.toString();
    }

    // ---- the detail

    private UiNode detailPane() {
        WipeRows.Row<Item> sel = selectedRow();
        String key = sel == null ? "" : sel.isGroup() ? "g" + selectedWipe : selectedWipe + "/" + selectedKey;
        return pane("detail:" + key);
    }

    private UiNode tradeDetailPane() {
        return pane("trade:" + tradeSel);
    }

    private static final SharedTable.Style DETAIL_STYLE =
            new SharedTable.Style(CoreTokens.VALUE, CoreTokens.MUTED, CoreTokens.MUTED, CoreTokens.MUTED);
    private static final List<Column> VALUE_COLUMNS =
            List.of(new Column("", Align.LEFT, Width.FLEX, 1, false), new Column("", Align.LEFT, Width.FLEX, 2, true));
    private static final List<Column> HISTORY_COLUMNS = List.of(
            new Column("", Align.LEFT, Width.CONTENT, 95, false),
            new Column("", Align.RIGHT, Width.CONTENT, 100, true),
            new Column("", Align.RIGHT, Width.CONTENT, 50, true),
            new Column("", Align.LEFT, Width.FLEX, 1, true));

    private UiNode pane(String key) {
        List<UiNode> children = new ArrayList<>();
        int first = 0;
        while (first < detail.size()) {
            K kind = detail.get(first).kind();
            if (kind == K.GRAPH) {
                if (graph != null) {
                    children.add(Prices.graph("graph", graph, UiNode.Canvas.FILL));
                    children.add(rangeButtons());
                }
                first++;
                continue;
            }

            int end = first + 1;
            boolean table = kind == K.ROW || kind == K.HIST;
            while (end < detail.size()) {
                K next = detail.get(end).kind();
                if (table ? next != kind : next == K.ROW || next == K.HIST || next == K.GRAPH) break;
                end++;
            }
            List<DLine> lines = detail.subList(first, end);
            String block = "detail/" + first;
            if (table) children.add(detailTable(block, kind, lines));
            else
                children.add(new UiNode.Canvas(
                        block,
                        UiNode.Canvas.FILL,
                        paint(measure, MEASURE_W, lines),
                        (p, w, h, pt) -> paint(p, w, lines)));
            first = end;
        }
        return new UiNode.Scroll(key, UiNode.Panel.bare(children));
    }

    private static UiNode.Canvas detailTable(String key, K kind, List<DLine> lines) {
        boolean history = kind == K.HIST;
        List<Row> rows = lines.stream()
                .map(line -> history
                        ? Row.values("§7" + line.a(), GEM + line.b(), "§7" + line.c(), "§f" + line.d())
                        : Row.values("§7" + line.a(), line.b()))
                .toList();
        return new SharedTable(history ? HISTORY_COLUMNS : VALUE_COLUMNS, rows, 14, DETAIL_STYLE).canvas(key);
    }

    /** The range buttons under the graph: 1 month, 3, 2 and 1 weeks; the chosen one is yellow. */
    private static UiNode rangeButtons() {
        String[] labels = {"1 mo", "3 wk", "2 wk", "1 wk"};
        String[] names = {"1 month", "3 weeks", "2 weeks", "1 week"};
        List<UiNode> out = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            int days = ShopSettings.GRAPH_RANGES.get(i);
            boolean on = days == ShopSettings.graphDays();
            out.add(new UiNode.Button(
                    RANGE + days,
                    Component.literal((on ? "§e" : "") + labels[i]),
                    Component.literal("Price graph: " + names[i])));
        }
        return UiNode.Grid.packed(out.size(), out);
    }

    /** The selected item's graph over the chosen range; for an archived wipe it ends at that wipe's last row, else now. */
    private ShopPriceSeries.Series graphOf(Item it, ShopHistory stats, boolean archived, long now) {
        long end = now;
        if (archived) {
            end = 0;
            for (ShopHistory.Entry en : it.history().entries().values()) end = Math.max(end, en.lastSeen);
        }
        if (graphTrades == null) graphTrades = store.trades();
        int days = ShopSettings.graphDays();
        ShopRow ref = it.entry().last;
        return ShopPriceSeries.of(
                stats,
                ref,
                graphTrades,
                Prices.tradeMatcher(ref),
                end,
                days,
                ShopSettings.graphStepHours(days),
                java.time.ZoneId.systemDefault());
    }

    private List<DLine> itemDetail() {
        WipeRows.Row<Item> sel = selectedRow();
        List<DLine> out = new ArrayList<>();
        if (sel == null) return out;
        if (sel.isGroup()) {
            out.add(DLine.of(K.TITLE, "§l" + sel.wipe().name()));
            out.add(DLine.of(
                    K.FAINT,
                    Lang.get("drtcompanion.shopsScreen.archivedWipeUpTo")
                            + sel.wipe().date() + ", " + sel.count()
                            + Lang.get("drtcompanion.shopsScreen.rowsClickTheRow")));
            return out;
        }
        ShopHistory.Entry e = sel.item().entry();
        ShopHistory stats = statsHistory(sel.item());
        ShopHistory.Entry se = statsEntry(sel.item());
        ShopRow r = e.last;
        out.add(DLine.of(K.TITLE, r.name()));
        String meta = (r.category() == null ? "" : categoryLabel(r.category()))
                + (r.tier() > 0 ? " T" + r.tier() : "")
                + (r.rarity() == null ? "" : " " + cap(r.rarity()))
                + (r.gearKind() == null ? "" : " " + ShopKinds.gearLabel(r.gearKind()))
                + (r.level() > 0 ? " Lv " + r.level() : "")
                + (r.variants().isEmpty() ? "" : " " + r.variants());
        out.add(DLine.of(K.META, meta.strip()));
        out.add(DLine.row(
                Lang.get("drtcompanion.shopsScreen.shop"),
                "§f" + r.owner() + Lang.get("drtcompanion.shopsScreen.slot") + (r.slot() + 1)));
        ShopPlace place = store.place(r.owner());
        if (place != null) {
            if (place.name() != null
                    && !place.name().isEmpty()
                    && !place.name().contains(r.owner() + Lang.get("drtcompanion.shopsScreen.sShop")))
                out.add(DLine.row(Lang.get("drtcompanion.shopsScreen.shopName"), "§f" + place.name()));
            out.add(DLine.row(
                    Lang.get("drtcompanion.shopsScreen.place"),
                    "§f" + Math.round(place.x()) + ", " + Math.round(place.y()) + ", " + Math.round(place.z())
                            + (store.marked(place) ? Lang.get("drtcompanion.shopsScreen.marked") : "")));
        }
        out.add(DLine.row(Lang.get("drtcompanion.shopsScreen.firstSeen"), "§f" + Stamp.dateTime(e.firstSeen)));
        out.add(DLine.row(Lang.get("drtcompanion.shopsScreen.lastSeen"), "§f" + Stamp.dateTime(e.lastSeen)));
        out.add(DLine.of(K.GAP, ""));
        out.add(DLine.of(K.SECTION, Lang.get("drtcompanion.shopsScreen.thisListing")));
        out.add(DLine.of(K.NOTE, ShopHistory.listingNote(r)));
        long since = filter.period().since(System.currentTimeMillis());
        stats(out, ShopStats.of(stats.ownPrices(se, since)));
        out.add(DLine.of(K.GAP, ""));
        out.add(DLine.of(
                K.SECTION,
                Lang.get("drtcompanion.shopsScreen.sameKindAllShops")
                        + (filter.period() == ShopPeriod.ANY ? "" : " · " + filter.period().label)));
        out.add(DLine.of(K.NOTE, ShopHistory.kindNote(r)));
        stats(out, ShopStats.of(stats.similarPrices(se, since)));
        List<String> madeFrom = ShopMadeFrom.lines(se.last == null ? r : se.last, stats, since);
        if (!madeFrom.isEmpty()) out.add(DLine.of(K.GAP, ""));
        for (String m : madeFrom) out.add(DLine.of(K.SECTION, m));
        graph = graphOf(sel.item(), stats, sel.archived(), System.currentTimeMillis());
        out.add(DLine.of(K.GRAPH, ""));
        out.add(DLine.of(K.GAP, ""));
        out.add(DLine.of(K.SECTION, Lang.get("drtcompanion.shopsScreen.priceHistory")));
        List<ShopRow> prices = new ArrayList<>(stats.history(se));
        Collections.reverse(prices);
        for (ShopRow h : prices)
            out.add(new DLine(
                    K.HIST,
                    Stamp.dateTime(h.t()),
                    String.format(Locale.ROOT, "%,d", h.price()) + "g",
                    "×" + h.count(),
                    h.owner()));
        return out;
    }

    /** Lowest / Median / Highest (gems green) and Seen rows of a price block. */
    private static void stats(List<DLine> out, ShopStats s) {
        for (String[] r : s.rows()) out.add(DLine.row(r[0], (r[1].endsWith("g") ? GEM : "§f") + r[1]));
    }

    /** The Trades view's right side: the totals and the selected trade. */
    private List<DLine> tradeDetail() {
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
        List<DLine> out = new ArrayList<>();
        out.add(DLine.of(K.SECTION, Lang.get("drtcompanion.shopsScreen.tradesShown")));
        out.add(DLine.row(
                Lang.get("drtcompanion.shopsScreen.bought2"),
                "§f" + nb + "  " + GEM + String.format(Locale.ROOT, "%,d", bought) + "g"));
        out.add(DLine.row(
                Lang.get("drtcompanion.shopsScreen.sold2"),
                "§f" + ns + "  " + GEM + String.format(Locale.ROOT, "%,d", sold) + "g"));
        long net = sold - bought;
        out.add(DLine.row(
                Lang.get("drtcompanion.shopsScreen.net"),
                (net < 0 ? "§c-" : GEM) + String.format(Locale.ROOT, "%,d", Math.abs(net)) + "g"));
        if (trades.isEmpty()) return out;
        out.add(DLine.of(K.GAP, ""));
        ShopTrade t = trades.get(Math.max(0, Math.min(tradeSel, trades.size() - 1)));
        out.add(DLine.of(K.TITLE, t.item()));
        out.add(DLine.row(
                t.sale() ? Lang.get("drtcompanion.shopsScreen.sold2") : Lang.get("drtcompanion.shopsScreen.bought2"),
                "§f" + t.count() + "×"));
        out.add(DLine.row(
                Lang.get("drtcompanion.shopsScreen.price"), GEM + String.format(Locale.ROOT, "%,d", t.price()) + "g"));
        if (t.count() > 1)
            out.add(DLine.row(
                    Lang.get("drtcompanion.shopsScreen.each"),
                    GEM + String.format(Locale.ROOT, "%,d", t.price() / t.count()) + "g"));
        out.add(DLine.row(
                t.sale() ? Lang.get("drtcompanion.shopsScreen.buyer") : Lang.get("drtcompanion.shopsScreen.shopOwner"),
                "§f" + (t.peer() == null ? "?" : t.peer())));
        if (t.shop() != null && !t.shop().isEmpty())
            out.add(DLine.row(Lang.get("drtcompanion.shopsScreen.shop"), "§f" + t.shop()));
        out.add(DLine.row(Lang.get("drtcompanion.shopsScreen.when"), "§f" + Stamp.dateTime(t.t())));
        return out;
    }

    /** Draws the detail lines {@code w} pixels wide; returns the height they take (a measuring painter draws nothing). */
    private static int paint(Painter p, int w, List<DLine> lines) {
        int x = 4, inner = w - 2 * x, y = 0;
        for (DLine l : lines) {
            switch (l.kind) {
                case TITLE -> {
                    p.text(Component.literal(FitText.cut(p, "§f" + l.a, inner, 1F)), x, y, CoreTokens.VALUE);
                    y += 11;
                }
                case META -> {
                    p.text(Component.literal(FitText.cut(p, "§7" + l.a, inner, 1F)), x, y, CoreTokens.MUTED);
                    y += 12;
                }
                case SECTION -> {
                    p.text(Component.literal(FitText.cut(p, l.a, inner, 1F)), x, y, CoreTokens.MUTED);
                    y += 10;
                }
                case NOTE -> {
                    for (String s : wrap(p, "§8" + l.a, inner)) {
                        p.text(Component.literal(s), x, y, CoreTokens.MUTED);
                        y += 10;
                    }
                    y += 1;
                }
                case FAINT -> {
                    for (String s : wrap(p, l.a, inner)) {
                        p.text(Component.literal(s), x, y, CoreTokens.FAINT);
                        y += 10;
                    }
                }
                case GAP -> y += 3;
                case ROW, GRAPH, HIST -> {}
            }
        }
        return y;
    }

    /** {@code text} broken into lines no wider than {@code max} pixels, at spaces; each line keeps the colour code the text starts with. */
    private static List<String> wrap(Painter p, String text, int max) {
        String code = text.startsWith("§") && text.length() >= 2 ? text.substring(0, 2) : "";
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            String next = cur.length() == 0 ? word : cur + " " + word;
            if (cur.length() > 0 && wd(p, next) > max) {
                out.add(cur.toString());
                cur = new StringBuilder(code).append(word);
            } else cur = new StringBuilder(next);
        }
        if (cur.length() > 0 || out.isEmpty()) out.add(cur.toString());
        return out;
    }

    // ------------------------------------------------------------------ input

    private void select(int i) {
        confirm.clear();
        if (tradesView) {
            if (i >= 0 && i < trades.size()) tradeSel = i;
            dirty = true;
            return;
        }
        if (i < 0 || i >= view.size()) return;
        WipeRows.Row<Item> r = view.rows().get(i);
        remember(r);
        if (r.isGroup()) {
            String id = r.wipe().id();
            if (!opened.remove(id)) opened.add(id);
        }
        dirty = true;
    }

    private void toggleTrades() {
        tradesView = !tradesView;
        confirm.clear();
        if (tradesView) {
            allTrades = store.trades();
            tradeSel = 0;
        }
        dirty = true;
    }

    private void toggleMark() {
        ShopHistory.Entry e = selected();
        ShopPlace p = e == null ? null : store.place(e.last.owner());
        if (p == null) return;
        store.toggleMark(p);
        dirty = true;
    }

    /** Leave out of prices keeps the entry recorded and listed but drops its prices from every stat; Count in prices undoes that. */
    private void toggleIgnore() {
        ShopHistory.Entry e = selected();
        if (e == null || history == null) return;
        store.ignore(e.key, !history.isIgnored(e.key));
        dirty = true;
    }

    private void delete() {
        ShopHistory.Entry e = selected();
        if (e == null || !confirm.confirm(e.key)) return;
        store.delete(e.key);
        selectedKey = null;
        dirty = true;
    }

    @Override
    public boolean click(String key, double x, double y, int button) {
        if (key.startsWith("row:")) {
            select(Integer.parseInt(key.substring(4)));
            return true;
        }
        if (key.startsWith(MARK)) {
            filter = filter.toggled(ShopMark.valueOf(key.substring(MARK.length())));
            dirty = true;
            return true;
        }
        if (key.startsWith(RANGE)) {
            ShopSettings.setGraphDays(Integer.parseInt(key.substring(RANGE.length())));
            dirty = true;
            return true;
        }
        switch (key) {
            case ListScreenParts.BUSY_KEY -> {}
            case ListScreenParts.SCOPE_KEY -> {
                StatsScope.toggle();
                combined = null;
                dirty = true;
            }
            case "clean_up" -> cleanUp.run();
            case "mark_shop" -> toggleMark();
            case "ignore" -> toggleIgnore();
            case "delete" -> delete();
            case "show_ignored" -> {
                filter = filter.withShowIgnored(!filter.showIgnored());
                dirty = true;
            }
            case "trades" -> toggleTrades();
            case "tradekind" -> {
                tradeShow = (tradeShow + 1) % 3;
                dirty = true;
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean choose(String key, int index) {
        switch (key) {
            case "cat" -> filter = filter.withCategory(index == 0 ? null : ShopCategory.values()[index - 1].name());
            case "tier" -> filter = filter.withTier(index);
            case "rarity" -> filter = filter.withRarity(index == 0 ? null : RARITIES.get(index - 1));
            case "owner" ->
                filter = filter.withOwner(index <= 0 || index >= ownerIds.size() ? null : ownerIds.get(index));
            case "kind" ->
                filter = filter.withKind(index <= 0 || index > kindIds.size() ? null : kindIds.get(index - 1));
            case "seen" -> filter = filter.withPeriod(ShopPeriod.values()[index]);
            default -> {
                return false;
            }
        }
        dirty = true;
        return true;
    }

    /** The screen forgets its selection and the Trades view; the filter stays while the game runs. */
    @Override
    public void closed() {
        history = null;
        archives.clear();
        combined = null;
        graphTrades = null;
        opened.clear();
        selectedKey = selectedWipe = null;
        selectedGroup = false;
        tradesView = false;
        tradeSel = 0;
        confirm.clear();
        dirty = true;
    }

    // ------------------------------------------------------------------ the running game's store

    /** {@link ShopLog} and the shop stores behind the screen's {@link Store}. */
    private static final class LogStore implements Store {
        @Override
        public @Nullable ShopHistory history() {
            return ShopLog.history();
        }

        @Override
        public ShopHistory archived(String wipeId, ShopHistory live) {
            ShopHistory h = ShopLog.loadArchived(Session.baseDir(), wipeId);
            h.setIgnored(live.ignored());
            return h;
        }

        @Override
        public ShopHistory all(ShopHistory live) {
            return ShopLog.loadAll(Session.baseDir(), live);
        }

        @Override
        public List<ArchiveView.Group> groups() {
            return ArchiveView.groups(Session.baseDir(), Kind.SHOPS);
        }

        @Override
        public List<ShopTrade> trades() {
            return ShopTrades.load();
        }

        @Override
        public void ignore(String key, boolean on) {
            ShopLog.ignore(key, on);
        }

        @Override
        public void delete(String key) {
            ShopLog.delete(key);
        }

        @Override
        public @Nullable ShopPlace place(String owner) {
            return ShopPlaceStore.latest(owner);
        }

        @Override
        public boolean marked(ShopPlace p) {
            return ShopMarkerStore.isMarked(p.owner(), p.world());
        }

        @Override
        public void toggleMark(ShopPlace p) {
            if (marked(p)) ShopMarkerStore.unmark(p.owner(), p.world());
            else ShopMarkerStore.mark(p, System.currentTimeMillis());
        }
    }
}
