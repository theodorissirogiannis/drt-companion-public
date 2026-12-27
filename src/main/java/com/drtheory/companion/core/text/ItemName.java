package com.drtheory.companion.core.text;

import com.drtheory.companion.core.domain.Rarity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The "Rarity [Lv N]" line of an item's lore and name (pure). The rarity words are those of {@link Rarity} (Red Mythic included) and
 * Unique, which DR prints for its unique items and which is no gear rarity; one list for every module that reads the line.
 *
 * @param id the rarity as an enum-style name: {@code "EPIC"}, {@code "RED_MYTHIC"}, {@code "UNIQUE"}
 * @param level the level in the brackets, 0 when the line has none
 */
public record ItemName(String id, int level) {

    private static final String WORDS = words();
    private static final Pattern ONLY = Pattern.compile("^(" + WORDS + ")$");
    private static final Pattern EXACT = Pattern.compile("^(" + WORDS + ")\\s*\\[Lv (\\d+)]\\s*$");
    private static final Pattern HEAD = Pattern.compile("^(" + WORDS + ")\\b.*?\\[Lv (\\d+)]");
    private static final Pattern TRAILING = Pattern.compile("(?:Transmuted )?(" + WORDS + ")(?: \\[Lv (\\d+)\\])?$");

    private static String words() {
        List<String> all = new ArrayList<>();
        for (Rarity r : Rarity.values()) all.add(r.display());
        all.add("Unique");
        all.sort(Comparator.comparingInt(String::length).reversed());
        return String.join("|", all);
    }

    /** The gear rarity, null for Unique. */
    public @Nullable Rarity rarity() {
        return Rarity.parse(id);
    }

    /** Whether {@code clean} is only a rarity word ("Epic"): the line that ends a lore block. */
    public static boolean isRarityWord(@Nullable String clean) {
        return clean != null && ONLY.matcher(clean).matches();
    }

    /** The whole line "Epic [Lv 40]" (nothing else on it), or null. */
    public static @Nullable ItemName exact(@Nullable String clean) {
        return clean == null ? null : of(EXACT, clean.trim());
    }

    /** A line that starts with a rarity and carries a level tag later ("Epic Sword [Lv 40]"), or null. */
    public static @Nullable ItemName head(@Nullable String clean) {
        return clean == null ? null : of(HEAD, clean);
    }

    /** A line that ends in a rarity with an optional level tag ("Transmuted Epic [Lv 40]", "Epic"), or null; the level is 0 without one. */
    public static @Nullable ItemName trailing(@Nullable String clean) {
        return clean == null ? null : of(TRAILING, clean);
    }

    private static @Nullable ItemName of(Pattern p, String clean) {
        Matcher m = p.matcher(clean);
        if (!m.find()) return null;
        String lv = m.group(2);
        return new ItemName(
                m.group(1).toUpperCase(Locale.ROOT).replace(' ', '_'), lv == null ? 0 : Integer.parseInt(lv));
    }
}
