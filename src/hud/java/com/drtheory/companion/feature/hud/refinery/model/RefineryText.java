package com.drtheory.companion.feature.hud.refinery.model;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Reads the Village Refinery's screen items and the guild chat lines about it. Pure text in, values out. */
public final class RefineryText {

    /** The two orbs the refinery makes. */
    public enum Kind {
        DIVINITY("divinity"),
        REFORGE("reforge");

        private final String id;

        Kind(String id) {
            this.id = id;
        }

        /** The state key prefix and lang id. */
        public String id() {
            return id;
        }
    }

    /** Where an orb's slot is. */
    public enum Phase {
        /** "Refinement: ...": nothing is refining; the time is what a refinement would take. */
        IDLE,
        /** "Refining: ...": the time is what is left. */
        RUNNING,
        /** "Refined: ...": waiting to be retrieved. */
        DONE
    }

    /**
     * One orb item of the screen.
     *
     * @param ms the time in the lore: the full time (IDLE), the time left (RUNNING), or -1 (none / DONE)
     * @param refiner the "Refiner:" name, or null
     */
    public record OrbItem(
            Kind kind, Phase phase, long ms, @Nullable String refiner) {}

    /** One ore row: "Orichalcum Ore" with "Ore Stored: 212/288". */
    public record OreRow(String ore, int stored, int max) {}

    private static final Pattern ORB_NAME =
            Pattern.compile("^(Refinement|Refining|Refined): Orb of (Divinity|Reforging)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME = Pattern.compile("Refinement Time:\\s*([^\\]]+)\\]");
    private static final Pattern REFINER = Pattern.compile("^Refiner:\\s*(\\S+)\\s*$");
    private static final Pattern STORED = Pattern.compile("Ore Stored:\\s*(\\d+)\\s*/\\s*(\\d+)");
    private static final Pattern CYCLE = Pattern.compile("^Ore processing speed:\\s*(\\d+)\\+?\\s*$");
    private static final Pattern PART = Pattern.compile("(\\d+)\\s*([hms])");

    /**
     * "2h", "23m 46s", "1h 39m 37s", "47s" in milliseconds; "Instant" is 0; -1 when it is not a time.
     */
    public static long durationMs(String text) {
        String t = text.trim().toLowerCase(Locale.ROOT);
        if (t.equals("instant")) return 0;
        long ms = 0;
        int end = 0;
        Matcher m = PART.matcher(t);
        while (m.find()) {
            if (!t.substring(end, m.start()).isBlank()) return -1;
            long n = Long.parseLong(m.group(1));
            ms += n
                    * switch (m.group(2)) {
                        case "h" -> 3_600_000L;
                        case "m" -> 60_000L;
                        default -> 1_000L;
                    };
            end = m.end();
        }
        return end == 0 || !t.substring(end).isBlank() ? -1 : ms;
    }

    /** The orb item with this name and lore, or null when it is another item. */
    public static @Nullable OrbItem orb(String name, List<String> lore) {
        Matcher n = ORB_NAME.matcher(clean(name));
        if (!n.matches()) return null;
        Phase phase = switch (n.group(1).toLowerCase(Locale.ROOT)) {
            case "refinement" -> Phase.IDLE;
            case "refining" -> Phase.RUNNING;
            default -> Phase.DONE;
        };
        Kind kind = n.group(2).equalsIgnoreCase("Divinity") ? Kind.DIVINITY : Kind.REFORGE;
        long ms = -1;
        String refiner = null;
        for (String raw : lore) {
            String line = clean(raw);
            Matcher t = TIME.matcher(line);
            if (t.find()) ms = durationMs(t.group(1));
            Matcher r = REFINER.matcher(line);
            if (r.matches()) refiner = r.group(1);
        }
        return new OrbItem(kind, phase, ms, refiner);
    }

    /** The ore row of an item named "<Ore> Ore" with an "Ore Stored: n/max" line, or null. */
    public static @Nullable OreRow ore(String name, List<String> lore) {
        String n = clean(name);
        if (!n.endsWith(" Ore")) return null;
        for (String raw : lore) {
            Matcher m = STORED.matcher(clean(raw));
            if (m.find())
                return new OreRow(
                        n.substring(0, n.length() - 4), Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
        }
        return null;
    }

    /**
     * The seconds of one smelting cycle: the upgrade item "Ore processing speed" lists "Ore processing speed: 150+" under its current
     * benefits (and the next level's value after it); -1 when this is another item.
     */
    public static int cycleSeconds(String name, List<String> lore) {
        if (!clean(name).equalsIgnoreCase("Ore processing speed")) return -1;
        for (String raw : lore) {
            Matcher m = CYCLE.matcher(clean(raw));
            if (m.matches()) return Integer.parseInt(m.group(1));
        }
        return -1;
    }

    /** Text without colour codes and private-use glyphs (the screen's icons), trimmed. */
    static String clean(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§') {
                i++;
                continue;
            }
            if (c >= '\ue000' && c <= '\uf8ff') continue;
            b.append(c);
        }
        return b.toString().trim();
    }
    // ---- chat

    /** What a guild chat line said. */
    public enum ChatType {
        STARTED,
        CLAIMED,
        ORE_DEPOSITED,
        ORE_WITHDREW
    }

    /**
     * A refinery line of the guild chat.
     *
     * @param who the player who acted
     * @param owner for CLAIMED: whose orb it was ({@code who} for "their")
     * @param kind the orb (STARTED, CLAIMED), else null
     * @param ore the ore (ORE_*), else null
     */
    public record ChatNote(
            ChatType type,
            String who,
            @Nullable String owner,
            @Nullable Kind kind,
            @Nullable String ore,
            int n) {}

    private static final Pattern STARTED =
            Pattern.compile("^<[^>]+> (\\S+) has started a (divine|reforge) refinement\\.$");
    private static final Pattern CLAIMED =
            Pattern.compile("^<[^>]+> (\\S+) claimed (their|(\\S+?)'s) (divine|reforge) refinement orb\\.$");
    private static final Pattern DEPOSITED =
            Pattern.compile("^<[^>]+> (\\S+) deposited (\\d+) (\\S+) Ore into the refinery\\.$");
    private static final Pattern WITHDREW =
            Pattern.compile("^<[^>]+> (\\S+) withdrew (\\d+) (\\S+) Ore from the refinery\\.$");

    private static Kind kindOf(String word) {
        return word.equals("divine") ? Kind.DIVINITY : Kind.REFORGE;
    }

    /** The refinery meaning of a chat line, or null. */
    public static @Nullable ChatNote chat(String line) {
        Matcher m = STARTED.matcher(line);
        if (m.matches()) return new ChatNote(ChatType.STARTED, m.group(1), null, kindOf(m.group(2)), null, 0);
        m = CLAIMED.matcher(line);
        if (m.matches())
            return new ChatNote(
                    ChatType.CLAIMED,
                    m.group(1),
                    m.group(3) == null ? m.group(1) : m.group(3),
                    kindOf(m.group(4)),
                    null,
                    0);
        m = DEPOSITED.matcher(line);
        if (m.matches())
            return new ChatNote(
                    ChatType.ORE_DEPOSITED, m.group(1), null, null, m.group(3), Integer.parseInt(m.group(2)));
        m = WITHDREW.matcher(line);
        if (m.matches())
            return new ChatNote(
                    ChatType.ORE_WITHDREW, m.group(1), null, null, m.group(3), Integer.parseInt(m.group(2)));
        return null;
    }

    private RefineryText() {}
}
