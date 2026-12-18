package com.drtheory.companion.platform.text;

import com.drtheory.companion.core.chat.ChatStamp;
import com.drtheory.companion.core.config.Settings;
import java.time.ZoneId;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * The time prefix of the main chat: {@code ChatComponentMixin} hands every line the chat component adds to
 * {@link #stamp}, which puts a grey "[14:05]" in front of it. The line itself is a child of the new component, so its own
 * styles, hover and click events stay as they were; the chat events (and so the mod's parsers) never see the prefix, as they
 * run before the line reaches the chat component.
 */
public final class ChatStamps {

    private static boolean skip;

    private ChatStamps() {}

    /** The line with the current time in front of it, or the line itself while the timestamps are off. */
    public static Component stamp(Component line) {
        if (skip || !Settings.CHAT_TIMESTAMPS.get()) return line;
        return Component.empty()
                .append(Component.literal(ChatStamp.text(
                                        System.currentTimeMillis(),
                                        Settings.CHAT_TIMESTAMP_SECONDS.get(),
                                        ZoneId.systemDefault())
                                + " ")
                        .withStyle(ChatFormatting.GRAY))
                .append(line);
    }

    /** Runs {@code adding} (client thread) with the automatic prefix off: lines put back from the history carry their own time. */
    public static void without(Runnable adding) {
        boolean before = skip;
        skip = true;
        try {
            adding.run();
        } finally {
            skip = before;
        }
    }
}
