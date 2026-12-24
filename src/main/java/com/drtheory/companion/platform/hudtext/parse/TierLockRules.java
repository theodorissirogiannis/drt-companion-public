package com.drtheory.companion.platform.hudtext.parse;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The chat lines about the tier lock (colour codes already removed): the three lines {@code /tierlock} prints, "Tier N will unlock
 * in …", "Tier N has been unlocked!" and the level-up line. An ordered list of named rules; a line is read by the first rule that
 * matches it whole. Pure.
 */
public final class TierLockRules {

    /** What a line said. */
    public sealed interface Reading {
        /** "Your unlocked tiers: T1, T2". */
        record Unlocked(List<Integer> tiers) implements Reading {}

        /** One entry of "Timed unlocks: T3 in 25m 25s, T4 in 1d 17h 25m 25s". */
        record Timed(int tier, long seconds) implements Reading {}

        /** "Complete X to unlock tier N. Reach level L to use tier N." ({@code dungeon} null when only the level is named). */
        record Need(int tier, @Nullable String dungeon, int level) implements Reading {}

        /** "Tier N will unlock in 4m 33s." */
        record WillUnlock(int tier, long seconds) implements Reading {}

        /** "Tier N has been unlocked!" */
        record TimerOver(int tier) implements Reading {}

        /** "You are now level L, with tiers up to N unlocked." */
        record LevelUp(int level, int tiersUpTo) implements Reading {}
    }

    private static final String DUR = "((?:\\d+\\s*[dhms]\\s*)+)";
    private static final Pattern DUR_PART = Pattern.compile("(\\d+)\\s*([dhms])");

    private record Rule(String id, Pattern pattern, Function<Matcher, List<Reading>> read) {}

    /** The rules in the order they are tried. */
    private static final List<Rule> RULES = List.of(
            new Rule("unlocked-tiers", Pattern.compile("Your unlocked tiers:\\s*(T\\d(?:\\s*,\\s*T\\d)*)\\s*"), m -> {
                List<Integer> tiers = new ArrayList<>();
                Matcher t = Pattern.compile("T(\\d)").matcher(m.group(1));
                while (t.find()) tiers.add(Integer.parseInt(t.group(1)));
                return List.of(new Reading.Unlocked(tiers));
            }),
            new Rule("timed-unlocks", Pattern.compile("Timed unlocks:\\s*(.+?)\\s*"), m -> {
                List<Reading> out = new ArrayList<>();
                Matcher e = Pattern.compile("T(\\d)\\s+in\\s+" + DUR).matcher(m.group(1));
                while (e.find()) out.add(new Reading.Timed(Integer.parseInt(e.group(1)), seconds(e.group(2))));
                return out;
            }),
            new Rule(
                    "complete-dungeon",
                    Pattern.compile(
                            "Complete (.+?) to unlock tier (\\d)\\.(?: Reach level (\\d+) to use tier \\2\\.)?\\s*"),
                    m -> List.of(new Reading.Need(
                            Integer.parseInt(m.group(2)),
                            m.group(1),
                            m.group(3) == null ? 0 : Integer.parseInt(m.group(3))))),
            new Rule(
                    "reach-level",
                    Pattern.compile("Reach level (\\d+) to use tier (\\d)\\.\\s*"),
                    m -> List.of(new Reading.Need(Integer.parseInt(m.group(2)), null, Integer.parseInt(m.group(1))))),
            new Rule(
                    "will-unlock",
                    Pattern.compile(
                            "Tier (\\d) will unlock in " + DUR + "\\.(?: You can play it as soon as it does\\.)?\\s*"),
                    m -> List.of(new Reading.WillUnlock(Integer.parseInt(m.group(1)), seconds(m.group(2))))),
            new Rule(
                    "timer-over",
                    Pattern.compile("Tier (\\d) has been unlocked!\\s*"),
                    m -> List.of(new Reading.TimerOver(Integer.parseInt(m.group(1))))),
            new Rule(
                    "level-up",
                    Pattern.compile("You are now level (\\d+), with tiers up to (\\d) unlocked\\.\\s*"),
                    m -> List.of(new Reading.LevelUp(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))))));

    /** The ids of the rules, in order (pinned by the tests). */
    public static List<String> ruleIds() {
        return RULES.stream().map(Rule::id).toList();
    }

    /** What a chat line says about the tier lock; empty for any other line. */
    public static List<Reading> parse(String clean) {
        if (clean == null) return List.of();
        String line = clean.trim();
        for (Rule r : RULES) {
            Matcher m = r.pattern().matcher(line);
            if (m.matches()) return r.read().apply(m);
        }
        return List.of();
    }

    /** "1d 17h 25m 25s" in seconds. */
    public static long seconds(String duration) {
        long total = 0;
        Matcher m = DUR_PART.matcher(duration);
        while (m.find()) {
            long n = Long.parseLong(m.group(1));
            total += switch (m.group(2)) {
                case "d" -> n * 86_400L;
                case "h" -> n * 3_600L;
                case "m" -> n * 60L;
                default -> n;
            };
        }
        return total;
    }

    /** The first reading of a line, if any. */
    public static Optional<Reading> first(String clean) {
        return parse(clean).stream().findFirst();
    }

    private TierLockRules() {}
}
