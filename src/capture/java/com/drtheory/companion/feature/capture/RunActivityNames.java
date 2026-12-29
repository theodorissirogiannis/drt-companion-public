package com.drtheory.companion.feature.capture;

import com.drtheory.companion.feature.capture.dungeon.api.DungeonRunNames;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * The name a run the mod started gets when it ends, from what it was mostly about. The activities are farming (kills),
 * mining (ores mined) and fishing (fish caught); each one's share is its count of the three counts together.
 * <ul>
 * <li>two activities that each have more than {@link #PAIR_SHARE} (34 %) are named together, larger first: "Mining &amp; Farming";
 * <li>otherwise the largest one names the run: "Farming", "Mining" or "Fishing" (a run of mixed minor shares is still named after its
 * dominant activity);
 * <li>a run with none of the three keeps "Run #n".
 * </ul>
 * The number continues per name ({@link DungeonRunNames}). Pure.
 */
public final class RunActivityNames {

    /** A second activity above this share joins the dominant one in the name. */
    public static final double PAIR_SHARE = 0.34;

    private record Activity(String name, long count) {}

    /** The base name ("Farming", "Mining &amp; Farming", ...) for these counts, or null when the run did none of the three. */
    public static String base(long kills, long ores, long fish) {
        long total = Math.max(0, kills) + Math.max(0, ores) + Math.max(0, fish);
        if (total <= 0) return null;
        List<Activity> all = new ArrayList<>(List.of(
                new Activity("Farming", Math.max(0, kills)),
                new Activity("Mining", Math.max(0, ores)),
                new Activity("Fishing", Math.max(0, fish))));
        all.sort((a, b) -> Long.compare(b.count, a.count)); // stable: ties keep Farming, Mining, Fishing
        double second = (double) all.get(1).count / total;
        if (second > PAIR_SHARE) return all.get(0).name + " & " + all.get(1).name;
        return all.get(0).name;
    }

    /** The run's name: the base name and the next number among {@code existing} names, or null when it stays "Run #n". */
    public static String name(long kills, long ores, long fish, Collection<String> existing) {
        String base = base(kills, ores, fish);
        return base == null ? null : DungeonRunNames.next(base, existing);
    }

    private RunActivityNames() {}
}
