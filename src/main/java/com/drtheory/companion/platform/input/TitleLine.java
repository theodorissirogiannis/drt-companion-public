package com.drtheory.companion.platform.input;

import net.minecraft.network.chat.Component;

/**
 * A title or subtitle the server set (zone banners, area names, "Dungeon Complete!").
 *
 * @param kind which of the two
 * @param text the text as sent
 */
public record TitleLine(Kind kind, Component text) {

    /** Which screen text. */
    public enum Kind {
        TITLE,
        SUBTITLE
    }
}
