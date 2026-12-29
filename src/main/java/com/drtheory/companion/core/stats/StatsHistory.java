package com.drtheory.companion.core.stats;

import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.wipe.Wipe;
import com.drtheory.companion.core.wipe.Wipes;
import java.io.File;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The history start of the Statistics module, without Minecraft: the recorded play of a character, as the facts live play would have
 * announced, run through a fresh {@link StatsTally} in time order. Rows before the current wipe are left out. History has no record of the
 * Find a kill was made with, so every replayed trial uses one {@code finds} value (the player's Find now, or none when it is only an
 * estimate).
 */
public final class StatsHistory {

    private static final LocalDate UNWEIGHTED_WIPE = LocalDate.of(2026, 12, 3);

    private StatsHistory() {}

    /**
     * The newest entered wipe that has started since the December unweighted wipe.
     * A future date or the bundled data period cannot turn on Find weighting.
     */
    public static long findEnabledWipe(List<Wipe> wipes, ZoneId zone, LocalDate today) {
        long start = 0;
        for (Wipe wipe : wipes)
            if (wipe.date().isAfter(UNWEIGHTED_WIPE) && !wipe.date().isAfter(today))
                start = Math.max(start, wipe.from(zone));
        return start;
    }

    /** Reads the current entered Find-enabled wipe, or zero. */
    public static long currentFindEnabledWipe(ZoneId zone) {
        File root = DataDirs.root();
        return findEnabledWipe(root == null ? List.of() : Wipes.read(root), zone, LocalDate.now(zone));
    }

    /**
     * The tally of {@code facts} dated {@code wipeStart} (epoch ms) or later. Within one millisecond the facts that open something (a kill,
     * ore, a catch, a chest) come before the ones that belong to it; otherwise the input order stays.
     */
    public static StatsTally replay(List<? extends LootFacts> facts, long wipeStart, BaseRates base, Finds finds) {
        List<LootFacts> kept = new ArrayList<>();
        for (LootFacts f : facts) if (f.t() >= wipeStart) kept.add(f);
        kept.sort(Comparator.comparingLong(LootFacts::t).thenComparingInt(StatsHistory::rank));
        StatsTally tally = new StatsTally(new StatsModel(), base);
        tally.finds(() -> finds);
        for (LootFacts f : kept) tally.apply(f);
        return tally;
    }

    private static int rank(LootFacts f) {
        return switch (f) {
            case LootFacts.MobKill k -> 0;
            case LootFacts.OreMined o -> 0;
            case LootFacts.FishCaught c -> 0;
            case LootFacts.ChestOpened c -> 0;
            case LootFacts.RealmbinderEncounter r -> 2;
            default -> 1;
        };
    }

    /** {@link #wipeStart(List, ZoneId, BaseRates)} of the wipes in the data folder. */
    public static long currentWipeStart(ZoneId zone, BaseRates base) {
        return currentWipeStart(zone, base.from());
    }

    /** Reads the current wipe or falls back to the supplied bundled-data start. */
    public static long currentWipeStart(ZoneId zone, String baselineStart) {
        File root = DataDirs.root();
        return wipeStart(root == null ? List.of() : Wipes.read(root), zone, baselineStart);
    }

    /**
     * The start of the current wipe: the newest entered wipe's date, else the first day of the bundled base data, else 0 (everything
     * counts).
     */
    public static long wipeStart(List<Wipe> wipes, ZoneId zone, BaseRates base) {
        return wipeStart(wipes, zone, base.from());
    }

    /** The newest entered wipe, with a bundled-data fallback when there is no user entry. */
    public static long wipeStart(List<Wipe> wipes, ZoneId zone, String baselineStart) {
        long best = Long.MIN_VALUE;
        for (Wipe w : wipes) best = Math.max(best, w.from(zone));
        if (best != Long.MIN_VALUE) return best;
        try {
            return LocalDate.parse(baselineStart).atStartOfDay(zone).toInstant().toEpochMilli();
        } catch (DateTimeParseException e) {
            return 0;
        }
    }
}
