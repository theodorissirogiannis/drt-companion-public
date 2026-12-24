package com.drtheory.companion.platform.input;

import java.util.Objects;
import net.minecraft.client.Minecraft;

/**
 * The one reader of the three polled HUD sources (scoreboard sidebar, tab-list header/footer, boss bars): each client tick
 * it takes them and dispatches a reading only when it differs from the last one dispatched, so the handlers see changes,
 * not a stream. Cost per tick: one pass over the sidebar lines and two {@code Legacy.of} conversions, a few microseconds,
 * on the main thread. {@link #reset} forgets the last readings (a new world dispatches its first ones again).
 */
public final class HudPoller {

    private static Sidebar lastSidebar;
    private static TabHeader lastTab;
    private static BossBarState lastBars;

    private HudPoller() {}

    /** Client tick: takes the sources of {@code mc} and dispatches the changed ones. */
    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        offer(Sidebar.take(mc), TabHeader.take(mc), BossBarState.take(mc));
    }

    /** Dispatches each reading that differs from the last one dispatched; a null sidebar (none shown) is forgotten. */
    static void offer(Sidebar sidebar, TabHeader tab, BossBarState bars) {
        if (!Objects.equals(sidebar, lastSidebar)) {
            lastSidebar = sidebar;
            if (sidebar != null) Inputs.dispatch(sidebar);
        }
        if (!Objects.equals(tab, lastTab)) {
            lastTab = tab;
            if (tab != null) Inputs.dispatch(tab);
        }
        if (!Objects.equals(bars, lastBars)) {
            lastBars = bars;
            if (bars != null) Inputs.dispatch(bars);
        }
    }

    /** Forgets the last readings (on disconnect). */
    public static void reset() {
        lastSidebar = null;
        lastTab = null;
        lastBars = null;
    }
}
