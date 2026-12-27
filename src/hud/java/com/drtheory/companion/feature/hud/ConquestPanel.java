package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.domain.worldevent.Conquest;
import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToIntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DR's objectives panel inside a conquest (debug/2026-12-02_16-53-35): after the Headhunter block it adds an entry whose texts read, in order,
 * {@code "Frostspi."} (the conquest's name cut short and wrapped around the rest), {@code "17m 25s left"}, {@code "Peak"} and {@code "Points: 0"}.
 * The name is not trusted from the panel (the conquest tracker has it whole); the time left and the points are read from any text of the panel.
 * Also builds the inside-conquest bar. Pure.
 */
public final class ConquestPanel {

    private static final Pattern LEFT =
            Pattern.compile("^(?:(\\d+)h\\s*)?(?:(\\d+)m\\s*)?(?:(\\d+)s)?\\s*left$", Pattern.CASE_INSENSITIVE);
    private static final Pattern POINTS = Pattern.compile("^Points:\\s*([\\d,]+)$", Pattern.CASE_INSENSITIVE);

    /** What the panel says: seconds left (-1 = not read) and the panel's points (-1 = not read). */
    public record Reading(long seconds, long points) {
        public boolean any() {
            return seconds >= 0 || points >= 0;
        }
    }

    /** Seconds in "17m 25s left" / "1h 2m left" / "45s left", or -1 when the text is not a time left. */
    public static long parseLeft(String text) {
        if (text == null) return -1;
        Matcher m = LEFT.matcher(text.trim());
        if (!m.matches() || (m.group(1) == null && m.group(2) == null && m.group(3) == null)) return -1;
        return (m.group(1) == null ? 0 : Long.parseLong(m.group(1)) * 3600)
                + (m.group(2) == null ? 0 : Long.parseLong(m.group(2)) * 60)
                + (m.group(3) == null ? 0 : Long.parseLong(m.group(3)));
    }

    /** The points in "Points: 1,240", or -1. */
    public static long parsePoints(String text) {
        if (text == null) return -1;
        Matcher m = POINTS.matcher(text.trim());
        return m.matches() ? Long.parseLong(m.group(1).replace(",", "")) : -1;
    }

    /** Reads the texts of one panel entry (title, then each row's text). */
    public static Reading read(List<String> texts) {
        long secs = -1, pts = -1;
        for (String t : texts) {
            long s = parseLeft(t);
            if (s >= 0) secs = s;
            long p = parsePoints(t);
            if (p >= 0) pts = p;
        }
        return new Reading(secs, pts);
    }

    /** Reads every entry of the panel (the wrapped name may land in any of them); the last reading of each value wins. */
    public static Reading read(DrPanels.Panel pn) {
        long secs = -1, pts = -1;
        if (pn != null && pn.objectives)
            for (DrPanels.Objective o : pn.goals) {
                Reading r = read(o.texts());
                if (r.seconds() >= 0) secs = r.seconds();
                if (r.points() >= 0) pts = r.points();
            }
        return new Reading(secs, pts);
    }

    /** Whether the entry is the conquest's own ("time left" or "Points:" among its texts), so the bar list does not show it a second time. */
    public static boolean isEntry(DrPanels.Objective o) {
        return read(o.texts()).any();
    }

    /**
     * The bar inside a conquest: a timer row ({@code seconds} left, labelled with the name), the panel's points, the player's own points from the
     * status reply when known. {@code name} may be null (the tracker does not know it); a time or points not read are left out.
     */
    public static DrPanels.Objective bar(String name, Reading r, long myPoints, long now) {
        DrPanels.Objective o = new DrPanels.Objective();
        o.title = "Conquest";
        o.kind = DrPanels.Kind.CONQUEST;
        String label = name == null || name.isBlank() ? "Time left" : name;
        if (r.seconds() >= 0) o.rows.add(new Object[] {"timer", "", r.seconds(), now, label});
        else if (name != null && !name.isBlank()) o.rows.add(new Object[] {"text", name});
        if (r.points() >= 0)
            o.rows.add(new Object[] {"text", "Points: " + String.format(Locale.ROOT, "%,d", r.points())});
        if (myPoints >= 0 && myPoints != r.points())
            o.rows.add(new Object[] {"text", "You: " + String.format(Locale.ROOT, "%,d", myPoints) + " points"});
        return o;
    }

    /** The board as small-print lines: "Top guilds" then "1. DOG 6,336", the player's own guild in green and bold. Empty for no rows. */
    public static List<String> boardLines(List<Conquest.Entry> board, String myGuild) {
        List<String> out = new ArrayList<>();
        if (board == null || board.isEmpty()) return out;
        out.add("§7Top guilds");
        for (Conquest.Entry e : board) {
            boolean mine = myGuild != null && !myGuild.isBlank() && e.guild().equalsIgnoreCase(myGuild.trim());
            out.add((mine ? "§a§l" : "§f") + e.rank() + ". " + e.guild() + " §e"
                    + String.format(Locale.ROOT, "%,d", e.points()) + players(e));
        }
        return out;
    }

    /** The row's top players in muted text, " §7(Player1 300, Player42 120)", or "" for a row without any. */
    static String players(Conquest.Entry e) {
        if (e.top().isEmpty()) return "";
        StringBuilder b = new StringBuilder(" §7(");
        for (int i = 0; i < e.top().size(); i++)
            b.append(i > 0 ? ", " : "")
                    .append(e.top().get(i).name())
                    .append(' ')
                    .append(String.format(Locale.ROOT, "%,d", e.top().get(i).points()));
        return b.append(')').toString();
    }

    /** The indent of a wrapped board row's later lines. */
    public static final String BOARD_INDENT = "   ";

    /** The board, wrapped to {@code maxW} (the font's width of a string), later lines of a row indented. Its height is the line count. */
    public static List<String> wrappedBoard(
            List<Conquest.Entry> board, String myGuild, int maxW, ToIntFunction<String> width) {
        List<String> out = new ArrayList<>();
        for (String l : boardLines(board, myGuild)) out.addAll(TextWrap.wrap(l, maxW, BOARD_INDENT, width));
        return out;
    }

    private ConquestPanel() {}
}
