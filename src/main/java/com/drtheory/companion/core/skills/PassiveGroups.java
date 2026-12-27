package com.drtheory.companion.core.skills;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Smart grouping of the passive rows (owner, 2026-12-26): the rows of one {@link Passives.Group} (start of fight, low HP,
 * stacking, nearby) that share their timer become one line with a short label and the members' short texts. Kill rows, modifiers
 * and the rest never merge. Generic by group, so a node added to a group joins its line by itself. Pure: no font, no settings.
 */
public final class PassiveGroups {

    private PassiveGroups() {}

    /** The label of a merged line, by the group its members share. */
    private static final Map<Passives.Group, String> LABELS = Map.of(
            Passives.Group.FIGHT_START, "Start",
            Passives.Group.LOW_HP, "<50%",
            Passives.Group.STACKING, "Stacks",
            Passives.Group.NEARBY, "Nearby");

    /** A condition a member keeps inside a merged line (Undying works below 25 %, the line's label says 50 %). */
    private static final Map<String, String> NOTES = Map.of("Undying", "<25% ");

    /** A leading "+5%" or "+0.75" of a short text, and the rest. */
    private static final Pattern LEAD = Pattern.compile("^(\\+\\d+(?:\\.\\d+)?%?) (.+)$");

    /**
     * One entry of the passive list: a single row ({@code label} null, one member) or a merged line.
     *
     * @param label the merged line's label, null for a single row
     * @param members the rows it stands for, in input order
     */
    public record Entry(String label, List<Passives.Line> members) {

        public boolean grouped() {
            return label != null;
        }

        /** The row a single entry is, or the member whose timer, stacks or held marker a merged line shows. */
        public Passives.Line timer() {
            Passives.Line best = members.get(0);
            for (Passives.Line l : members) if (fill(l) > fill(best)) best = l;
            return best;
        }

        /** The members' short texts, the number and unit they share written once (see {@link #collapse}). */
        public List<String> tokens() {
            List<String> raw = new ArrayList<>();
            for (Passives.Line l : members) raw.add(NOTES.getOrDefault(l.name(), "") + l.text());
            return collapse(raw);
        }
    }

    /** How full a stacking row is (0 for any other). */
    private static float fill(Passives.Line l) {
        return l.max() > 0 ? l.stacks() / (float) l.max() : 0F;
    }

    /**
     * {@code lines} with the mergeable rows of a group joined: two or more rows of a group that start and end together (a held
     * row has no end). The merged line takes the place of its first member.
     */
    public static List<Entry> merge(List<Passives.Line> lines) {
        Map<String, List<Passives.Line>> by = new LinkedHashMap<>();
        for (Passives.Line l : lines) {
            String key = key(l);
            if (key != null) by.computeIfAbsent(key, k -> new ArrayList<>()).add(l);
        }
        List<Entry> out = new ArrayList<>();
        java.util.Set<String> done = new java.util.HashSet<>();
        for (Passives.Line l : lines) {
            String key = key(l);
            List<Passives.Line> same = key == null ? null : by.get(key);
            if (same == null || same.size() < 2) out.add(new Entry(null, List.of(l)));
            else if (done.add(key)) out.add(new Entry(LABELS.get(Passives.group(l.name())), List.copyOf(same)));
        }
        return out;
    }

    /** The timer a row shares with the rows it may merge with, null when its group never merges. */
    private static String key(Passives.Line l) {
        Passives.Group g = Passives.group(l.name());
        if (!LABELS.containsKey(g)) return null;
        boolean starts = g == Passives.Group.FIGHT_START || g == Passives.Group.STACKING;
        return g + "|" + (starts ? l.start() : 0) + "|" + l.end() + "|" + l.held();
    }

    /** "+5% Acc", "+5% Execute" as "+5% Acc", "Execute" when every text opens with the same number and unit; else unchanged. */
    static List<String> collapse(List<String> texts) {
        if (texts.size() < 2) return texts;
        String lead = null;
        List<String> rest = new ArrayList<>();
        for (String t : texts) {
            Matcher m = LEAD.matcher(t);
            if (!m.matches() || (lead != null && !lead.equals(m.group(1)))) return texts;
            lead = m.group(1);
            rest.add(m.group(2));
        }
        List<String> out = new ArrayList<>(texts);
        for (int i = 1; i < out.size(); i++) out.set(i, rest.get(i));
        return out;
    }

    /**
     * A merged line's text on at most two lines at full size: the label, then the tokens joined by ", ", wrapped between tokens
     * where a line would pass {@code maxWidth}. A second line that is still too long loses its last tokens to an ellipsis (never
     * shrinks the text). {@code width} measures a string.
     */
    public static List<String> wrap(String label, List<String> tokens, int maxWidth, ToIntFunction<String> width) {
        String head = label + " · ";
        String first = head;
        int i = 0;
        while (i < tokens.size()) {
            String piece = tokens.get(i) + (i < tokens.size() - 1 ? "," : "");
            String sep = i == 0 ? "" : " ";
            if (i > 0 && width.applyAsInt(first + sep + piece) > maxWidth) break;
            first += sep + piece;
            i++;
        }
        if (i >= tokens.size()) return List.of(first);
        StringBuilder second = new StringBuilder();
        for (int j = i; j < tokens.size(); j++) {
            String piece = tokens.get(j) + (j < tokens.size() - 1 ? "," : "");
            String next = second.length() == 0 ? piece : second + " " + piece;
            if (width.applyAsInt(next) > maxWidth && second.length() > 0) {
                if (second.charAt(second.length() - 1) == ',') second.setLength(second.length() - 1);
                second.append('…');
                break;
            }
            second = new StringBuilder(next);
        }
        return List.of(first, second.toString());
    }
}
