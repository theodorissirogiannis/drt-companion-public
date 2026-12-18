package com.drtheory.companion.feature.channel;

import com.drtheory.companion.core.config.GameState;
import com.drtheory.companion.core.config.Settings;

/** The live channel tracker: fed by DR's system lines, read by the chat input to draw the channel tag. */
public final class ChatChannels {

    private static final ChannelTracker TRACKER = new ChannelTracker(GameState.chatChannel());

    private ChatChannels() {}

    /** A clean system chat line. */
    public static void onChat(String clean) {
        TRACKER.onLine(clean);
    }

    /** The legacy-coded tag in front of {@code typed} in the chat input; empty when it is off or a command is typed. */
    public static String inputTag(String typed) {
        return Settings.CHAT_CHANNEL_TAG.get() ? TRACKER.tag(typed) : "";
    }
}
