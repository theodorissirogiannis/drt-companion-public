package com.drtheory.companion.core.domain.dungeon;

import com.drtheory.companion.core.chat.parse.DungeonRules;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Reads a dungeon's "Dungeon Modifiers:" line back into a wiki modifier and the quantity it was stacked to. DR scales the
 * numbers of an effect by the quantity ("Each miniboss' armor is increased by 20." becomes "... by 100." at 5x), so the line
 * matches a wiki effect when both are the same text once every number is a placeholder; the quantity is the first number that
 * differs, run over wiki, rounded and kept between 1 and the stack limit (no number that differs: 1).
 */
public final class ModifierLine {

    /** What a line was read as. */
    public record Match(DungeonModifier mod, int quantity) {}

    private static final Pattern NUMBER = Pattern.compile("\\d+(?:[.,]\\d+)?");
    private static final Pattern LEADING = Pattern.compile("^[\\s\\-\\u2022*]+");
    private static final Pattern COLOUR = Pattern.compile("§.");

    private ModifierLine() {}

    /** The line without colour codes, a list dash and curly quotes, in one case. */
    public static String clean(String line) {
        String t = COLOUR.matcher(line).replaceAll("");
        t = LEADING.matcher(t).replaceFirst("");
        return t.replace('’', '\'').replace('‘', '\'').trim().replaceAll("\\s+", " ");
    }

    /** Whether the line is the damage sum DR prints among the modifiers. */
    public static boolean isTotal(String line) {
        return DungeonRules.isDamageSum(clean(line));
    }

    /** The line with every number replaced by {@code #}, lower case. */
    public static String template(String line) {
        return NUMBER.matcher(clean(line)).replaceAll("#").toLowerCase(Locale.ROOT);
    }

    public static List<Double> numbers(String line) {
        List<Double> out = new ArrayList<>();
        Matcher m = NUMBER.matcher(clean(line));
        while (m.find()) out.add(Double.parseDouble(m.group().replace(',', '.')));
        return out;
    }

    /** The wiki modifier {@code line} is and its quantity, or null when no wiki effect has the same text. */
    public static @Nullable Match match(String line, List<DungeonModifier> wiki) {
        String t = template(line);
        List<Double> run = numbers(line);
        for (DungeonModifier w : wiki) {
            if (w.effect().isEmpty() || !template(w.effect()).equals(t)) continue;
            List<Double> base = numbers(w.effect());
            int q = 1;
            for (int i = 0; i < Math.min(run.size(), base.size()); i++) {
                if (run.get(i).equals(base.get(i))) continue;
                if (base.get(i) != 0) q = (int) Math.round(run.get(i) / base.get(i));
                break;
            }
            return new Match(w, Math.max(1, Math.min(Math.max(1, w.stack()), q)));
        }
        return null;
    }
}
