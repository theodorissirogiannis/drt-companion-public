package com.drtheory.companion.core.chat;

/** How many chat lines are kept in memory: vanilla's 100, or {@link #KEPT} while the Chats module keeps history. Minecraft-free. */
public final class ChatLimits {

    /** Vanilla's limit on the chat's messages and on its wrapped display lines. */
    public static final int VANILLA = 100;

    /** The limit while the Chats module is on: the lines of the kept days can be scrolled back through. */
    public static final int KEPT = 5000;

    /** The most lines the guild section holds while the Chats module is on. */
    public static final int GUILD_KEPT = 2000;

    /** The most lines the party and the messages section hold while the Chats module is on. */
    public static final int OTHER_KEPT = 1000;

    /** The section's own limit for the other sections, and the guild section's when the Chats module is off. */
    public static final int SECTION = 200;

    private ChatLimits() {}

    /** The line limit of the vanilla chat. */
    public static int chat(boolean chatsOn) {
        return chatsOn ? KEPT : VANILLA;
    }

    /** The line limit of the guild section. */
    public static int guild(boolean chatsOn) {
        return chatsOn ? GUILD_KEPT : SECTION;
    }

    /** The line limit of the party and the messages section. */
    public static int other(boolean chatsOn) {
        return chatsOn ? OTHER_KEPT : SECTION;
    }
}
