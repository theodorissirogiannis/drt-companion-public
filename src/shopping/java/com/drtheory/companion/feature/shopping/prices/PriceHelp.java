package com.drtheory.companion.feature.shopping.prices;

import com.drtheory.companion.api.v0.ui.CanvasDraw;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.shopping.ShopHistory;
import com.drtheory.companion.feature.shopping.ShopItem;
import com.drtheory.companion.feature.shopping.ShopLog;
import com.drtheory.companion.feature.shopping.ShopMadeFrom;
import com.drtheory.companion.feature.shopping.ShopPeriod;
import com.drtheory.companion.feature.shopping.ShopRow;
import com.drtheory.companion.feature.shopping.ShopScreen;
import com.drtheory.companion.feature.shopping.ShopSettings;
import com.drtheory.companion.feature.shopping.ShopStats;
import com.drtheory.companion.feature.shopping.ShopTrade;
import com.drtheory.companion.feature.shopping.ShopTrades;
import com.drtheory.companion.feature.shopping.ShopVisit;
import com.drtheory.companion.feature.shopping.ShoppingModule;
import com.drtheory.companion.feature.shopping.ShoppingSidePanel;
import com.drtheory.companion.feature.shopping.ShopsScreen;
import com.drtheory.companion.feature.shopping.prices.api.ShopPriceSeries;
import com.drtheory.companion.platform.dialog.DialogState;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.ui.CoreTokens;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The box under the input of DR's "Price" dialog (the one that asks the gem price of one item when you put it in stock) and under
 * the "Buy &lt;item&gt;" dialogs of a player shop: the lowest, median and highest price of the same kind of item among the shops you have seen
 * (for the Shops tab's Seen period), and a scrollable list of the items those prices come from. The kind of gear is its type (sword, axe,
 * helmet...), tier and rarity only, never the name, the plus or the marks; stackables match on the item itself (see
 * {@link ShopHistory#sameKind}). With more than {@value #LIST_ALL} items the list shows the lowest, the middle and the highest
 * {@value #SECTION}. The lines and the node model are pure (tested); the host docks the box beside the dialog and draws it.
 */
public final class PriceHelp {

    static final String TITLE = "Price";
    /** Up to this many items are listed whole; above it the lowest, the middle and the highest {@link #SECTION}. */
    static final int LIST_ALL = 15, SECTION = 5;
    /** The graph under the numbers: the last 7 days in 12 hour steps. */
    static final int GRAPH_DAYS = 7, GRAPH_STEP_HOURS = 12;

    private static final Pattern ITEM = Pattern.compile("The gem price of one (.+)\\.");
    private static final String SECTION_MARK = "\u0001";
    private static final int LINE = 10;

    /** What the box shows: the fixed lines (kind, Lowest / Median / Highest / Seen) and the scrolling list of items. Section titles in the list start with {@link #SECTION_MARK}. */
    public record Box(List<String> head, List<Line> lines, ShopPriceSeries.Series graph, List<String> madeFrom) {
        /** A box without a graph or a "made from" section. */
        Box(List<String> head, List<Line> lines) {
            this(head, lines, null, List.of());
        }

        /** A box without a "made from" section. */
        Box(List<String> head, List<Line> lines, ShopPriceSeries.Series graph) {
            this(head, lines, graph, List.of());
        }

        /** The fixed lines the box takes above the list: the head and the graph (as lines of {@link #LINE} px). */
        int headLines() {
            return head.size()
                    + madeFrom.size()
                    + (graph == null ? 0 : (PriceGraph.heightOf(graph, LINE) + LINE - 1) / LINE);
        }

        /** The list's texts. */
        public List<String> items() {
            return lines.stream().map(Line::text).toList();
        }
    }

    /** One line of the list: its text and, for an item, the item's stack as SNBT (null for a section title) to show its full tooltip on hover. */
    public record Line(String text, String snbt) {}

    /** The item a Price dialog's text names, or null. */
    static String itemOf(String visible) {
        if (visible == null) return null;
        Matcher m = ITEM.matcher(Strip.strip(visible));
        return m.find() ? m.group(1).strip() : null;
    }

    /** The item a "Buy &lt;item&gt;" dialog's title names ("Buy [+3] Name" -> "[+3] Name"), or null when the title is not one. */
    public static String buyItemOf(String title) {
        if (title == null) return null;
        String t = Strip.strip(title).strip();
        if (!t.startsWith("Buy ") || t.length() <= 4 || t.startsWith("Buy a ")) return null;
        return t.substring(4).strip();
    }

    /**
     * The kind to look up for the item the dialog names: the stack's own item when it is known (the inventory item being priced, the
     * shop's stock item being bought), else the most recently seen item of {@code history} with that name; null when neither exists.
     */
    public static ShopRow refFor(String item, ShopItem actual, ShopHistory history) {
        if (actual != null) return ShopHistory.probe(actual);
        if (history == null || item == null) return null;
        ShopHistory.Entry ref = null;
        String want = ShopTrades.bare(item);
        for (ShopHistory.Entry e : history.entries().values()) {
            if (e.last == null
                    || history.isIgnored(e.key)
                    || !ShopTrades.bare(e.last.name()).equals(want)) continue;
            if (ref == null || e.lastSeen > ref.lastSeen) ref = e;
        }
        return ref == null ? null : ref.last;
    }

    /** The box's content for {@code ref}'s kind (see {@link #refFor}); only notes when the history is still loading or nothing matches. */
    public static Box box(ShopRow ref, ShopHistory history, ShopPeriod period, long now) {
        return box(ref, history, period, now, List.of(), ZoneId.systemDefault());
    }

    /** {@link #box(ShopRow, ShopHistory, ShopPeriod, long)} with the graph of the last {@value #GRAPH_DAYS} days in {@value #GRAPH_STEP_HOURS} hour steps, your {@code trades} as dots. */
    static Box box(ShopRow ref, ShopHistory history, ShopPeriod period, long now, List<ShopTrade> trades, ZoneId zone) {
        List<String> head = new ArrayList<>();
        head.add("§7Prices seen, " + period.label.toLowerCase(Locale.ROOT));
        if (history == null) {
            head.add("§8Still reading the shop history");
            return new Box(head, List.of());
        }
        if (ref == null) {
            head.add("§8No similar item seen yet");
            return new Box(head, List.of());
        }
        List<ShopHistory.Sample> samples = history.similarSamples(ref, period.since(now));
        head.add("§f" + ShopHistory.kindText(ref));
        List<Integer> prices = new ArrayList<>();
        for (ShopHistory.Sample s : samples) prices.add(s.price());
        for (String[] r : ShopStats.of(prices).rows())
            head.add("§7" + r[0] + " " + (r[1].endsWith("g") ? "§a" : "§f") + r[1]);
        ShopPriceSeries.Series graph =
                ShopPriceSeries.of(history, ref, trades, tradeMatcher(ref), now, GRAPH_DAYS, GRAPH_STEP_HOURS, zone);
        return new Box(head, lines(samples), graph, ShopMadeFrom.lines(ref, history, period.since(now)));
    }

    /** Whether a trade is of {@code ref}'s kind: a stackable by its bare item name, a unique item by its stack (a trade without one is skipped). */
    public static Predicate<ShopTrade> tradeMatcher(ShopRow ref) {
        if (ref.uniqueId() == null) {
            String want = ShopTrades.bare(ref.name());
            return t -> ShopTrades.bare(t.item()).equals(want);
        }
        return t -> {
            if (t.snbt() == null) return false;
            try {
                ShopItem it = ShopItem.of(ItemSnbt.decode(t.snbt()));
                return it != null && ShopHistory.sameKind(ref, ShopHistory.probe(it));
            } catch (RuntimeException e) {
                return false;
            }
        };
    }

    /** The list of the samples (lowest price first): all up to {@link #LIST_ALL}, else the lowest, middle and highest {@link #SECTION} under titles. */
    public static List<String> items(List<ShopHistory.Sample> s) {
        return lines(s).stream().map(Line::text).toList();
    }

    /** {@link #items} with each item's stack for the hover tooltip. */
    public static List<Line> lines(List<ShopHistory.Sample> s) {
        List<Line> out = new ArrayList<>();
        int n = s.size();
        if (n == 0) return out;
        if (n <= LIST_ALL) {
            out.add(title("Used for the prices (" + n + ")"));
            for (ShopHistory.Sample x : s) out.add(item(x));
            return out;
        }
        int mid = (n - SECTION) / 2;
        out.add(title("Lowest " + SECTION + " of " + n));
        for (int i = 0; i < SECTION; i++) out.add(item(s.get(i)));
        out.add(title("Middle " + SECTION));
        for (int i = mid; i < mid + SECTION; i++) out.add(item(s.get(i)));
        out.add(title("Highest " + SECTION));
        for (int i = n - SECTION; i < n; i++) out.add(item(s.get(i)));
        return out;
    }

    private static Line title(String text) {
        return new Line(SECTION_MARK + text, null);
    }

    private static Line item(ShopHistory.Sample x) {
        return new Line("§a" + String.format(Locale.ROOT, "%,d", x.price()) + "g §7" + x.name(), x.snbt());
    }

    // ------------------------------------------------------------------ the panel

    private static final Id PRICES = Id.of("shopping", "pricehelp");
    /** Width of a list row's canvas, and the icon's size. */
    static final int ROW_W = 150, ICON = 9;
    /** The list shows at least this many rows. */
    static final int MIN_ROWS = 4;

    private static int scroll;
    private static int maxScroll;
    private static long cachedSeq = Long.MIN_VALUE;
    private static ShopPeriod cachedPeriod;
    private static ShopHistory cachedHistory;
    private static Box cached;
    static final Map<String, ItemStack> STACKS = new HashMap<>();

    /** The box beside DR's Price dialog and the Buy dialogs: docked by the host, scrolled by the wheel over it. */
    public static UiContribution contribution() {
        return UiContribution.of(
                        PRICES,
                        UiSurface.SCREEN_SIDE,
                        UiAnchor.at(UiAnchor.Edge.TOP_LEFT),
                        2,
                        () -> panel(Minecraft.getInstance().gui.screen()))
                .onScreens(PriceHelp::applies)
                .withInput(input());
    }

    /** Whether the box docks to {@code s}: DR's Price dialog or a "Buy ..." dialog. */
    static boolean applies(Screen s) {
        return s instanceof DialogScreen<?>
                && (DialogState.on(s, TITLE::equals) != null || DialogState.on(s, t -> t.startsWith("Buy ")) != null);
    }

    /** The wheel over the box moves the list; ignored once the module is switched off. */
    static UiInput input() {
        return new UiInput() {
            @Override
            public boolean scroll(String key, double x, double y, double amount) {
                // Nothing to scroll: the wheel goes on to the host's own scrolling of a panel taller than its room.
                if (!ShoppingModule.enabled() || maxScroll <= 0) return false;
                scroll = Math.max(0, scroll - (int) Math.signum(amount));
                return true;
            }
        };
    }

    private static @Nullable UiNode panel(@Nullable Screen s) {
        maxScroll = 0;
        if (s == null || !ShopSettings.PRICE_HELP.get() || !ShoppingModule.enabled() || !applies(s)) return null;
        Box b = boxFor(s);
        if (b == null) return null;
        int rows = rowsFor(s.height, b.headLines(), b.lines().size());
        limit(b.lines().size(), rows);
        return panel(b, scroll, rows);
    }

    /** How many list rows fit under {@code head} lines on a screen {@code screenH} tall (DR's buttons sit at the bottom). */
    static int rowsFor(int screenH, int head, int total) {
        int fit = (screenH - 90 - head * LINE) / LINE;
        return Math.min(total, Math.max(fit, MIN_ROWS));
    }

    /** The list shows {@code rows} of {@code total} rows: keeps the offset inside it and records how far the wheel can go. */
    static void limit(int total, int rows) {
        maxScroll = Math.max(0, total - rows);
        scroll = clampScroll(scroll, total, rows);
    }

    /** The first list row shown. */
    static int offset() {
        return scroll;
    }

    static int clampScroll(int scroll, int total, int rows) {
        return Math.max(0, Math.min(scroll, total - rows));
    }

    /** The box as nodes: the head lines, then {@code rows} list rows from {@code scroll}, then a note when more are hidden. */
    static UiNode panel(Box b, int scroll, int rows) {
        List<UiNode> c = new ArrayList<>();
        for (String h : b.head()) c.add(UiNode.Line.of(h, ""));
        if (b.graph() != null) c.add(PriceGraph.node("graph", b.graph(), ROW_W));
        for (String m : b.madeFrom()) c.add(UiNode.Line.of(m, ""));
        int total = b.lines().size();
        for (int i = scroll; i < Math.min(total, scroll + rows); i++)
            c.add(row(i, b.lines().get(i)));
        if (total > rows)
            c.add(UiNode.Line.of(
                    "§8scroll for more (" + (scroll + 1) + "-" + (scroll + rows) + " of " + total + ")", ""));
        return new UiNode.Panel(null, c);
    }

    private static UiNode row(int index, Line l) {
        boolean title = l.text().startsWith(SECTION_MARK);
        String shown = title ? "§e" + l.text().substring(1) : l.text();
        int indent = l.snbt() == null ? 0 : ICON + 2;
        return new UiNode.Canvas("row:" + index, ROW_W, LINE, CanvasDraw.hover((p, w, h, pt, mx, my) -> {
            if (l.snbt() != null) {
                ItemStack st = STACKS.computeIfAbsent(l.snbt(), ItemSnbt::decode);
                if (!st.isEmpty()) {
                    p.pushPose();
                    p.scale(ICON / 16F, ICON / 16F);
                    p.stack(st, 0, 0);
                    p.popPose();
                    if (mx >= 0 && mx < w && my >= 0 && my < h)
                        p.stackTooltip(st, mx, my); // the full item tooltip, as in the Shops tab
                }
            }
            p.text(ShoppingSidePanel.fit(p, shown, w - indent), indent, 1, CoreTokens.TEXT);
        }));
    }

    /** What the open dialog's box shows, from the cache while the dialog, period and history are the same; null for an NPC's Buy dialog. */
    private static @Nullable Box boxFor(Screen s) {
        DialogState.Shown price = DialogState.on(s, TITLE::equals);
        DialogState.Shown buy = price != null ? null : DialogState.on(s, t -> t.startsWith("Buy "));
        DialogState.Shown d = price != null ? price : buy;
        if (d == null) return null;
        long now = System.currentTimeMillis();
        ShopHistory history = ShopLog.history();
        ShopPeriod period = ShopsScreen.period();
        if (cachedSeq != d.seq() || cachedPeriod != period || cachedHistory != history) {
            ShopRow ref = wanted(price, buy, now);
            cached = ref == null && buy != null
                    ? null
                    : box(ref, history, period, now, ShopTrades.load(), ZoneId.systemDefault());
            cachedSeq = d.seq();
            cachedPeriod = period;
            cachedHistory = history;
            scroll = 0;
            STACKS.clear();
        }
        return cached;
    }

    /** The kind the open dialog asks about, or null (no item found; an NPC's Buy dialog). */
    private static ShopRow wanted(DialogState.Shown price, DialogState.Shown buy, long now) {
        if (price != null) {
            String name = itemOf(price.visible());
            return name == null ? null : refFor(name, inventoryItem(ShopTrades.bare(name)), ShopLog.history());
        }
        String name = buyItemOf(buy.title());
        ShopVisit v = ShoppingModule.recentVisit(now, ShopTrades.SHOP_GRACE_MS);
        if (name == null || v == null) return null;
        ShopScreen.Stock st = ShopTrades.stocked(v, name);
        return st == null ? null : refFor(name, st.item(), ShopLog.history());
    }

    private static ShopItem inventoryItem(String bare) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return null;
        ShopItem it = match(mc.player.containerMenu.getCarried(), bare);
        for (int i = 0; it == null && i < mc.player.getInventory().getContainerSize(); i++)
            it = match(mc.player.getInventory().getItem(i), bare);
        for (Slot sl : mc.player.containerMenu.slots) {
            if (it != null) break;
            it = match(sl.getItem(), bare);
        }
        return it;
    }

    private static ShopItem match(ItemStack st, String bare) {
        if (st == null || st.isEmpty()) return null;
        ShopItem it = ShopItem.of(st);
        return it != null && ShopTrades.bare(it.name()).equals(bare) ? it : null;
    }

    private PriceHelp() {}
}
