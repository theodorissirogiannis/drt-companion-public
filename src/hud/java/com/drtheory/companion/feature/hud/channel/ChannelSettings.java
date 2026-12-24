package com.drtheory.companion.feature.hud.channel;

import com.drtheory.companion.core.config.Setting;
import com.drtheory.companion.core.config.Settings;

/** The chat channel tag setting: section {@code hud} of drtcompanion.json (shown in the HUD tab's chat group; the upgrade step {@code drtcompanion:core/slot-glow} copies the older {@code channel} / {@code ui} value). */
public final class ChannelSettings {

    /** A coloured tag ("<l>", "<gl>", "<g>", "<p>") in front of the typed text in the chat input: the channel a message goes to. */
    public static final Setting<Boolean> CHAT_CHANNEL_TAG =
            Setting.bool("hud", "chatChannelTag", true).gatedBy(Settings.MODULE_CHATS);

    private ChannelSettings() {}
}
