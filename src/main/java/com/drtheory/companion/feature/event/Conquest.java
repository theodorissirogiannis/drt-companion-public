package com.drtheory.companion.feature.event;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The server's daily conquest (a guild fight at a named place). Read from what DR prints, newest reading wins ({@link EventTimer}):
 * <ul>
 * <li>the tab-list header: {@code Conquest: Frostspire Peak 9m};</li>
 * <li>chat (a leading {@code [BETA]} / {@code [TEST-1]} tag is ignored): {@code The Frostspire Peak Conquest near Crestwatch is active for
 * 5 more minutes.}, {@code ... is beginning in 15 minutes.}, {@code The Frostspire Peak Conquest has begun near Crestwatch.}, {@code ... has ended.}
 * and the leaderboard {@code \nThe Frostspire Peak Conquest:\n1. POOP: 13910 Points\n2. HI: 0 Points\n};</li>
 * <li>the reply to the conquest command: {@code There are currently no active conquests on this shard.} and
 * {@code Next Conquest: 5h 39m 4s} (kept as {@link #nextAt}, the time of the next one);</li>
 * <li>defensively, an objectives-panel entry titled "Conquest" shaped like the Hot Zone one: {@code Conquest, 9m 10s, Frostspire Peak}.</li>
 * </ul>
 * It keeps the name, where it is near, the time left and the leaderboard. A chat line that carries no duration (a leaderboard, "has begun") keeps
 * the event alive only {@link #ASSUMED_SECONDS} and the next reading replaces that, so it cannot stay forever. Pure state; the clock is a parameter.
 */
public final class Conquest {

    private static final Pattern ONLINE_COUNT = Pattern.compile("^\\d+/\\d+ online$");

    private static final Pattern GUILD_TAG = Pattern.compile("^[A-Za-z0-9]{1,6}$");

    private static final Pattern COORDS = Pattern.compile("^-?\\d+,\\s*-?\\d+,\\s*-?\\d+$");

    /** How long a conquest that is known to run but whose time was never read is assumed to last. */
    public static final long ASSUMED_SECONDS = 5 * 60;

    private static final String TAG = "^(?:\\[[^\\]]{1,16}\\]\\s*)?";
    private static final Pattern ACTIVE = Pattern.compile(
            TAG
                    + "The (.+?) Conquest near (.+?) is active for (?:(\\d+)\\s*hours?\\s*)?(?:(\\d+)\\s*(?:more\\s*)?minutes?)?.*$");
    private static final Pattern SOON =
            Pattern.compile(TAG + "The (.+?) Conquest near (.+?) is beginning in (\\d+) minutes?\\.?$");
    private static final Pattern BEGUN = Pattern.compile(TAG + "The (.+?) Conquest has begun near (.+?)\\.?$");
    private static final Pattern ENDED = Pattern.compile(TAG + "The (.+?) Conquest has ended\\.?$");
    private static final Pattern NEXT =
            Pattern.compile("^Next Conquest:\\s*(?:(\\d+)\\s*h\\s*)?(?:(\\d+)\\s*m\\s*)?(?:(\\d+)\\s*s)?$");
    private static final Pattern BOARD_HEAD = Pattern.compile("^The (.+?) Conquest:$");
    private static final Pattern BOARD_ROW = Pattern.compile("^(\\d+)\\.\\s*(.+?):\\s*([\\d,]+) Points?$");

    private static final Pattern MY_POINTS = Pattern.compile("^You currently have ([\\d,]+) points?\\.?$");
    /** The guilds the board keeps: the top ten. */
    public static final int BOARD_MAX = 10;

    /** A guild member and their points, from the row's hover. */
    public record Player(String name, long points) {}

    /** One show_text hover of the leaderboard line: the text it sits on and its (colour-coded) value. */
    public record Hover(String on, String value) {}

    /** The players the HUD shows per guild. */
    public static final int TOP_PLAYERS = 3;

    /**
     * One leaderboard row: rank, guild tag, points and every player of the guild's hover (best first; empty when the row had no hover), with the guild's
     * full name from the hover's first line (null when there was none).
     */
    public record Entry(int rank, String guild, long points, List<Player> players, String guildName) {
        public Entry {
            players = players == null ? List.of() : List.copyOf(players);
        }

        public Entry(int rank, String guild, long points, List<Player> players) {
            this(rank, guild, points, players, null);
        }

        public Entry(int rank, String guild, long points) {
            this(rank, guild, points, List.of(), null);
        }

        /** The best {@link #TOP_PLAYERS} players, for the HUD. */
        public List<Player> top() {
            return players.size() > TOP_PLAYERS ? players.subList(0, TOP_PLAYERS) : players;
        }
    }

    /** What the HUD shows. {@code endsAt} is 0 for an announced conquest, {@code startsAt} 0 for a running one. */
    public record State(String name, String near, long endsAt, long startsAt, boolean estimated, List<Entry> board) {
        public boolean upcoming() {
            return endsAt == 0 && startsAt > 0;
        }
    }

    /**
     * What a conquest left when it ended: {@code seq} counts the endings (a reader remembers the last one it took), {@code board} is the
     * leaderboard (the one DR prints right after "has ended" when it came, else the last one seen before), {@code finalBoard} says which.
     */
    public record Finished(
            long seq, String name, String near, String location, List<Entry> board, boolean finalBoard, long endedAt) {}

    /** How long after "has ended" a leaderboard counts as the final one (DR prints it in the same tick). */
    public static final long FINAL_BOARD_WINDOW_MS = 10_000L;

    private static final Conquest LIVE = new Conquest();

    /** The conquest the client is following. */
    public static Conquest live() {
        return LIVE;
    }

    private final EventTimer timer = new EventTimer();
    private String name, near;
    private List<Entry> board = List.of();
    /** The player's own points from the status reply, -1 = not known (this conquest). */
    private long myPoints = -1;
    /** When the next conquest starts (ms), from the "Next Conquest: 5h 39m 4s" reply; 0 = not known. */
    private long nextAt;
    /** Where the conquest is, from the board header's hover ("-421, 56, 495"); null = not known. */
    private String location;
    /** The last conquest that ended (kept past {@link #clearAll}), null before the first. */
    private Finished finished;

    private long endings;

    // ------------------------------------------------------------------ parsing (pure)

    /** A tab-header reading: {name, seconds left} or null when the text holds no "Conquest: …" line. */
    public static Object[] parseHeader(String text) {
        String[] l = EventText.labelled(text, "Conquest");
        return l == null ? null : new Object[] {l[0], Long.parseLong(l[1])};
    }

    /** The player's own points from DR's status reply "You currently have 2660 points.", or -1 when the line is not that. */
    public static long parsePoints(String line) {
        if (line == null) return -1;
        Matcher m = MY_POINTS.matcher(EventText.plain(line).trim());
        return m.matches() ? Long.parseLong(m.group(1).replace(",", "")) : -1;
    }

    /** Seconds from a "Next Conquest: 5h 39m 4s" line, or -1 when the line is not that. */
    public static long parseNext(String line) {
        if (line == null) return -1;
        Matcher m = NEXT.matcher(line.trim());
        if (!m.matches() || (m.group(1) == null && m.group(2) == null && m.group(3) == null)) return -1;
        return (m.group(1) == null ? 0 : Long.parseLong(m.group(1)) * 3600)
                + (m.group(2) == null ? 0 : Long.parseLong(m.group(2)) * 60)
                + (m.group(3) == null ? 0 : Long.parseLong(m.group(3)));
    }

    private static final Pattern PLAYER_LINE = Pattern.compile("^(.+?):\\s*([\\d,]+)$");

    /**
     * The players of a row's hover value ({@code "§adog\n§7Player1: §e105"}): the first line is the guild's full name, each next one
     * {@code player: points}. Best first (ties keep the hover's order), every one of them; lines that are not that are skipped.
     */
    public static List<Player> parsePlayers(String hoverValue) {
        List<Player> all = new ArrayList<>();
        if (hoverValue == null) return all;
        String[] lines = EventText.plain(hoverValue).split("\n");
        for (int i = 1; i < lines.length; i++) {
            Matcher m = PLAYER_LINE.matcher(lines[i].trim());
            if (m.matches())
                all.add(new Player(m.group(1).trim(), Long.parseLong(m.group(2).replace(",", ""))));
        }
        all.sort((a, b) -> Long.compare(b.points(), a.points())); // stable: ties keep the order
        return all;
    }

    /** The guild's full name from a row's hover value (its first line, "§aPredators"), or null when there is none. */
    public static String parseGuildName(String hoverValue) {
        if (hoverValue == null) return null;
        String first = EventText.plain(hoverValue).split("\n", 2)[0].trim();
        return first.isEmpty() || PLAYER_LINE.matcher(first).matches() ? null : first;
    }

    /**
     * The row's hover: the one whose text is the row's line, else (the text did not match) the n-th hover that is not the header's, n = the row's
     * position. {@code rowLine} is the row's plain line, {@code position} its index among the rows, 0-based.
     */
    static String hoverFor(List<Hover> hovers, String rowLine, int position) {
        if (hovers == null) return null;
        List<Hover> rows = new ArrayList<>();
        for (Hover h : hovers) {
            if (h == null || h.on() == null || h.value() == null) continue;
            String on = EventText.plain(h.on()).trim();
            if (on.equals(rowLine)) return h.value();
            if (!BOARD_HEAD.matcher(on).matches()) rows.add(h);
        }
        return position < rows.size() ? rows.get(position).value() : null;
    }

    /** The conquest's place from the header hover ("-421, 56, 495"), or null when no hover sits on the board header. */
    public static String parseLocation(List<Hover> hovers) {
        if (hovers == null) return null;
        for (Hover h : hovers)
            if (h != null
                    && h.on() != null
                    && h.value() != null
                    && BOARD_HEAD.matcher(EventText.plain(h.on()).trim()).matches()) {
                String v = EventText.plain(h.value()).trim();
                if (COORDS.matcher(v).matches()) return v;
            }
        return null;
    }

    /** Whether the text is any line about a conquest (a tab line, chat, panel entry): worth a debug row. */
    public static boolean mentions(String text) {
        return text != null && text.toLowerCase(Locale.ROOT).contains("conquest");
    }

    /** The player's guild tag from the tab header's guild block ("dog", "0/0 online", "No guild members online."), or null. */
    public static String guildFromHeader(List<String> texts) {
        for (int i = 0; i + 2 < texts.size(); i++) {
            String g = texts.get(i).trim();
            if (GUILD_TAG.matcher(g).matches()
                    && ONLINE_COUNT.matcher(texts.get(i + 1).trim()).matches()
                    && texts.get(i + 2).toLowerCase(Locale.ROOT).contains("guild")) return g;
        }
        return null;
    }

    /** A panel entry "Conquest" with its time and place: {place, seconds} or null (the panel's texts in order, see {@link EventText#entry}). */
    public static Object[] parsePanel(List<String> texts) {
        return EventText.entry(texts, "Conquest");
    }

    // ------------------------------------------------------------------ feeding

    /** The tab header holds "Conquest: Name 9m"; null / no line = nothing read (the caller feeds {@link #headerGone} when the header was readable). Returns whether the event changed. */
    public synchronized boolean onHeader(String text, long now) {
        Object[] r = parseHeader(text);
        if (r == null) return false;
        return running((String) r[0], null, (Long) r[1], false, now);
    }

    /** An objectives-panel reading (exact seconds): the entry's place and time left. */
    public synchronized boolean onPanel(String place, long seconds, long now) {
        // The panel may name the place differently than the chat does: a followed conquest keeps its name, the panel
        // only refreshes the time.
        String as = name != null && timer.active(now) ? name : place == null || place.isBlank() ? "Conquest" : place;
        return running(as, null, seconds, true, now);
    }

    /** A chat line that may be the status reply "You currently have N points."; kept for the running conquest. Returns whether it was one. */
    public synchronized boolean onPoints(String clean) {
        long p = parsePoints(clean);
        if (p < 0) return false;
        myPoints = p;
        return true;
    }

    /** The player's own points in the running conquest (the last status reply), or -1. */
    public synchronized long myPoints() {
        return myPoints;
    }

    /** One chat line (colour codes removed; it may hold several lines, as the leaderboard does). Returns whether the event changed. */
    public synchronized boolean onChat(String clean, long now) {
        return onChat(clean, List.of(), now);
    }

    /** As {@link #onChat(String, long)}, with the line's show_text hovers (the leaderboard's rows carry each guild's players). */
    public synchronized boolean onChat(String clean, List<Hover> hovers, long now) {
        if (clean == null || !mentions(clean)) return false;
        String text = EventText.plain(clean);
        boolean reply = false, replyChanged = false;
        for (String line : text.split("\n")) {
            long next = parseNext(line);
            if (next >= 0) {
                nextAt = now + next * 1000L;
                reply = replyChanged = true;
            }
            // DR's own answer that none is on: drop a conquest still assumed to run after a missed "has ended"
            else if (line.trim().startsWith("There are currently no active conquests")) {
                replyChanged |= clearAll();
                reply = true;
            }
        }
        if (reply) return replyChanged;
        if (text.contains("\n")) {
            String[] lines = text.split("\n");
            for (int i = 0; i < lines.length; i++) {
                Matcher h = BOARD_HEAD.matcher(lines[i].trim());
                if (!h.matches()) continue;
                List<Entry> rows = new ArrayList<>();
                for (int j = i + 1; j < lines.length; j++) {
                    Matcher r = BOARD_ROW.matcher(lines[j].trim());
                    if (r.matches()) {
                        String hover = hoverFor(hovers, lines[j].trim(), rows.size());
                        rows.add(new Entry(
                                Integer.parseInt(r.group(1)),
                                r.group(2).trim(),
                                Long.parseLong(r.group(3).replace(",", "")),
                                parsePlayers(hover),
                                parseGuildName(hover)));
                    }
                }
                String where = parseLocation(hovers);
                if (finalBoard(h.group(1).trim(), rows, where, now))
                    return false; // the ended conquest's, not a running one
                boolean changed = leaderboard(h.group(1).trim(), rows, now);
                if (where != null) location = where; // after the switch: a different conquest clears the old place
                return changed;
            }
        }
        String s = text.trim();
        Matcher m;
        if ((m = ENDED.matcher(s)).matches()) {
            finish(m.group(1).trim(), now);
            return clearAll();
        }
        if ((m = ACTIVE.matcher(s)).matches()) {
            long mins = (m.group(3) == null ? 0 : Long.parseLong(m.group(3)) * 60)
                    + (m.group(4) == null ? 0 : Long.parseLong(m.group(4)));
            if (mins <= 0) {
                boolean changed = switchTo(m.group(1).trim(), m.group(2).trim());
                return timer.runningUntilTold(m.group(1).trim(), ASSUMED_SECONDS, now) | changed;
            }
            return running(m.group(1).trim(), m.group(2).trim(), mins * 60, false, now);
        }
        if ((m = SOON.matcher(s)).matches()) {
            boolean changed = switchTo(m.group(1).trim(), m.group(2).trim());
            return timer.startsIn(m.group(1).trim(), Long.parseLong(m.group(3)) * 60, now) | changed;
        }
        if ((m = BEGUN.matcher(s)).matches()) {
            boolean changed = switchTo(m.group(1).trim(), m.group(2).trim());
            return timer.runningUntilTold(m.group(1).trim(), ASSUMED_SECONDS, now) | changed;
        }
        return false;
    }

    /** The conquest called {@code ended} just ended: what was known of it is kept for {@link #finished()}. */
    private void finish(String ended, long now) {
        boolean same = name != null && name.equalsIgnoreCase(ended);
        finished = new Finished(
                ++endings, ended, same ? near : null, same ? location : null, same ? board : List.of(), false, now);
    }

    /** The leaderboard printed right after "has ended" belongs to the ended conquest: it is kept as its final board and starts nothing. */
    private boolean finalBoard(String conquest, List<Entry> rows, String where, long now) {
        Finished f = finished;
        if (f == null
                || f.finalBoard()
                || !f.name().equalsIgnoreCase(conquest)
                || now - f.endedAt() > FINAL_BOARD_WINDOW_MS) return false;
        finished = new Finished(
                f.seq(),
                f.name(),
                f.near(),
                where != null ? where : f.location(),
                List.copyOf(rows.size() > BOARD_MAX ? rows.subList(0, BOARD_MAX) : rows),
                true,
                f.endedAt());
        return true;
    }

    private boolean leaderboard(String conquest, List<Entry> rows, long now) {
        boolean changed = switchTo(conquest, null);
        board = List.copyOf(rows.size() > BOARD_MAX ? rows.subList(0, BOARD_MAX) : rows);
        // The board is printed every minute while it runs: it proves the event lives, without saying for how long.
        if (!timer.active(now) || timer.estimated(now))
            return timer.runningUntilTold(conquest, ASSUMED_SECONDS, now) | changed;
        return changed;
    }

    private boolean running(String place, String nearTown, long seconds, boolean exact, long now) {
        boolean changed = switchTo(place, nearTown);
        return timer.reading(place, seconds, exact, now) | changed;
    }

    /** A different conquest than the one followed: its near-town and leaderboard are not the old one's. */
    private boolean switchTo(String conquest, String nearTown) {
        boolean other = name == null || !name.equalsIgnoreCase(conquest);
        if (other) {
            timer.clear();
            board = List.of();
            near = null;
            location = null;
            myPoints = -1;
        }
        name = conquest;
        if (nearTown != null) near = nearTown;
        return other;
    }

    private boolean clearAll() {
        boolean was = timer.clear();
        name = near = location = null;
        board = List.of();
        myPoints = -1;
        return was;
    }

    /** The server or world changed (see {@link EventTimer#worldChanged}). */
    public synchronized void worldChanged(long now) {
        timer.worldChanged(now);
    }

    /** What the last conquest to end left (see {@link Finished}), or null when none ended since the game started. */
    public synchronized Finished finished() {
        return finished;
    }

    /** The conquest's place "x, y, z" from the leaderboard header's hover, or null. */
    public synchronized String location() {
        return location;
    }

    /** When the next conquest starts (ms), or 0 when unknown or already past. */
    public synchronized long nextAt(long now) {
        return nextAt > now ? nextAt : 0;
    }

    /** What to show at {@code now}, or null when no conquest is on (an expired one is dropped here). */
    public synchronized State state(long now) {
        if (!timer.active(now)) {
            if (name != null) clearAll();
            return null;
        }
        return new State(name, near, timer.endsAt(now), timer.startsAt(now), timer.estimated(now), board);
    }
}
