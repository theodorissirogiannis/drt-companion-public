package com.drtheory.companion.core.domain.stats;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * A guild chat line {@code [TAG] <player> upgraded the <building>'s '<perk>' level to N.}
 *
 * @param building e.g. {@code Weaponsmith}
 * @param perk e.g. {@code Item Find Bonus}
 * @param level the new level
 */
public record GuildPerkLine(String building, String perk, int level) {

    private static final Pattern LINE = Pattern.compile("^.*? upgraded the (.+?)'s '(.+?)' level to (\\d+)\\.?\\s*$");

    private static final Map<String, Find> FIND =
            Map.of("Item Find Bonus", Find.ITEM, "Gem Find Bonus", Find.GEM, "Key Find Bonus", Find.KEY);

    /** The line parsed, or null when it is not a perk upgrade. */
    public static @Nullable GuildPerkLine of(String chat) {
        Matcher m = LINE.matcher(chat);
        return m.matches() ? new GuildPerkLine(m.group(1), m.group(2), Integer.parseInt(m.group(3))) : null;
    }

    /** The find this perk raises, or null for any other perk. */
    public @Nullable Find find() {
        return FIND.get(perk);
    }

    /** The percent one level adds, read from {@code guild.json} ({@link GuildPerks}); 0 for a perk that is not a find. */
    public double step() {
        return GuildPerks.step(perk);
    }
}
