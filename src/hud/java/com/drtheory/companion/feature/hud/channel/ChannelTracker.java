package com.drtheory.companion.feature.hud.channel;

import com.drtheory.companion.core.config.StateFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which chat channel a typed line goes to by default, followed from DR's system lines (clean text): "You are now talking in LOCAL chat.",
 * "Messages will now be sent to party chat by default.", "Guild chat: true", and the lines that go back to the previous channel
 * ("Guild chat: false", "Messages will no longer be sent to party chat."). The current and previous channel are kept in the state file.
 * Local until DR says otherwise (it is the game's default).
 */
public final class ChannelTracker {

    private static final Pattern TALKING = Pattern.compile("^You are now talking in (LOCAL|GLOBAL) chat\\.$");
    private static final String PARTY_ON = "Messages will now be sent to party chat by default.";
    private static final String PARTY_OFF = "Messages will no longer be sent to party chat.";
    private static final String GUILD_ON = "Guild chat: true";
    private static final String GUILD_OFF = "Guild chat: false";

    private final StateFile file;

    public ChannelTracker(StateFile file) {
        this.file = file;
    }

    /** The channel a message typed now goes to. */
    public ChatChannel current() {
        ChatChannel c = ChatChannel.byName(file.getString("current", ""));
        return c == null ? ChatChannel.LOCAL : c;
    }

    /** The channel before the last change, which "back" returns to. */
    public ChatChannel previous() {
        ChatChannel c = ChatChannel.byName(file.getString("previous", ""));
        return c == null ? ChatChannel.LOCAL : c;
    }

    /** Reads one clean system line; true when it changed the channel. */
    public boolean onLine(String clean) {
        Matcher m = TALKING.matcher(clean);
        if (m.matches()) return switchTo(ChatChannel.valueOf(m.group(1)));
        return switch (clean) {
            case PARTY_ON -> switchTo(ChatChannel.PARTY);
            case GUILD_ON -> switchTo(ChatChannel.GUILD);
            case PARTY_OFF -> back(ChatChannel.PARTY);
            case GUILD_OFF -> back(ChatChannel.GUILD);
            default -> false;
        };
    }

    /** The tag drawn before the typed text, legacy-coded ("§b<gl>"); empty for a command ("/...") or when nothing is typed to a channel. */
    public String tag(String typed) {
        if (typed.startsWith("/")) return "";
        ChatChannel c = current();
        return c.color() + "<" + c.tag() + ">";
    }

    private boolean back(ChatChannel off) {
        if (current() != off) return false;
        ChatChannel prev = previous();
        return switchTo(prev == off ? ChatChannel.LOCAL : prev);
    }

    private boolean switchTo(ChatChannel to) {
        ChatChannel now = current();
        if (to == now) return false;
        file.setString("previous", now.name());
        file.setString("current", to.name());
        return true;
    }
}
