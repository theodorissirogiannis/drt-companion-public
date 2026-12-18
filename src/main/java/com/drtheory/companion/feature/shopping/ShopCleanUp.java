package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.io.AtomicFiles;
import com.drtheory.companion.core.io.Jsonl;
import com.drtheory.companion.core.io.JsonlPrune;
import com.drtheory.companion.ui.CleanUpTarget;
import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Shops tab's clean-up ({@link com.drtheory.companion.ui.CleanUpScreen}): the seen-items history ({@code shops.jsonl} with its
 * {@code shops_seen.json} index) and the trades ({@code shop_trades.jsonl}). An item goes when it was last seen before the cut-off, with
 * all its rows. The player's own choices are never touched: shop flags, markers, the ignore list and the recorded shop places. The
 * loaded history is read again from the files afterwards.
 */
public final class ShopCleanUp implements CleanUpTarget {

    private static final String ITEMS = "shops.jsonl", SEEN = "shops_seen.json", TRADES = "shop_trades.jsonl";

    @Override
    public String title() {
        return "Clean up Shops";
    }

    @Override
    public String noun() {
        return "items and trades";
    }

    @Override
    public String keeps() {
        return "Your flags, markers, ignored items and shop places are kept.";
    }

    private static ShopHistory read() {
        File items = ShopLog.fileOrNull(ITEMS), seen = ShopLog.fileOrNull(SEEN);
        if (items == null) return new ShopHistory();
        Map<String, Long> index = seen != null && seen.isFile()
                ? ShopLog.parseSeen(String.join("", Jsonl.lines(seen.toPath())))
                : new HashMap<>();
        return ShopHistory.build(ShopLog.parse(Jsonl.lines(items.toPath())), index);
    }

    @Override
    public Summary summary() {
        File items = ShopLog.fileOrNull(ITEMS), seen = ShopLog.fileOrNull(SEEN), trades = ShopLog.fileOrNull(TRADES);
        if (items == null) return new Summary(0, 0, 0);
        ShopHistory h = read();
        JsonlPrune.Summary t = JsonlPrune.summary(trades);
        long oldest = t.oldestMs();
        for (ShopHistory.Entry e : h.entries().values())
            if (e.lastSeen > 0 && (oldest == 0 || e.lastSeen < oldest)) oldest = e.lastSeen;
        long bytes = size(items) + size(seen) + t.bytes();
        return new Summary(bytes, h.entries().size() + t.rows(), oldest);
    }

    private static long size(File f) {
        return f != null && f.isFile() ? f.length() : 0;
    }

    @Override
    public int deleteOlderThan(long cutoffMs) {
        File items = ShopLog.fileOrNull(ITEMS);
        if (items == null) return 0;
        Set<String> gone = new HashSet<>();
        for (ShopHistory.Entry e : read().entries().values()) if (e.lastSeen < cutoffMs) gone.add(e.key);
        int n = gone.size();
        if (!gone.isEmpty()) removeItems(gone);
        n += JsonlPrune.removeOlder(ShopLog.fileOrNull(TRADES), cutoffMs);
        ShopLog.reload();
        return n;
    }

    @Override
    public int deleteAll() {
        File items = ShopLog.fileOrNull(ITEMS);
        if (items == null) return 0;
        int n = read().entries().size();
        JsonlPrune.removeAll(items);
        File seen = ShopLog.fileOrNull(SEEN);
        if (seen != null) AtomicFiles.tryWrite(seen, "{}");
        n += JsonlPrune.removeAll(ShopLog.fileOrNull(TRADES));
        ShopLog.reload();
        return n;
    }

    /** Takes the items with these history keys out of the log and the last-seen index. */
    private static void removeItems(Set<String> keys) {
        Jsonl.rewrite(ShopLog.fileOrNull(ITEMS), lines -> {
            lines.removeIf(line -> ShopLog.parse(List.of(line)).stream().anyMatch(r -> keys.contains(r.key())));
            return lines;
        });
        File seen = ShopLog.fileOrNull(SEEN);
        if (seen == null || !seen.isFile()) return;
        Map<String, Long> index = new HashMap<>(ShopLog.parseSeen(String.join("", Jsonl.lines(seen.toPath()))));
        index.keySet().removeAll(keys);
        AtomicFiles.tryWrite(seen, ShopLog.seenJson(index));
    }
}
