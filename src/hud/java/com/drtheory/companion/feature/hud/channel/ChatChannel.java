package com.drtheory.companion.feature.hud.channel;

/** A chat channel the player can type in by default, with the tag and the colour DR draws its messages in. */
public enum ChatChannel {
    LOCAL("l", "§f"),
    GLOBAL("gl", "§b"),
    GUILD("g", "§3"),
    PARTY("p", "§d");

    private final String tag;
    private final String color;

    ChatChannel(String tag, String color) {
        this.tag = tag;
        this.color = color;
    }

    /** The short name in angle brackets: "l", "gl", "g" or "p". */
    public String tag() {
        return tag;
    }

    /** The legacy colour code of the tag, as DR colours the channel's letters. */
    public String color() {
        return color;
    }

    /** The channel saved as {@code name}, or null when it is none. */
    static ChatChannel byName(String name) {
        for (ChatChannel c : values()) if (c.name().equals(name)) return c;
        return null;
    }
}
