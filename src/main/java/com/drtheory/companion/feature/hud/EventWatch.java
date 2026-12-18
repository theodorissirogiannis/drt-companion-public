package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.feature.debug.DebugLogger;
import com.drtheory.companion.feature.debug.DebugStreams;
import com.drtheory.companion.feature.debug.DebugStreams.Stream;
import com.drtheory.companion.feature.event.Conquest;
import com.drtheory.companion.feature.event.EventText;
import com.drtheory.companion.feature.event.HotZone;
import com.drtheory.companion.feature.hud.parse.DrPanels;
import com.drtheory.companion.platform.TabList;
import com.drtheory.companion.platform.session.Session;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Feeds the hot-zone and conquest trackers from the game: the tab-list header once a second, DR's objectives panel, chat lines, and tells
 * them when the world changes (the level object is replaced: join, disconnect, dimension change). Also writes the {@code conquest} /
 * {@code hot_zone} debug rows to hud.jsonl (raw texts, once per change) so a capture shows the real format of what DR sends.
 */
public final class EventWatch {

    private static Object level;
    private static long tabRead;
    private static String guild;
    private static DrPanels.Panel lastPanel;
    private static final Map<String, String> LOGGED = new HashMap<>();

    /** On disconnect: forgets the guild tag, the last panel and the logged texts (the next header read sets them again). */
    public static void reset() {
        tabRead = 0;
        guild = null;
        lastPanel = null;
        LOGGED.clear();
        TierLockLive.reset();
        HeadhunterCoins.reset();
    }

    /** The player's guild tag from the tab header, or null. */
    public static String guild() {
        return guild;
    }

    /** Client tick. */
    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (mc.level != level) {
            level = mc.level;
            HotZone.worldChanged(now);
            Conquest.live().worldChanged(now);
            LOGGED.clear();
        }
        if (mc.player != null) {
            TierLockLive.tick(mc.player.getUUID());
            TierLockLive.onLevel(BossBars.tabLevel());
        }
        HeadhunterCoins.tick(mc);
        if (mc.player == null || now - tabRead < 1000L) return;
        tabRead = now;
        Component header = TabList.header(mc);
        if (header == null) return;
        String text = header.getString();
        HotZone.Reading hot = HotZone.parse(text);
        if (HotZone.seen(hot, now) && DebugStreams.on(Stream.EVENTS)) {
            BossBars.Player pl = BossBars.player();
            DebugLogger.hud(Session.baseRow("hot_zone")
                    .put("region", hot == null ? "" : hot.region())
                    .put("secondsLeft", hot == null ? 0 : hot.seconds())
                    .put("active", hot != null)
                    .put("playerArea", pl == null || pl.area == null ? "" : pl.area));
        }
        boolean changed = Conquest.live().onHeader(text, now);
        String g = Conquest.guildFromHeader(DrHudText.parse(header).texts);
        if (g != null) guild = g;
        if (Conquest.mentions(text)) {
            String plain = EventText.plain(text);
            int at = plain.toLowerCase(Locale.ROOT).indexOf("conquest");
            log("tab", plain.substring(Math.max(0, at - 4), Math.min(plain.length(), at + 80)), now);
        } else if (changed) {
            log("tab", "", now);
        }
    }

    /** DR's objectives panel of this frame (null = none): the hot zone and conquest entries it holds are exact readings. */
    public static void onPanel(DrPanels.Panel pn, long now) {
        if (pn == lastPanel) return;
        lastPanel = pn;
        if (pn == null || !pn.objectives) return;
        for (DrPanels.Objective o : pn.goals) {
            List<String> t = EventObjectives.texts(o);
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
    public static void onChat(String clean, List<Conquest.Hover> hovers) {
        TierLockLive.onChat(clean);
        HeadhunterCoins.onChat(clean);
        Conquest.live().onPoints(clean);
        if (!Conquest.mentions(clean)) return;
        long now = System.currentTimeMillis();
        Conquest.live().onChat(clean, hovers, now);
        log("chat", clean, now);
    }

    /** A boss bar whose text mentions a conquest (it stays vanilla's): only logged. */
    public static void onBossBar(String raw) {
        log("bossbar", raw, System.currentTimeMillis());
    }

    /** One {@code conquest} debug row per change of a source's raw text. */
    private static void log(String source, String raw, long now) {
        if (!DebugStreams.on(Stream.EVENTS) || raw.equals(LOGGED.get(source))) return;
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
        DebugLogger.hud(row);
    }

    private EventWatch() {}
}
