package com.drtheory.companion.core.domain.profile;

import com.drtheory.companion.core.domain.Shard;
import com.drtheory.companion.core.domain.profile.ProfileReading.TrinketSlot;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Parsers for the hover texts of the Profile menu (L): stat tooltips with their sources, skill nodes, the trinket slots
 * and the shard marker. Pure text in, records out; a hover is its lines joined by {@code \n}.
 */
public final class ProfileText {

    private static final String NUM = "[+-]?\\d[\\d,]*(?:\\.\\d+)?";
    private static final String RANGE = NUM + "(?:\\s*-\\s*" + NUM + ")?";

    /** {@code Name: 57%}, {@code Name: 607 - 619}, {@code Name: 10%/s}. */
    private static final Pattern STAT_HEAD = Pattern.compile("^([^:]+): (" + RANGE + ")\\s*(%?/?s?%?)$");

    /** A complete source line, label then value. */
    private static final Pattern SOURCE = Pattern.compile("^(.+?):\\s*(" + RANGE + ")\\s*%?$");

    private static final Pattern NODE_HEAD = Pattern.compile("^(.+) (\\d+)/(\\d+)$");
    private static final Pattern SLOT = Pattern.compile("(Ring|Amulet|Glove|Lure|Relic|Armor) slot");
    private static final Set<String> ATTRIBUTES = Set.of("Strength", "Dexterity", "Intelligence", "Vitality");
    private static final Pattern BUFF = Pattern.compile("Buff|Beacon|Hot Zone|Boost");
    private static final Pattern TRINKET = Pattern.compile("\\b(Ring|Amulet|Relic|Glove|Gloves|Lure|Charm)\\b");

    /** Skill nodes known to feed stat breakdowns when no tree has been read yet. */
    private static final Set<String> DEFAULT_PASSIVES = Set.of(
            "Grave Robber",
            "Greedy",
            "Vicious",
            "Precision",
            "Swift",
            "Adrenaline",
            "Analysis",
            "Ambush",
            "Sword Mastery",
            "Shadowmeld",
            "Recuperation",
            "Underdog",
            "Adroitness");

    private ProfileText() {}

    /** The first number in {@code text} (the midpoint of a range, thousands commas removed), 0 when it has none. */
    public static double number(String text) {
        Matcher m = Pattern.compile("(" + NUM + ")(?:\\s*-\\s*(" + NUM + "))?").matcher(text);
        if (!m.find()) return 0;
        double a = Double.parseDouble(m.group(1).replace(",", ""));
        if (m.group(2) == null) return a;
        return (a + Double.parseDouble(m.group(2).replace(",", ""))) / 2;
    }

    private static List<String> lines(String hover) {
        List<String> out = new ArrayList<>();
        for (String l : hover.replace("\r", "").split("\n", -1)) out.add(l.strip());
        return out;
    }

    /** True when {@code hover} is a stat tooltip: its first line is {@code <Name>: <number>}. */
    public static boolean isStat(String hover) {
        return STAT_HEAD.matcher(lines(hover).get(0)).matches();
    }

    /** The stat in a tooltip, its sources classified with the built-in passive names; null when it is not a stat. */
    public static @Nullable StatLine stat(String hover) {
        return stat(hover, DEFAULT_PASSIVES);
    }

    /** The stat in a tooltip; {@code passives} are the skill nodes read from the tree (a source named by one is a PASSIVE). */
    public static @Nullable StatLine stat(String hover, Set<String> passives) {
        List<String> ls = lines(hover);
        Matcher h = STAT_HEAD.matcher(ls.get(0));
        if (!h.matches()) return null;
        int blank = 1;
        while (blank < ls.size() && !ls.get(blank).isEmpty()) blank++;
        List<Source> sources = new ArrayList<>();
        StringBuilder pending = new StringBuilder();
        for (int i = blank + 1; i < ls.size(); i++) {
            String l = ls.get(i);
            if (l.isEmpty()) continue;
            if (pending.length() > 0) pending.append(' ');
            pending.append(l);
            Matcher s = SOURCE.matcher(pending);
            if (s.matches()) {
                String label = s.group(1).strip();
                sources.add(new Source(label, kindOf(label, passives), number(s.group(2))));
                pending.setLength(0);
            }
        }
        String unit = h.group(3);
        return new StatLine(h.group(1).strip(), h.group(2).strip() + unit, number(h.group(2)), unit, sources);
    }

