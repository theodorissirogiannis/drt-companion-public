package com.drtheory.companion.core.diag;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Scrubs text before it is written: the own player name becomes {@code <self>}, other player names {@code <player#n>}, UUIDs
 * {@code <uuid#n>}, addresses {@code <ip>} and home folders {@code ~}. The numbers are per instance: one name gets one token
 * within a bundle, and a new bundle starts again at 1. Chat text is never written ({@link #chat}). The names come from
 * providers, so this class knows no game.
 */
public final class Redactor {

    /** What replaces chat text that is not included. */
    public static final String CHAT_OMITTED = "<chat omitted>";

    private static final Pattern UUID_RE =
            Pattern.compile("\\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\b");
    /** The fixed fake UUIDs of the project's test data: left as they are. */
    private static final String FAKE_UUID_PREFIX = "00000000-0000-4000-8000-";

    private static final Pattern IPV4 = Pattern.compile("\\b\\d{1,3}(?:\\.\\d{1,3}){3}(?::\\d{1,5})?\\b");
    private static final Pattern HOME = Pattern.compile("(?:/home/|/Users/|[A-Za-z]:\\\\Users\\\\)[^/\\\\\\s\"']+");

    private final Supplier<@Nullable String> self;
    private final Supplier<? extends Collection<String>> others;
    private final @Nullable String home;
    private final boolean includeChat;
    private final Map<String, String> players = new HashMap<>();
    private final Map<String, String> uuids = new HashMap<>();

    /**
     * @param self the own player name, or null before it is known
     * @param others the other player names known now (tab list, party, senders)
     * @param home the user's home folder, or null
     * @param includeChat whether {@link #chat} passes text on (scrubbed)
     */
    public Redactor(
            Supplier<@Nullable String> self,
            Supplier<? extends Collection<String>> others,
            @Nullable String home,
            boolean includeChat) {
        this.self = self;
        this.others = others;
        this.home = home == null || home.isBlank() ? null : home;
        this.includeChat = includeChat;
    }

    /** A redactor with the same providers and empty token tables, for one bundle. */
    public Redactor forBundle(boolean includeChat) {
        return new Redactor(self, others, home, includeChat);
    }

    /** {@code text} without names, UUIDs, addresses and home folders. */
    public synchronized String scrub(@Nullable String text) {
        if (text == null || text.isEmpty()) return text == null ? "" : text;
        String s = text;
        if (home != null) s = s.replace(home, "~");
        s = HOME.matcher(s).replaceAll("~");
        s = replaceUuids(s);
        s = IPV4.matcher(s).replaceAll("<ip>");
        String me = self.get();
        List<String> names = new ArrayList<>();
        if (me != null && !me.isBlank()) s = word(s, me, "<self>");
        for (String n : others.get()) if (n != null && !n.isBlank() && !n.equals(me)) names.add(n);
        names.sort(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()));
        for (String n : names) {
            if (!containsWord(s, n)) continue;
            s = word(s, n, players.computeIfAbsent(n, k -> "<player#" + (players.size() + 1) + ">"));
        }
        return s;
    }

    /** Chat text: {@link #CHAT_OMITTED} unless chat is included, then scrubbed. */
    public String chat(@Nullable String text) {
        return includeChat ? scrub(text) : CHAT_OMITTED;
    }

    private String replaceUuids(String s) {
        Matcher m = UUID_RE.matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String u = m.group().toLowerCase(java.util.Locale.ROOT);
            String token = u.startsWith(FAKE_UUID_PREFIX)
                    ? m.group()
                    : uuids.computeIfAbsent(u, k -> "<uuid#" + (uuids.size() + 1) + ">");
            m.appendReplacement(out, Matcher.quoteReplacement(token));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static Pattern wordPattern(String name) {
        return Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(name) + "(?![A-Za-z0-9_])");
    }

    private static boolean containsWord(String s, String name) {
        return wordPattern(name).matcher(s).find();
    }

    private static String word(String s, String name, String token) {
        return wordPattern(name).matcher(s).replaceAll(Matcher.quoteReplacement(token));
    }
}
