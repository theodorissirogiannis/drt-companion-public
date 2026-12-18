package com.drtheory.companion.app;

import com.drtheory.companion.core.chat.ChatHistory;
import com.drtheory.companion.core.chat.ChatLimits;
import com.drtheory.companion.core.chat.ChatStamp;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.feature.hud.ChatFeed;
import com.drtheory.companion.platform.item.ItemSnbt;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.text.ChatStamps;
import com.drtheory.companion.platform.text.LegacyText;
import java.io.File;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Keeps the main chat and the guild section between relogs ({@link ChatHistory}) and puts them back when a world is joined. A line is
 * written when the chat shows it; on join the old days' lines go straight into vanilla's {@code ChatComponent} (and the guild section),
 * which are below the chat events: nothing is parsed, logged or counted a second time (a run, drop or damage line from last session
 * does nothing).
 */
public final class ChatHistoryLive {

    /** The divider after the restored lines: this session's lines come below it. */
    static final String DIVIDER = "§8— earlier —";

    private static final String LOGIN_KEY = "drtcompanion.chat.loggedIn";

    private static final DateTimeFormatter LOGIN_TIME =
            DateTimeFormatter.ofPattern("EEE d MMM yyyy, HH:mm:ss", Locale.ENGLISH);

    private ChatHistoryLive() {}

    static void init() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> restore(mc));
    }

    private static boolean on() {
        return Settings.MODULE_CHATS.get();
    }

    /** The main chat shows this line. */
    public static void recordMain(String raw) {
        record(ChatHistory.MAIN, raw, null);
    }

    /** The guild section got this line (with its hover item, or null). */
    public static void recordGuild(String raw, ItemStack item) {
        record(ChatHistory.GUILD, raw, item == null || item.isEmpty() ? null : ItemSnbt.encode(item));
    }

    private static void record(String channel, String raw, String item) {
        File base = Session.baseDir();
        if (base == null || !on() || raw == null || raw.isBlank()) return;
        ChatHistory.append(
                base, new ChatHistory.Entry(System.currentTimeMillis(), channel, raw, item), ZoneId.systemDefault());
    }

    /** On join: deletes the days that are too old (unless the player keeps them) and restores what is left. */
    static void restore(Minecraft mc) {
        File base = Session.baseDir();
        if (base == null || !on()) return;
        if (!Settings.CHAT_KEEP_HISTORY.get()) ChatHistory.prune(base, LocalDate.now(), ChatHistory.KEEP_DAYS);
        String login = loginLine(System.currentTimeMillis(), ZoneId.systemDefault());
        restore(
                ChatHistory.load(base, ChatHistory.MAIN, ChatLimits.KEPT),
                ChatHistory.load(base, ChatHistory.GUILD, ChatLimits.GUILD_KEPT),
                line -> ChatStamps.without(() -> mc.gui.hud.getChat().addServerSystemMessage(line)),
                (raw, item, t) -> ChatFeed.addEarlier(raw, item, t),
                stampPrefix(),
                login);
        // kept like any main chat line, so a later session restores it as the day marker
        recordMain(login);
    }

    /** The grey login line with the full date and time ("— Logged in Wed 16 Dec 2026, 21:05:33 —"). */
    static String loginLine(long epochMs, ZoneId zone) {
        return Lang.get(
                LOGIN_KEY, LOGIN_TIME.format(Instant.ofEpochMilli(epochMs).atZone(zone)));
    }

    /** Whether a kept main chat line is a login line (it has its own date and time, so it gets no [hh:mm] prefix). */
    static boolean isLoginLine(String raw) {
        String text = Lang.get(LOGIN_KEY, "\u0000");
        return raw.startsWith(text.substring(0, text.indexOf('\u0000')));
    }

    /** A line put back into the guild section: its text, hover item and the time it happened (negative: no timestamp). */
    interface GuildSink {
        void add(String raw, ItemStack item, long time);
    }

    /** The timestamp prefix a restored main chat line gets from the time it happened ("" with the timestamps off). */
    private static LongFunction<String> stampPrefix() {
        boolean on = Settings.CHAT_TIMESTAMPS.get(), seconds = Settings.CHAT_TIMESTAMP_SECONDS.get();
        return t -> on ? ChatStamp.prefix(t, seconds, ZoneId.systemDefault()) : "";
    }

    /**
     * Puts the kept lines back through the two sinks, oldest first, each followed by a divider that marks where this session starts;
     * nothing else is touched. A restored main chat line starts with {@code prefix} of its own time (the chat's automatic prefix
     * is off for it); the guild section draws the time it is given.
     */
    static void restore(
            List<ChatHistory.Entry> main,
            List<ChatHistory.Entry> guild,
            Consumer<Component> chat,
            GuildSink guildSection,
            LongFunction<String> prefix) {
        restore(main, guild, chat, guildSection, prefix, null);
    }

    /**
     * As above; a non-null {@code login} line is this session's start in the main chat and takes the place of the divider there. An
     * earlier session's login line is put back as it is, without a time prefix.
     */
    static void restore(
            List<ChatHistory.Entry> main,
            List<ChatHistory.Entry> guild,
            Consumer<Component> chat,
            GuildSink guildSection,
            LongFunction<String> prefix,
            String login) {
        for (ChatHistory.Entry e : main)
            chat.accept(LegacyText.of((isLoginLine(e.raw()) ? "" : prefix.apply(e.t())) + e.raw()));
        if (login != null) chat.accept(LegacyText.of(login));
        else if (!main.isEmpty()) chat.accept(LegacyText.of(DIVIDER));
        if (!guild.isEmpty()) {
            for (ChatHistory.Entry e : guild)
                guildSection.add(e.raw(), e.item() == null ? ItemStack.EMPTY : ItemSnbt.decode(e.item()), e.t());
            guildSection.add(DIVIDER, ItemStack.EMPTY, -1);
        }
    }

    /** The Settings button. */
    public static void clear() {
        File base = Session.baseDir();
        if (base != null) ChatHistory.clear(base);
    }
}