    /** What a breakdown line's label comes from. */
    public static SourceKind kindOf(String label, Set<String> passives) {
        if (label.startsWith("[+")) return SourceKind.GEAR;
        if (label.startsWith("Guild Village")) return SourceKind.GUILD;
        if (label.equals("Base Value")) return SourceKind.BASE;
        if (BUFF.matcher(label).find()) return SourceKind.BUFF;
        if (ATTRIBUTES.contains(label)) return SourceKind.ATTRIBUTE;
        if (passives.contains(label)) return SourceKind.PASSIVE;
        if (TRINKET.matcher(label).find()) return SourceKind.TRINKET;
        return SourceKind.OTHER;
    }

    /** True when {@code hover} is a skill node: {@code <Node> r/max}, {@code Active: <name>} or {@code Skill Modifier: <name>}. */
    public static boolean isSkillNode(String hover) {
        String first = lines(hover).get(0);
        return first.startsWith("Active: ")
                || first.startsWith("Skill Modifier: ")
                || NODE_HEAD.matcher(first).matches();
    }

    /** The skill node in a tooltip, or null when it is not one. */
    public static @Nullable SkillNode skillNode(String hover) {
        List<String> ls = lines(hover);
        String first = ls.get(0);
        String current = "";
        String next = "";
        for (String l : ls) {
            if (l.startsWith("Current: "))
                current = l.substring("Current: ".length()).strip();
            else if (l.startsWith("Next Level: "))
                next = l.substring("Next Level: ".length()).strip();
        }
        if (first.startsWith("Active: "))
            return new SkillNode(first.substring(8).strip(), SkillNode.Kind.ACTIVE, 0, 0, current, next);
        if (first.startsWith("Skill Modifier: "))
            return new SkillNode(first.substring(16).strip(), SkillNode.Kind.MODIFIER, 0, 0, current, next);
        Matcher m = NODE_HEAD.matcher(first);
        if (!m.matches()) return null;
        return new SkillNode(
                m.group(1).strip(),
                SkillNode.Kind.PASSIVE,
                Integer.parseInt(m.group(2)),
                Integer.parseInt(m.group(3)),
                current,
                next);
    }

    /** A skill tree's header: its name, the points spent in it and whether it is the player's class. */
    public record TreeHeader(String name, int points, boolean mine) {}

    private static final Pattern POINTS = Pattern.compile("^(\\d+|No) points? spent here\\.$");

    /** The tree a hover heads ({@code The Rogue / 100 points spent here. / Your class.}); a tab button ("to show it") is not one. */
    public static @Nullable TreeHeader treeHeader(String hover) {
        List<String> ls = lines(hover);
        if (ls.size() < 2 || ls.stream().anyMatch(l -> l.endsWith("to show it") || l.startsWith("to show")))
            return null;
        Matcher m = POINTS.matcher(ls.get(1));
        if (!m.matches()) return null;
        int pts = m.group(1).equals("No") ? 0 : Integer.parseInt(m.group(1));
        return new TreeHeader(ls.get(0), pts, ls.contains("Your class."));
    }

    /** The shard a Shards-page hover marks as the current one ({@code NA-1 ... You're on this shard.}), else null. */
    public static @Nullable Shard currentShard(String hover) {
        List<String> ls = lines(hover);
        if (!ls.contains("You're on this shard.")) return null;
        String name = ls.get(0).toUpperCase(Locale.ROOT);
        return name.matches("[A-Z]{2,5}(?:-[A-Z0-9]+)+") ? Shard.of(name) : null;
    }

    /** The trinket slots in the page's visible text ({@code Amulet slotAmulet of Fortune}): each slot word and the name after it. */
    public static List<TrinketSlot> trinkets(String visible) {
        List<TrinketSlot> out = new ArrayList<>();
        Matcher m = SLOT.matcher(visible);
        List<int[]> at = new ArrayList<>();
        List<String> slots = new ArrayList<>();
        while (m.find()) {
            at.add(new int[] {m.start(), m.end()});
            slots.add(m.group(1));
        }
        for (int i = 0; i < at.size(); i++) {
            int to = i + 1 < at.size() ? at.get(i + 1)[0] : visible.length();
            String name = visible.substring(at.get(i)[1], to).strip();
            if (!name.isEmpty()) out.add(new TrinketSlot(slots.get(i), name));
        }
        return out;
    }
}
