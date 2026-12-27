package com.drtheory.companion.core.chat;

import java.util.List;

/**
 * One server line as the chat translators read it: the part of a chat, action-bar or title line that carries meaning,
 * free of Minecraft types. {@code platform.input.ChatLine} is adapted into it by the feature that dispatches lines.
 *
 * @param type CHAT, SYSTEM, GAME_INFO (action bar), TITLE or SUBTITLE
 * @param clean the text without colour codes
 * @param raw the text with its section-sign codes (bold names, colours)
 * @param hoverLore the lore lines of the line's first show_item hover, with their colour codes; empty without one
 * @param safeRegionKeywords the comma-separated words that mark a region line as safe (the player's setting)
 */
public record DrLine(String type, String clean, String raw, List<String> hoverLore, String safeRegionKeywords) {

    /** A line without a hover and without safe-region keywords. */
    public static DrLine plain(String type, String clean, String raw) {
        return new DrLine(type, clean, raw, List.of(), "");
    }
}
