package com.drtheory.companion.core.skills;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * DR's skill tree ("Profile &gt; Skill Tree" dialog), read from the hover texts of its nodes: the first line is the name and the
 * level ({@code Analysis 5/5}), a {@code Current: 15} line the value at that level. A skill modifier's hover has no level
 * ({@code Skill Modifier: Combo Strike}): DR colours that title dark green when the modifier is chosen, yellow when it can be, dark
 * purple otherwise, so a modifier is a node of level 1 or 0 out of 1. The dialog shows one class tree at a time, so each read adds
 * to what is known. Its class tabs tell which tree it shows and which is the player's ({@link #tabs}): the shown tab has no click
 * (so it is the one missing among the clickable tabs) and no "to show it" line, the player's says "Your class.". Pure.
 */
public final class SkillTree {

    /** The dialog's title (colours stripped). */
    public static final String TITLE = "Profile > Skill Tree";

    /** One node: its level, its maximum and DR's value at this level as printed ("15", "0.6/s", "2.5s", "4%"; "" when none). */
    public record Node(String name, int level, int max, String current) {

        /** Whether the player has points in the node (a passive with level 1 or more, a modifier that is chosen). The one rule. */
        public boolean isTaken() {
            return level > 0;
        }

        /** Whether the node is a skill modifier the player chose (a modifier has one level: maximum 1 and taken). */
        public boolean isModifierChosen() {
            return max == 1 && level == 1;
        }

        /** The leading number of {@link #current} ("2.5s" → 2.5), 0 when there is none. */
        public double value() {
            Matcher m = NUMBER.matcher(current);
            return m.find() ? Double.parseDouble(m.group()) : 0;
        }
    }

    /** A node's hover: its text and the colour of its title (-1 when unknown). */
    public record Hover(String text, int rgb) {}

    /** DR's dark green (§2): the title colour of a chosen modifier. */
    public static final int CHOSEN_RGB = 0x00AA00;

    private static final String MODIFIER = "Skill Modifier: ";

    private static final Pattern HEAD = Pattern.compile("^(.+?) (\\d+)/(\\d+)$");
    private static final Pattern CURRENT = Pattern.compile("^Current: (.+)$");
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:\\.\\d+)?");

    private static final String TAB = "The ";
    private static final List<String> CLASSES = List.of("Rogue", "Reaver", "Warrior", "Paladin");

    /** The class tree a dialog shows and the player's class tree (null when the tabs don't say). */
    public record Tabs(@Nullable String shown, @Nullable String mine) {}

    private SkillTree() {}

    /** Which class tree {@code hovers} (the dialog's hover texts) show, and which one is the player's. */
    public static Tabs tabs(List<String> hovers) {
        String shown = null, mine = null;
        Set<String> seen = new HashSet<>();
        for (String h : hovers) {
            String head = h.split("\n", 2)[0].trim();
            if (!head.startsWith(TAB) || !CLASSES.contains(head.substring(TAB.length()))) continue;
            String cls = head.substring(TAB.length());
            seen.add(cls);
            if (!h.contains("to show it")) shown = cls;
            if (h.contains("Your class.")) mine = cls;
        }
        // The shown tab has no click, so a reader of the clickable parts sees only the other three: the shown tree is
        // the
        // one missing, and when none of the three says "Your class." it is the player's own.
        boolean three = seen.size() == CLASSES.size() - 1;
        if (shown == null && three) for (String c : CLASSES) if (!seen.contains(c)) shown = c;
        if (mine == null && shown != null && three) mine = shown;
        return new Tabs(shown, mine);
    }

    /** The levelled nodes among {@code hovers} (each one hover text, lines split by '\n'), by name; modifiers count as not chosen. */
    public static Map<String, Node> nodes(List<String> hovers) {
        return read(hovers.stream().map(h -> new Hover(h, -1)).toList());
    }

    /** The nodes among {@code hovers}, by name: the levelled ones and every skill modifier (level 1 when its title is dark green). */
    public static Map<String, Node> read(List<Hover> hovers) {
        Map<String, Node> out = new LinkedHashMap<>();
        for (Hover hv : hovers) {
            String h = hv.text();
            String[] lines = h.split("\n");
            String head = lines[0].trim();
            if (head.startsWith(MODIFIER) && head.length() > MODIFIER.length()) {
                String name = head.substring(MODIFIER.length()).trim();
                out.put(name, new Node(name, hv.rgb() == CHOSEN_RGB ? 1 : 0, 1, ""));
                continue;
            }
            Matcher m = HEAD.matcher(head);
            if (!m.matches()) continue;
            String current = "";
            for (String l : lines) {
                Matcher c = CURRENT.matcher(l.trim());
                if (c.matches()) current = c.group(1).trim();
            }
            out.put(
                    m.group(1),
                    new Node(m.group(1), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)), current));
        }
        return out;
    }
}
