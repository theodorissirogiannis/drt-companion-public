package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.dialog.DialogState;
import com.drtheory.companion.platform.item.ItemSnbt;
import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The purchases and sales log, {@code drt-companion/shop_trades.jsonl}. A purchase is DR's "Buy &lt;item&gt;" dialog of a shop you have
 * just been in (a confirmation "Buy 1x<item> for N gems?", or "How many? 1 to M, at N gems each." with an amount to type), completed by
 * the {@code -NG} and {@code Transaction successful.} lines (gear never gets a {@code You bought} line; stackables get it after, which
 * stays a fallback); a sale is the green line {@code SOLD Nx '<item>' for Ng to <buyer>} the
 * seller gets. The parsing is pure (tested); {@link #onDialog} and {@link #onChat} are the hooks.
 */
public final class ShopTrades {

    /** How long a "Buy" dialog waits for its "You bought" line, and how long after leaving a shop a Buy dialog still belongs to it. */
    static final long BUY_WAIT_MS = 60_000, SHOP_GRACE_MS = 120_000;

    private static final Pattern SOLD = Pattern.compile("^SOLD (\\d+)x '(.+)' for ([\\d,]+)g to (\\S+)$");
    private static final Pattern BOUGHT = Pattern.compile("^You bought (\\d+)x(.+)\\.$");
    private static final Pattern BUY = Pattern.compile("Buy\\s+(\\d+)x\\s*([^\\n]*?)\\s+for\\s+([\\d,]+)\\s+gems?\\?");
    private static final Pattern MANY =
            Pattern.compile("How many\\?\\s*(\\d+)\\s+to\\s+(\\d+),\\s*at\\s+([\\d,]+)\\s+gems?\\s+each");
    private static final Pattern CHARGE = Pattern.compile("^-([\\d,]+)G$");
    private static final String DONE = "Transaction successful.";
    private static final Pattern ENCHANT = Pattern.compile("^\\[\\+\\d+]\\s*");

    /** How long after a {@code -NG} charge line {@code Transaction successful.} still completes the purchase. */
    static final long CHARGE_WAIT_MS = 10_000;

    /**
     * What the "Buy" dialog asked: item, amount and total price, in which shop and when. A "How many?" dialog does not know the amount
     * yet ({@code count} 0): it gives the price {@code each} and the most that can be bought, and the charge tells the amount.
     */
    record Pending(
            String item, int count, long price, String owner, String shop, String snbt, long t, long each, int max) {}

    private static Pending pending;
    private static long charge, chargeAt;

    /** A "SOLD ..." line as a sale at time {@code t}, or null when the line is none. */
    public static ShopTrade sold(String line, long t) {
        Matcher m = SOLD.matcher(line == null ? "" : line.strip());
        if (!m.matches()) return null;
        return new ShopTrade(
                t, true, m.group(2), Integer.parseInt(m.group(1)), gems(m.group(3)), m.group(4), null, null);
    }

    /** The amount, item and total price a "Buy" dialog asks about, from its title and visible text; null when it is not one. */
    static Pending asked(String title, String visible, ShopVisit shop, long t) {
        if (title == null || !title.strip().startsWith("Buy ") || shop == null || shop.owner() == null) return null;
        String text = Strip.strip(visible == null ? "" : visible);
        String item;
        int count = 0, max = 0;
        long price = 0, each = 0;
        Matcher m = BUY.matcher(text);
        if (m.find()) {
            item = m.group(2).strip();
            count = Integer.parseInt(m.group(1));
            price = gems(m.group(3));
        } else {
            Matcher many = MANY.matcher(text);
            item = PriceHelp.buyItemOf(title);
            if (item == null || !many.find()) return null;
            max = Integer.parseInt(many.group(2));
            each = gems(many.group(3));
        }
        ShopScreen.Stock st = stocked(shop, item);
        if (st == null) return null; // not an item of the shop you were just in: an NPC's dialog
        return new Pending(
                item,
                count,
                price,
                shop.owner(),
                shop.name(),
                st.stack() == null ? null : ItemSnbt.encode(st.stack()),
                t,
                each,
                max);
    }

    static ShopScreen.Stock stocked(ShopVisit shop, String item) {
        String want = bare(item);
        for (ShopScreen.Stock s : shop.stock()) if (bare(s.item().name()).equals(want)) return s;
        return null;
    }

    /** An item name for comparing: without the "[+3] " enchant prefix, colour codes and case. */
    static String bare(String name) {
        return ENCHANT.matcher(Strip.strip(name == null ? "" : name).strip())
                .replaceFirst("")
                .toLowerCase(Locale.ROOT);
    }

    /** The purchase a "You bought" line completes, or null when there is none waiting or the line is another item. */
    static ShopTrade bought(Pending p, String line, long now) {
        if (p == null || now - p.t() > BUY_WAIT_MS) return null;
        Matcher m = BOUGHT.matcher(line == null ? "" : line.strip());
        if (!m.matches() || !bare(m.group(2)).equals(bare(p.item()))) return null;
        int n = Integer.parseInt(m.group(1));
        if (p.count() > 0 ? n != p.count() : n < 1 || n > p.max()) return null;
        long total = p.count() > 0 ? p.price() : p.each() * n;
        return new ShopTrade(now, false, p.item(), n, total, p.owner(), p.shop(), p.snbt());
    }

    /** The gems a {@code -250G} line took, or 0 when the line is none. */
    static long charged(String line) {
        Matcher m = CHARGE.matcher(line == null ? "" : line.strip());
        return m.matches() ? gems(m.group(1)) : 0;
    }

    /**
     * The purchase {@code Transaction successful.} completes: the dialog's item at the amount and price that were charged just before.
     * Null when nothing was asked, the charge is not the dialog's (another transaction) or it came too late.
     */
    static ShopTrade completed(Pending p, long charge, long chargeAt, long now) {
        if (p == null || now - p.t() > BUY_WAIT_MS || charge <= 0 || now - chargeAt > CHARGE_WAIT_MS) return null;
        long count = p.count();
        if (count > 0) {
            if (charge != p.price()) return null;
        } else {
            if (p.each() <= 0 || charge % p.each() != 0) return null;
            count = charge / p.each();
            if (count < 1 || count > p.max()) return null;
        }
        return new ShopTrade(now, false, p.item(), (int) count, charge, p.owner(), p.shop(), p.snbt());
    }

    static long gems(String digits) {
        return Long.parseLong(digits.replace(",", ""));
    }

    // ------------------------------------------------------------------ hooks

    /** Dialog hook: remembers what a "Buy" dialog of a shop asked. */
    public static void onDialog(DialogState.Shown s) {
        if (!on()) return;
        long now = System.currentTimeMillis();
        Pending p = asked(s.title(), s.visible(), ShoppingModule.recentVisit(now, SHOP_GRACE_MS), now);
        if (p != null) pending = p;
    }

    /** Chat hook (a system line): files a sale or the purchase that was asked for. */
    public static void onChat(String line) {
        if (!on() || line == null) return;
        long now = System.currentTimeMillis();
        ShopTrade t = sold(line, now);
        if (t == null) {
            long c = charged(line);
            if (c > 0) {
                charge = c;
                chargeAt = now;
            } else if (DONE.equals(line.strip())) {
                t = completed(pending, charge, chargeAt, now);
                if (t != null) {
                    pending = null;
                    charge = 0;
                }
            } else {
                t = bought(pending, line, now); // the "You bought" line, when no Transaction line came
                if (t != null) pending = null;
            }
        }
        if (t != null) append(t);
    }

    private static boolean on() {
        return ShopSettings.TRADES.get() && DataDirs.of(DataLayout.SHOPPING) != null;
    }

    private static File file() {
        return new File(DataDirs.of(DataLayout.SHOPPING), "shop_trades.jsonl");
    }

    private static void append(ShopTrade t) {
        Jsonl.append(file().toPath(), t.toJson().toString());
    }

    /** The trades on disk, oldest first (read when asked: the list is small). */
    public static List<ShopTrade> load() {
        if (DataDirs.of(DataLayout.SHOPPING) == null) return List.of();
        return parse(Jsonl.lines(file().toPath()));
    }

    public static List<ShopTrade> parse(Iterable<String> lines) {
        return Jsonl.parse(lines, o -> ShopTrade.fromJson(ShopTrade.ROWS.current(o)));
    }

    private ShopTrades() {}
}
