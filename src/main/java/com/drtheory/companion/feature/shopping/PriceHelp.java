package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.smith.DialogState;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.PanelLayer;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The box under the input of DR's "Price" dialog (the one that asks the gem price of one item when you put it in stock) and under
 * the "Buy &lt;item&gt;" dialogs of a player shop: the lowest, median and highest price of the same kind of item among the shops you have seen
 * (for the Shops tab's Seen period), and a scrollable list of the items those prices come from. The kind of gear is its type (sword, axe,
 * helmet...), tier and rarity only, never the name, the plus or the marks; stackables match on the item itself (see
 * {@link ShopHistory#sameKind}). With more than {@value #LIST_ALL} items the list shows the lowest, the middle and the highest
 * {@value #SECTION}. The lines are pure (tested); the drawing only places them.
 */
public final class PriceHelp {

    static final String TITLE = "Price";
    /** Up to this many items are listed whole; above it the lowest, the middle and the highest {@link #SECTION}. */
    static final int LIST_ALL = 15, SECTION = 5;

    private static final Pattern ITEM = Pattern.compile("The gem price of one (.+)\\.");
    private static final String SECTION_MARK = "\u0001";
    private static final int PAD = 4, GAP = 6, LINE = 10, MIN_W = 190;

    /** What the box shows: the fixed lines (kind, Lowest / Median / Highest / Seen) and the scrolling list of items. Section titles in the list start with {@link #SECTION_MARK}. */
    record Box(List<String> head, List<Line> lines) {
        /** The list's texts. */
        List<String> items() {
            return lines.stream().map(Line::text).toList();
        }
    }

    /** One line of the list: its text and, for an item, the item's stack as SNBT (null for a section title) to show its full tooltip on hover. */
    record Line(String text, String snbt) {}

    /** The item a Price dialog's text names, or null. */
    static String itemOf(String visible) {
        if (visible == null) return null;
        Matcher m = ITEM.matcher(Strip.strip(visible));
        return m.find() ? m.group(1).strip() : null;
    }

    /** The item a "Buy &lt;item&gt;" dialog's title names ("Buy [+3] Name" -> "[+3] Name"), or null when the title is not one. */
    static String buyItemOf(String title) {
        if (title == null) return null;
        String t = Strip.strip(title).strip();
        if (!t.startsWith("Buy ") || t.length() <= 4 || t.startsWith("Buy a ")) return null;
        return t.substring(4).strip();
    }

    /**
     * The kind to look up for the item the dialog names: the stack's own item when it is known (the inventory item being priced, the
     * shop's stock item being bought), else the most recently seen item of {@code history} with that name; null when neither exists.
     */
    static ShopRow refFor(String item, ShopItem actual, ShopHistory history) {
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
    static Box box(ShopRow ref, ShopHistory history, ShopPeriod period, long now) {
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
        return new Box(head, lines(samples));
    }

    /** The list of the samples (lowest price first): all up to {@link #LIST_ALL}, else the lowest, middle and highest {@link #SECTION} under titles. */
    static List<String> items(List<ShopHistory.Sample> s) {
        return lines(s).stream().map(Line::text).toList();
    }

    /** {@link #items} with each item's stack for the hover tooltip. */
    static List<Line> lines(List<ShopHistory.Sample> s) {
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

    // ------------------------------------------------------------------ drawing

    /** The box on screen last frame ({@code x, y, w, h}), for the mouse wheel; null when none is shown. */
    private static int[] rect;

    private static int scroll;
    private static long cachedSeq = Long.MIN_VALUE;
    private static ShopPeriod cachedPeriod;
    private static ShopHistory cachedHistory;
    private static Box cached;

    public static void attach(Screen s) {
        PanelLayer.set(
                s, "pricehelp", (sc, g, mx, my, pt) -> render(sc, g, mx, my)); // drawn before the screen's tooltip pass
        ScreenMouseEvents.allowMouseScroll(s).register((sc, mx, my, sx, sy) -> {
            int[] r = rect;
            if (r == null || mx < r[0] || mx >= r[0] + r[2] || my < r[1] || my >= r[1] + r[3]) return true;
            scroll = Math.max(0, scroll - (int) Math.signum(sy));
            return false;
        });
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

    private static void render(Screen s, GuiGraphicsExtractor g, int mx, int my) {
        rect = null;
        if (!Settings.SHOP_PRICE_HELP.get() || !ShoppingModule.enabled()) return;
        DialogState.Shown price = DialogState.on(s, TITLE::equals);
        DialogState.Shown buy = price != null ? null : DialogState.on(s, t -> t.startsWith("Buy "));
        DialogState.Shown d = price != null ? price : buy;
        if (d == null) return;
        long now = System.currentTimeMillis();
        ShopHistory history = ShopLog.history();
        ShopPeriod period = GuiShops.period();
        if (cachedSeq != d.seq() || cachedPeriod != period || cachedHistory != history) {
            ShopRow ref = wanted(price, buy, now);
            cached = ref == null && buy != null
                    ? null
                    : box(ref, history, period, now); // no box for an NPC's Buy dialog
            cachedSeq = d.seq();
            cachedPeriod = period;
            cachedHistory = history;
            scroll = 0;
        }
        Box b = cached;
        if (b == null) return;
        Font font = Minecraft.getInstance().font;
        int[] at = DialogState.below(s);
        int w = MIN_W;
        for (String l : b.head()) w = Math.max(w, font.width(Strip.strip(l)) + 2 * PAD);
        w = Math.min(w, s.width - 8);
        int x = at == null ? s.width / 2 - w / 2 : at[0] >= 0 ? at[0] : (at[2] + at[3]) / 2 - w / 2;
        x = Math.max(4, Math.min(x, s.width - w - 4));
        int y = (at == null ? s.height / 2 : at[1]) + GAP; // below the input box
        int headH = b.head().size() * LINE + 2 * PAD;
        int total = b.lines().size();
        int rows = Math.max(0, Math.min(total, (s.height - 34 - y - headH) / LINE)); // DR's buttons sit at the bottom
        rows = Math.min(total, Math.max(rows, 4));
        int h = headH + rows * LINE;
        if (y + h > s.height - 2) y = Math.max(2, s.height - 2 - h);
        scroll = Math.max(0, Math.min(scroll, total - rows));
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFFFFD34D);
        g.fill(x, y, x + w, y + h, Theme.BG);
        for (int i = 0; i < b.head().size(); i++)
            g.text(font, b.head().get(i), x + PAD, y + PAD + i * LINE, Theme.TEXT, true);
        int ly = y + PAD + b.head().size() * LINE, textW = w - 2 * PAD - 4;
        ItemStack hovered = ItemStack.EMPTY;
        for (int i = 0; i < rows; i++) {
            Line l = b.lines().get(scroll + i);
            String shown = l.text().startsWith(SECTION_MARK) ? "§e" + l.text().substring(1) : l.text();
            g.text(font, FitText.cut(font, shown, textW), x + PAD, ly + i * LINE, Theme.TEXT, true);
            if (l.snbt() != null && mx >= x && mx < x + w && my >= ly + i * LINE && my < ly + (i + 1) * LINE)
                hovered = ItemSnbt.decode(l.snbt());
        }
        if (!hovered.isEmpty())
            g.setTooltipForNextFrame(font, hovered, mx, my); // the item's full tooltip, as in the Shops tab
        if (total > rows && rows > 0) { // a slim scroll bar on the right edge
            int barH = Math.max(6, rows * LINE * rows / total);
            int barY = ly + (rows * LINE - barH) * scroll / Math.max(1, total - rows);
            g.fill(x + w - 3, ly, x + w - 1, ly + rows * LINE, 0x55FFFFFF);
            g.fill(x + w - 3, barY, x + w - 1, barY + barH, 0xFFFFD34D);
        }
        rect = new int[] {x, y, w, h};
    }

    private PriceHelp() {}
}
