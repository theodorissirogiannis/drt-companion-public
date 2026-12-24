package com.drtheory.companion.platform.input;

import com.drtheory.companion.core.domain.TextHover;
import com.drtheory.companion.platform.item.ItemRecord;
import java.util.List;

/**
 * One chat, action-bar or title line on its way through the chat listeners of {@code app.InputTable}.
 *
 * @param type CHAT, SYSTEM, GAME_INFO (action bar), TITLE or SUBTITLE
 * @param clean the text without colour codes
 * @param raw the text with its section-sign codes (bold names, colours)
 * @param hoverItem the first show_item item of the line, or null
 * @param hovers the line's show_text hovers (text they sit on, value), for the conquest leaderboard's players
 * @param items every show_item item of the line (a rift titan's "Rewards: SHOW SHOW SHOW", gateway score)
 * @param kinds the {@link LineKind}s of the line as a bit mask, computed once by {@link LineClassifier}
 */
public record ChatLine(
        String type,
        String clean,
        String raw,
        ItemRecord hoverItem,
        List<TextHover> hovers,
        List<ItemRecord> items,
        int kinds) {

    /** A line without hover payloads (action bar, titles, replays). */
    public static ChatLine plain(String type, String clean, String raw) {
        return new ChatLine(type, clean, raw, null, List.of(), List.of(), LineClassifier.classify(type, clean, raw));
    }

    /** Whether the line is of this kind. */
    public boolean is(LineKind kind) {
        return (kinds & kind.bit()) != 0;
    }

    public boolean actionBar() {
        return "GAME_INFO".equals(type);
    }

    /** Whether this SYSTEM line was handed on from the action bar. */
    public boolean fromActionBar() {
        return (kinds & LineKind.FROM_ACTION_BAR.bit()) != 0;
    }

    /**
     * The line the chat listeners get for this one. A chat, system, title or subtitle line is itself. An action-bar
     * line is noise (combat timers, cooldowns) except a gem / tax / XP line, which is handed on as a SYSTEM line marked
     * {@link LineKind#FROM_ACTION_BAR}, and only while capturing (the live HUD of such a line is part of the capture
     * chain).
     *
     * @return the line to dispatch, or null when no chat listener is to see it
     */
    public ChatLine entering(boolean capturing) {
        if (!actionBar()) return this;
        if (!capturing || !is(LineKind.ACTION_BAR_OF_INTEREST)) return null;
        return new ChatLine("SYSTEM", clean, raw, null, List.of(), List.of(), kinds | LineKind.FROM_ACTION_BAR.bit());
    }
}
