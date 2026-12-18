package com.drtheory.companion.feature.run.parse;

import com.drtheory.companion.feature.event.Conquest;
import com.drtheory.companion.platform.item.ItemRecord;
import java.util.List;

/**
 * One chat, action-bar or title line on its way through the {@code ChatPipeline}.
 *
 * @param type CHAT, SYSTEM, GAME_INFO (action bar), TITLE or SUBTITLE
 * @param clean the text without colour codes
 * @param raw the text with its section-sign codes (bold names, colours)
 * @param hoverItem the first show_item item of the line, or null
 * @param hovers the line's show_text hovers (text they sit on, value), for the conquest leaderboard's players
 * @param items every show_item item of the line (a rift titan's "Rewards: SHOW SHOW SHOW", gateway score)
 */
public record ChatLine(
        String type,
        String clean,
        String raw,
        ItemRecord hoverItem,
        List<Conquest.Hover> hovers,
        List<ItemRecord> items) {

    /** A line without hover payloads (action bar, titles, replays). */
    public static ChatLine plain(String type, String clean, String raw) {
        return new ChatLine(type, clean, raw, null, List.of(), List.of());
    }

    public boolean actionBar() {
        return "GAME_INFO".equals(type);
    }

    /** The same text handled as a system message (a gem / tax / XP action-bar line). */
    public ChatLine asSystem() {
        return plain("SYSTEM", clean, raw);
    }
}
