package com.drtheory.companion.feature.wiki.model;

import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.platform.wiki.WikiEnv;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The small text helpers the wiki's lines share: search matching, tier colours and tags, stat ranges, densities. */
public final class WikiText {

    private static final Pattern EFFECT_RANGE = Pattern.compile("^(\\d+)% (.*) \\((\\d+-\\d+)\\)$");

    private static final Pattern STAT_RANGE = Pattern.compile("^(.+?):\\s*([^()]*?)\\s*\\((.+)\\)\\s*$");

    private WikiText() {}

    static boolean has(String s, String q) {
        return s != null && s.toLowerCase(Locale.ROOT).contains(q);
    }

    public static String tc(int tier) {
        return "§" + Theme.tierCode(Tier.of(tier));
    }

    public static String tierTag(int tier) {
        return tier > 0 ? tc(tier) + "T" + tier : "§7—";
    }

    /** "Plains of Cyrene › Stonehenge · -940, 70, 745" — where a place is, like the elite lines. */
    static String where(WikiEnv env, String region, WorldCatalog.Place p) {
        String sub = WorldCatalog.locate(p.x(), p.z())[1];
        return "§7" + region + (sub != null ? " › " + sub : "") + " §8· §7" + env.coords(p);
    }

    /**
     * "3:Mid,4:High" is "T3 Mid · T4 High": each mob tier with its density, the density in the rarity colour of the DRT chat (very low =
     * common, low = uncommon, mid = rare, high = epic, highest = legendary).
     */
    static String densityText(WikiEnv env, String tiers) {
        StringBuilder b = new StringBuilder();
        for (WikiEnv.TierDensity td : env.parseTiers(tiers)) {
            if (b.length() > 0) b.append(" §8· ");
            b.append(tc(td.tier())).append("T").append(td.tier());
            if (td.density() == null) continue;
            String rarity = switch (td.density()) {
                case "Very Low" -> "COMMON";
                case "Low" -> "UNCOMMON";
                case "Mid" -> "RARE";
                case "High" -> "EPIC";
                default -> "LEGENDARY";
            };
            b.append(' ').append('§').append(Rarity.codeOf(rarity)).append(td.density());
        }
        return b.length() == 0 ? "§8no mobs recorded" : b.toString();
    }

    /** "HP: +118 (111-120)" → "HP 111-120"; "ENERGY REGEN: +5.13/s (5.06-5.34)" → "ENERGY REGEN 5.06-5.34/s". */
    static String statRange(String line) {
        Matcher m = STAT_RANGE.matcher(line);
        if (!m.matches()) return line;
        String v = m.group(2), unit = v.endsWith("%") ? "%" : v.contains("/s") ? "/s" : "";
        return m.group(1) + " §f" + m.group(3) + unit;
    }

    /** "40% chance to … (25-50)" → "25-50% chance to …"; "DEX: +278 (275-300)" → "DEX 275-300". */
    static String effect(String line) {
        Matcher m = EFFECT_RANGE.matcher(line);
        if (m.matches()) return "§f" + m.group(3) + "%§7 " + m.group(2);
        return "§7" + statRange(line);
    }

    static String rarityColoured(String rarity) {
        String r = rarity.toUpperCase(Locale.ROOT);
        return rarity.isEmpty() ? "" : "§" + Rarity.codeOf(r) + rarity;
    }

    /** Word-wrap at full font size to `px` pixels. */
    static List<String> wrapFull(WikiEnv env, String text, int px) {
        List<String> out = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        for (String word : text.split(" ")) {
            String next = row.length() == 0 ? word : row + " " + word;
            if (row.length() > 0 && env.width("§l" + next) > px) {
                out.add(row.toString());
                row = new StringBuilder(word);
            } else row = new StringBuilder(next);
        }
        if (row.length() > 0) out.add(row.toString());
        return out;
    }
}
