package com.drtheory.companion.core.text;

import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The first line of a DR nameplate (pure): "Friendly Bandit [Lv 15]" for a mob, "[DOG] Player19 [Lv 105 ROG]" for a player (guild tag in
 * front, class tag in the level brackets), with an optional element mark in front of the name ("☣ Slime"). One reader for every module that
 * needs the name, the level, the class or the guild; the nameplate's health bar and glyphs are read elsewhere.
 *
 * @param name the name as written, after the guild tag (a leading mark stays)
 * @param level the level in the brackets
 * @param classTag the class in the brackets ("ROG"), null for a mob
 * @param guild the guild tag in front ("DOG"), null for none
 * @param nameAt index of the name in the text this was parsed from (the text before the guild tag's trailing spaces)
 * @param nameEnd index just after the name
 * @param bold whether the raw line carries the bold code (an elite)
 * @param glyphs the private-use glyphs of the raw line, each once
 */
public record Nameplate(
        String name,
        int level,
        @Nullable String classTag,
        @Nullable String guild,
        int nameAt,
        int nameEnd,
        boolean bold,
        Set<Integer> glyphs) {

    /** "[Lv 12]", "[Lv. 12]", "[Lv 105 ROG]": group 1 the level, group 2 the class. */
    public static final Pattern TAG = Pattern.compile("\\[Lv\\.? ?(\\d+)(?: (\\w+))?\\]");

    private static final Pattern LINE = Pattern.compile("^(.*?)\\s*" + TAG.pattern() + "$");
    private static final Pattern GUILD = Pattern.compile("^\\[(\\w{1,6})\\]\\s+(.+)$");

    /** Whether the plate is a player's: a class tag is only there for players. */
    public boolean isPlayer() {
        return classTag != null;
    }

    /** The plate's first line from the raw text (colour codes and glyphs allowed), or null when it does not end in a level tag. */
    public static @Nullable Nameplate parse(@Nullable String raw) {
        if (raw == null) return null;
        String line = raw.split("\\R", 2)[0];
        Nameplate p = parseClean(Glyphs.strip(Strip.strip(line)));
        return p == null
                ? null
                : new Nameplate(
                        p.name,
                        p.level,
                        p.classTag,
                        p.guild,
                        p.nameAt,
                        p.nameEnd,
                        line.contains("§l"),
                        Glyphs.codePoints(line));
    }

    /** The plate's first line from text without colour codes: null when it does not end in a level tag. */
    public static @Nullable Nameplate parseClean(@Nullable String text) {
        if (text == null) return null;
        int lead = 0;
        while (lead < text.length() && Character.isWhitespace(text.charAt(lead))) lead++;
        String t = text.trim();
        Matcher m = LINE.matcher(t);
        if (!m.matches()) return null;
        String name = m.group(1);
        int at = lead + m.start(1);
        String guild = null;
        Matcher gm = GUILD.matcher(name);
        if (gm.matches()) {
            guild = gm.group(1);
            at += gm.start(2);
            name = gm.group(2);
        }
        return new Nameplate(
                name, Integer.parseInt(m.group(2)), m.group(3), guild, at, at + name.length(), false, Set.of());
    }

    /** The level of the first level tag in a name without colour codes, if it has one. */
    public static OptionalInt levelTag(@Nullable String clean) {
        if (clean == null) return OptionalInt.empty();
        Matcher m = TAG.matcher(clean);
        return m.find() ? OptionalInt.of(Integer.parseInt(m.group(1))) : OptionalInt.empty();
    }

    /** Whether the text has a level tag with a class ("[Lv 20 REV]") anywhere: the sign of a player's plate. */
    public static boolean hasClassTag(@Nullable String clean) {
        if (clean == null) return false;
        Matcher m = TAG.matcher(clean);
        while (m.find()) if (m.group(2) != null) return true;
        return false;
    }

    /** The name without its level tags and the spaces in front of them. */
    public static String withoutLevelTag(String clean) {
        return Pattern.compile("\\s*" + TAG.pattern()).matcher(clean).replaceAll("");
    }
}
