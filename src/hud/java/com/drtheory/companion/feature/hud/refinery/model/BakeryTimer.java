package com.drtheory.companion.feature.hud.refinery.model;

import com.drtheory.companion.core.config.StateFile;
import com.drtheory.companion.core.io.Lang;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The guild village bakery's restock: Ramsay's "Bakery Merchant" screen shows {@code Restock Time: 1h 29m 59s} in an item's lore. The
 * end time is kept as {@code bakery.restockAt} (epoch ms) in the village's state file, so the timer survives a restart; a screen read
 * without the line (nothing to restock) clears it. Pure.
 */
public final class BakeryTimer {

    /** The bakery merchant's screen title. */
    public static final String TITLE = "Bakery Merchant";

    static final String KEY = "bakery.restockAt";
    private static final Pattern RESTOCK = Pattern.compile("^Restock Time:\\s*(.+)$");

    private final StateFile state;

    public BakeryTimer(StateFile state) {
        this.state = state;
    }

    /** The restock time a lore line gives ({@code Restock Time: 1h 29m 59s}, colour codes stripped), or -1. */
    public static long restockMs(List<String> lore) {
        for (String l : lore) {
            Matcher m = RESTOCK.matcher(RefineryText.clean(l).trim());
            if (m.matches()) {
                long ms = RefineryText.durationMs(m.group(1));
                if (ms > 0) return ms;
            }
        }
        return -1;
    }

    /** What one read of the bakery screen found: the restock time left ({@code ms}), or -1 when no item showed one. */
    public void onScreen(long ms, long now) {
        if (ms > 0) state.setString(KEY, Long.toString(now + ms));
        else state.setString(KEY, "");
    }

    /** When the stock comes back (epoch ms), or 0 when not known. */
    public long restockAt() {
        try {
            String v = state.getString(KEY, "");
            return v.isEmpty() ? 0 : Long.parseLong(v);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** The block's line: "Restock in 1h 29m", "Restocked ✓" once the time passed, or null with no timer. */
    public @Nullable String line(long now) {
        long at = restockAt();
        if (at <= 0) return null;
        return at > now
                ? Lang.get("drtcompanion.bakery.restock", RefineryLines.duration(at - now))
                : "§a" + Lang.get("drtcompanion.bakery.restocked");
    }
}
