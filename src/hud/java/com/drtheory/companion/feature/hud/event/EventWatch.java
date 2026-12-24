package com.drtheory.companion.feature.hud.event;

import com.drtheory.companion.core.diag.ChannelRow;
import com.drtheory.companion.core.diag.Channels;
import com.drtheory.companion.core.domain.TextHover;
import com.drtheory.companion.core.domain.worldevent.Conquest;
import com.drtheory.companion.core.domain.worldevent.EventText;
import com.drtheory.companion.core.domain.worldevent.HotZone;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import com.drtheory.companion.platform.hudtext.PlayerArea;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import com.drtheory.companion.platform.input.TabHeader;
import com.drtheory.companion.platform.session.Session;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Feeds the hot-zone and conquest trackers (the {@code event} module's reader) from the game: the tab-list header once a second, DR's objectives panel, chat lines, and tells
 * them when the world changes (the level object is replaced: join, disconnect, dimension change). Also writes the {@code conquest} /
 * {@code hot_zone} debug rows to hud.jsonl (raw texts, once per change) so a capture shows the real format of what DR sends.
 */
public final class EventWatch {

    private static Object level;
    private static long tabRead;
    private static Supplier<String> playerArea = () -> "";
    private static volatile TabHeader latestTab;
    private static DrPanels.@Nullable Panel lastPanel;
    private static String lastBossBar = "";
    private static final Map<String, String> LOGGED = new HashMap<>();

    /** On disconnect: forgets the last panel and the logged texts (the next header read sets them again). */
    public static void reset() {
        tabRead = 0;
        latestTab = null;
        lastPanel = null;
        lastBossBar = "";
        LOGGED.clear();
    }

    /** The raw text of the last conquest boss bar the module was told of ({@code ConquestBarSeen}), "" when none. */
    static String lastBossBar() {
        return lastBossBar;
    }

    /** The newest tab-list reading ({@code HudPoller} dispatches it on change); read at the tick's own one-second cadence. */
    public static void onTabHeader(TabHeader t) {
        latestTab = t;
    }

    /** Client tick. */
    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        onPanel(DrBarsState.panel(), now);
        if (mc.level != level) {
            level = mc.level;
            HotZone.worldChanged(now);
            Conquest.live().worldChanged(now);
            LOGGED.clear();
        }
        if (mc.player == null || now - tabRead < 1000L) return;
        tabRead = now;
        TabHeader tab = latestTab;
        Component header = tab == null ? null : tab.headerText();
        if (header == null) return;
        String text = header.getString();
        HotZone.Reading hot = HotZone.parse(text);
        if (HotZone.seen(hot, now) && Channels.EVENTS.on()) {
            Channels.EVENTS.write(new ChannelRow.Hud(Session.baseRow("hot_zone")
                    .put("region", hot == null ? "" : hot.region())
                    .put("secondsLeft", hot == null ? 0 : hot.seconds())
                    .put("active", hot != null)
                    .put("playerArea", playerArea.get())));
        }
        boolean changed = Conquest.live().onHeader(text, now);
        if (Conquest.mentions(text)) {
            String plain = EventText.plain(text);
            int at = plain.toLowerCase(Locale.ROOT).indexOf("conquest");
            log("tab", plain.substring(Math.max(0, at - 4), Math.min(plain.length(), at + 80)), now);
        } else if (changed) {
            log("tab", "", now);
        }
    }

    /** DR's objectives panel of this frame (null = none): the hot zone and conquest entries it holds are exact readings. */
    public static void onPanel(DrPanels.@Nullable Panel pn, long now) {
        if (pn == lastPanel) return;
        lastPanel = pn;
        if (pn == null || !pn.objectives) return;
        for (DrPanels.Objective o : pn.goals) {
            List<String> t = o.texts();
            Object[] hot = EventText.entry(t, "Hot Zone");
            if (hot != null) HotZone.seenPanel((String) hot[0], (Long) hot[1], now);
            Object[] con = Conquest.parsePanel(t);
            if (con != null) Conquest.live().onPanel((String) con[0], (Long) con[1], now);
            for (String s : t)
                if (Conquest.mentions(s)) {
                    log("panel", String.join(" | ", t), now);
                    break;
                }
        }
    }

    /** One chat line (colour codes removed). */
    public static void onChat(String clean) {
        onChat(clean, List.of());
    }

    /** One chat line with its show_text hovers (the conquest leaderboard's per-guild players). */
    public static void onChat(String clean, List<TextHover> hovers) {
        Conquest.live().onPoints(clean);
        if (!Conquest.mentions(clean)) return;
        long now = System.currentTimeMillis();
        Conquest.live().onChat(clean, hovers, now);
        log("chat", clean, now);
    }

    /** Where the player is (the boss-bar area, "" when unknown), for the hot-zone debug row; set by the module from the host's {@link PlayerArea}. */
    public static void playerArea(Supplier<String> area) {
        playerArea = area;
    }

    /** A boss bar whose text mentions a conquest (it stays vanilla's): only logged. */
    public static void onBossBar(String raw) {
        lastBossBar = raw;
        log("bossbar", raw, System.currentTimeMillis());
    }

    /** One {@code conquest} debug row per change of a source's raw text. */
    private static void log(String source, String raw, long now) {
        if (!Channels.EVENTS.on() || raw.equals(LOGGED.get(source))) return;
        LOGGED.put(source, raw);
        Conquest.State st = Conquest.live().state(now);
        Json row = Session.baseRow("conquest")
                .put("source", source)
                .put("raw", raw)
                .put("active", st != null);
        if (st != null)
            row.put("name", st.name())
                    .put("near", st.near() == null ? "" : st.near())
                    .put("secondsLeft", st.endsAt() > 0 ? Math.max(0, (st.endsAt() - now) / 1000L) : 0L)
                    .put("upcoming", st.upcoming())
                    .put("estimated", st.estimated())
                    .put("leaderboard", st.board().size());
        Channels.EVENTS.write(new ChannelRow.Hud(row));
    }

    private EventWatch() {}
}
