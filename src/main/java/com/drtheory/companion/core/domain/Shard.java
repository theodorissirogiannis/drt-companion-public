package com.drtheory.companion.core.domain;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * A Dungeon Realms shard (NA-1, EU-SUB-1, NA-TEST, LOBBY-1). Main and subscriber shards share the live character; the
 * test shards have their own characters, so anything kept per character must tell them apart.
 *
 * @param name the shard's name as the tab header shows it
 * @param kind what the name stands for
 */
public record Shard(String name, Kind kind) {

    /** What a shard is for. */
    public enum Kind {
        MAIN,
        SUBSCRIBER,
        TEST,
        LOBBY,
        UNKNOWN
    }

    /** The current shard is the name directly followed by the ping; the lists of other shards and friends have none. */
    private static final Pattern CURRENT = Pattern.compile("(?<![A-Za-z0-9-])([A-Z]{2,5}(?:-[A-Z0-9]+)+)\\s+\\d+ms\\b");

    private static final Pattern MAIN = Pattern.compile("[A-Z]{2,5}-\\d+");

    /** The shard for a name (kind by the name's shape). */
    public static Shard of(String name) {
        return new Shard(name, kindOf(name));
    }

    private static Kind kindOf(String name) {
        if (name.startsWith("LOBBY-")) return Kind.LOBBY;
        if (name.endsWith("-TEST")) return Kind.TEST;
        if (name.contains("-SUB-")) return Kind.SUBSCRIBER;
        return MAIN.matcher(name).matches() ? Kind.MAIN : Kind.UNKNOWN;
    }

    /** The shard the tab header names (the header's texts in order), or null when it names none. */
    public static @Nullable Shard fromHeader(List<String> texts) {
        return fromHeader(String.join(" ", texts));
    }

    /** The shard in one header string ({@code §} codes and the server's private-use glyphs act as separators), or null. */
    public static @Nullable Shard fromHeader(String header) {
        StringBuilder b = new StringBuilder(header.length());
        for (int i = 0; i < header.length(); i++) {
            char c = header.charAt(i);
            if (c == '\u00a7') i++;
            else b.append(c >= '\uE000' && c <= '\uE0FF' ? ' ' : c);
        }
        Matcher m = CURRENT.matcher(b);
        return m.find() ? of(m.group(1)) : null;
    }
}
