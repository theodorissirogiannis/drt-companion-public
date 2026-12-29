package com.drtheory.companion.feature.capture.model;

import com.drtheory.companion.core.domain.RunCounters.GearDropsByTierRarity;
import com.drtheory.companion.core.domain.RunCounters.ItemsByType;
import com.drtheory.companion.core.domain.RunCounters.Misc;
import com.drtheory.companion.core.domain.RunCounters.Pvp;
import com.drtheory.companion.core.domain.run.RunRows;
import com.drtheory.companion.core.io.Json;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Locale;

/**
 * The small icons on a run's row in the Runs list (pure): the rarest epic-or-better gear it dropped, an Orb of Duplication drop, a rare
 * gear drop, whether you died and how many players you killed. A run's summary keeps {@code badges}:
 * {@code {"drop":"epic","died":true,"kills":3}} ({@code drop} is null without such a drop); a run from before that is computed from its
 * counters and its {@code drops.jsonl} rows by {@link #compute}. The duplication-orb and rare badges are never stored: they are read
 * from the run's counters ({@code itemsByType.DUPE_ORB}, a {@code gearDropsByTierRarity} entry ending in " RARE"), so every run has them.
 *
 * @param drop the rarest of epic, legendary, mythic and red_mythic gear dropped (lower case), or null
 * @param died whether you died (the death counter or a PvP death)
 * @param kills the players you killed
 * @param dupe an Orb of Duplication dropped
 * @param rare a rare gear item dropped
 */
public record RunBadges(String drop, boolean died, long kills, boolean dupe, boolean rare) {

    public RunBadges(String drop, boolean died, long kills) {
        this(drop, died, kills, false, false);
    }

    private static final String DUPE_ORB = "DUPE_ORB";
    private static final String RARE_SUFFIX = " RARE";

    private static final List<String> ORDER = List.of("epic", "legendary", "mythic", "red_mythic");

    /** The rarity name ("EPIC", "RED_MYTHIC", ...) as a badge drop, or null when it is below epic or not a rarity. */
    public static String dropOf(String rarity) {
        if (rarity == null) return null;
        String r = rarity.toLowerCase(Locale.ROOT);
        return ORDER.contains(r) ? r : null;
    }

    /** The rarer of two badge drops (either may be null). */
    public static String rarer(String a, String b) {
        if (a == null) return b;
        if (b == null) return a;
        return ORDER.indexOf(b) > ORDER.indexOf(a) ? b : a;
    }

    /** A run's badges from its counters and gear drops (the rows of its {@code drops.jsonl}). */
    public static RunBadges compute(JsonObject row, List<JsonObject> drops) {
        String best = null;
        for (JsonObject d : drops) best = rarer(best, dropOf(RunRows.str(d, "rarity")));
        return of(row, best);
    }

    /** The badges of a run whose rarest drop is already known. */
    public static RunBadges of(JsonObject row, String drop) {
        return from(
                RunRows.c(row, Misc.CAT, Misc.PLAYER_DEATHS),
                RunRows.c(row, Pvp.CAT, Pvp.DEATHS),
                RunRows.c(row, Pvp.CAT, Pvp.KILLS),
                drop,
                RunRows.c(row, ItemsByType.CAT, DUPE_ORB) > 0,
                RunRows.nonZero(row, GearDropsByTierRarity.CAT).stream()
                        .anyMatch(e -> e.getKey().endsWith(RARE_SUFFIX)));
    }

    /** The badges from the counters: your deaths ({@code misc.playerDeaths}), PvP deaths, player kills and the rarest drop. */
    public static RunBadges from(long deaths, long pvpDeaths, long pvpKills, String drop) {
        return from(deaths, pvpDeaths, pvpKills, drop, false, false);
    }

    /** {@link #from(long, long, long, String)} with the duplication-orb and rare flags. */
    public static RunBadges from(long deaths, long pvpDeaths, long pvpKills, String drop, boolean dupe, boolean rare) {
        return new RunBadges(drop, deaths > 0 || pvpDeaths > 0, Math.max(0, pvpKills), dupe, rare);
    }

    /** The badges the row's summary kept, or null for a run from before they were (read an unreadable field as none kept). */
    public static RunBadges read(JsonObject row) {
        if (row == null || !row.has("badges") || !row.get("badges").isJsonObject()) return null;
        JsonObject b = row.getAsJsonObject("badges");
        try {
            RunBadges counted = of(row, null);
            return new RunBadges(
                    dropOf(RunRows.str(b, "drop")),
                    b.has("died") && b.get("died").getAsBoolean(),
                    b.has("kills") ? b.get("kills").getAsLong() : 0,
                    counted.dupe,
                    counted.rare);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** {@code {"drop":"epic","died":false,"kills":0}}. */
    public String toJson() {
        return Json.obj()
                .put("drop", drop)
                .put("died", died)
                .put("kills", kills)
                .toString();
    }

    public boolean none() {
        return drop == null && !died && kills == 0 && !dupe && !rare;
    }

    /** The row's icons, colour-coded: "§5◆ §d❖ §b◇ §c☠ §b⚔3" (a diamond in the rarity's colour, an orb of duplication, a rare drop, a skull, swords and the count); empty for none. */
    public String label() {
        StringBuilder sb = new StringBuilder();
        if (drop != null)
            sb.append(
                            drop.equals("epic")
                                    ? "§5"
                                    : drop.equals("legendary") ? "§e" : drop.equals("mythic") ? "§6" : "§4")
                    .append("◆ ");
        if (dupe) sb.append("§d❖ ");
        if (rare) sb.append("§b◇ ");
        if (died) sb.append("§c☠ ");
        if (kills > 0) sb.append("§b⚔").append(kills).append(' ');
        return sb.toString().stripTrailing();
    }

    /** What the badges mean, for a tooltip or the details line: "Legendary drop, died, 3 player kills". */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        if (drop != null)
            sb.append(RunDetails.pretty(drop.toUpperCase(Locale.ROOT))).append(" drop");
        if (dupe) sb.append(sb.length() > 0 ? ", " : "").append("duplication orb drop");
        if (rare) sb.append(sb.length() > 0 ? ", " : "").append("rare drop");
        if (died) sb.append(sb.length() > 0 ? ", " : "").append("died");
        if (kills > 0)
            sb.append(sb.length() > 0 ? ", " : "").append(kills).append(kills == 1 ? " player kill" : " player kills");
        return sb.toString();
    }
}
