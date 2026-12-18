package com.drtheory.companion.feature.death;

import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.text.Strip;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Who killed whom, read from DR's kill line with its colour codes ({@code "[DOG] Victim was slain by Killer with Weapon."}, "eliminated"
 * in a conquest). The same line names a mob or a player as the killer; what tells them apart is the killer's own text: a guild tag or a
 * rank ({@code S++}, {@code STAFF}) only a player has, the verb "eliminated" is only used for players, and a name of several words with
 * neither is a mob. A single plain word ({@code Aristhena}, {@code Voidling}) can be either: the caller checks it against the players it
 * knows. The colour of the name is the tier colour of a mob (white T1, green T2, aqua T3, purple T4, yellow T5). Pure.
 *
 * @param victim the victim's name
 * @param eliminated the verb was "eliminated" (conquest PvP)
 * @param name the killer's name without tag, rank and symbols: a player's name, or a mob's whole name
 * @param tagged the killer has a guild tag or a rank, so it is a player
 * @param singleWord the name is one plain word, so a player or a one-word mob
 * @param colourTier the tier of the killer's name colour (0 = none)
 */
public record SlainLine(
        String victim, boolean eliminated, String name, boolean tagged, boolean singleWord, int colourTier) {

    private static final Pattern LINE = Pattern.compile("^(.*?) was (slain|eliminated) by (.+)$");
    private static final Pattern GUILD_TAG = Pattern.compile("^\\[[^\\]\\s]{1,8}]$");
    private static final Pattern RANK = Pattern.compile("^(?:S\\+{0,2}|STAFF|SUB\\+{0,2})$");
    private static final Pattern PLAYER_NAME = Pattern.compile("^\\w{3,16}$");

    /** Reads the kill line; empty when the text is not one. */
    public static Optional<SlainLine> parse(String raw) {
        if (raw == null) return Optional.empty();
        Matcher m = LINE.matcher(raw.trim());
        if (!m.matches()) return Optional.empty();
        String victim = lastWord(Strip.strip(m.group(1)).trim());
        String rest = m.group(3);
        int with = rest.indexOf(" with ");
        String killerRaw = with < 0 ? rest : rest.substring(0, with);
        killerRaw = killerRaw.replaceAll("[.]?(?:§r)*[.]?$", "");
        String clean = Strip.strip(killerRaw).trim();
        List<String> words = List.of(clean.split("\\s+"));
        int i = 0;
        boolean tagged = false;
        // symbols in front of a mob's name (an elite's mark): no letter or digit, so never part of a player's tag or
        // name
        while (i < words.size() - 1 && !words.get(i).matches(".*[\\p{L}\\p{N}].*")) i++;
        while (i < words.size() - 1
                && (GUILD_TAG.matcher(words.get(i)).matches()
                        || RANK.matcher(words.get(i)).matches())) {
            tagged = true;
            i++;
        }
        String name = String.join(" ", words.subList(i, words.size())).trim();
        boolean single =
                !tagged && words.size() - i == 1 && PLAYER_NAME.matcher(name).matches();
        boolean taggedPlayer = tagged && PLAYER_NAME.matcher(name).matches();
        return Optional.of(new SlainLine(
                victim, "eliminated".equals(m.group(2)), name, taggedPlayer, single, colourTier(killerRaw)));
    }

    /**
     * The killer is a player: the line says "eliminated", the name has a guild tag or rank, or it is one plain word that {@code online}
     * confirms as a player.
     */
    public boolean isPlayer(java.util.function.Predicate<String> online) {
        return eliminated || tagged || (singleWord && online.test(name));
    }

    /** The tier colour of the killer's name: the last colour code of the killer's text. */
    static int colourTier(String killerRaw) {
        char last = 0;
        for (int i = 0; i + 1 < killerRaw.length(); i++) {
            if (killerRaw.charAt(i) != '§') continue;
            char c = Character.toLowerCase(killerRaw.charAt(i + 1));
            if ("0123456789abcdef".indexOf(c) >= 0) last = c;
        }
        return last == 0 ? 0 : Tier.fromColourCode(last).number();
    }

    private static String lastWord(String s) {
        int sp = s.lastIndexOf(' ');
        return sp < 0 ? s : s.substring(sp + 1);
    }
}
