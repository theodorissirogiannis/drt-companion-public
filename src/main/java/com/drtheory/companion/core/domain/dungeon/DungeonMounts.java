package com.drtheory.companion.core.domain.dungeon;

import com.drtheory.companion.core.chat.parse.DungeonRules;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;

/**
 * Dungeon mount drops (pure). On completion DR broadcasts {@code Their party found Slimey Joe, a rare dungeon mount!} after the boss / Group
 * lines. When you already own the mount, the Rewards block has, just before those lines, {@code 1000 portal shards fall from the dungeon,
 * since you already have its mount unlocked.}: the mount became shards, still a drop. {@link Watch} joins the two lines; only a broadcast
 * within a few seconds of OUR group's completion counts (other parties' broadcasts arrive without it).
 */
public final class DungeonMounts {

    /** A dungeon mount as the Mount Selector lists it ("Unlocked by getting lucky in The Bandit Trove."). */
    public record Mount(String name, String dungeon, int tier) {}

    public static final List<Mount> KNOWN = List.of(
            new Mount("Trove Ravager", "The Bandit Trove", 1),
            new Mount("Chapel Sniffer", "The Conjurer's Chapel", 2),
            new Mount("Slimey Joe", "Varenglade", 3),
            new Mount("Abyss Strider", "The Infernal Abyss", 4),
            new Mount("Void Phantom", "Towers of the Crystalline Void", 5),
            // the names DR used before 2026-12, still in older run logs
            new Mount("Sir Bones", "The Bandit Trove", 1),
            new Mount("Mittens", "The Conjurer's Chapel", 2),
            new Mount("Sam the Spider", "The Infernal Abyss", 4),
            new Mount("Void Anomaly", "Towers of the Crystalline Void", 5));

    /** How long before the broadcast the duplicate line may come (it is in the Rewards block, before the boss line), and how soon after our Group line the broadcast must come. */
    public static final long SHARD_LEAD_MS = 15_000L, FOUND_WINDOW_MS = 5_000L;

    /** The mount name of a "Their party found ..." line, else null. */
    public static String parseFound(String line) {
        Matcher m = DungeonRules.MOUNT_FOUND.matcher(line.trim());
        return m.matches() ? m.group(1).trim() : null;
    }

    /** The shard count of a "... since you already have its mount unlocked." line, else -1. */
    public static long parseDuplicateShards(String line) {
        Matcher m = DungeonRules.MOUNT_SHARDS.matcher(line.trim());
        return m.matches() ? Long.parseLong(m.group(1).replace(",", "")) : -1;
    }

    /** The known mount of that name (case-insensitive), or null: an unknown mount still records by its name. */
    public static Mount lookup(String name) {
        if (name == null) return null;
        for (Mount m : KNOWN) if (m.name().equalsIgnoreCase(name.trim())) return m;
        return null;
    }

    /** The current mount of a dungeon (the first one listed for it), or null. */
    public static Mount current(String dungeon) {
        for (Mount m : KNOWN) if (m.dungeon().equals(dungeon)) return m;
        return null;
    }

    /** One counted drop: {@code dungeon} / {@code tier} from the table (null / 0 for an unknown mount). */
    public record Drop(String mount, String dungeon, int tier, boolean duplicate, long shards) {}

    /** "Mount: Sir Bones (already unlocked, +1000 portal shards)" / "Mount: Sir Bones (new)". */
    public static String describe(String mount, boolean duplicate, long shards) {
        return "Mount: " + mount
                + (duplicate
                        ? " (already unlocked, +" + String.format(Locale.ROOT, "%d", shards) + " portal shards)"
                        : " (new)");
    }

    /** Joins the duplicate line and the broadcast. */
    public static final class Watch {
        private long shards, shardsAt = -1;
        private boolean counted;

        public void shards(long n, long now) {
            shards = n;
            shardsAt = now;
        }

        /** The drop for a broadcast at {@code now}, or null when it is not ours ({@code ourGroupAt} 0 or older than the window; the pending shard line is kept then). */
        public Drop found(String mount, long now, long ourGroupAt) {
            if (counted || mount == null || ourGroupAt <= 0 || now - ourGroupAt > FOUND_WINDOW_MS)
                return null; // another party's: our shard line stays pending
            boolean dup = shardsAt >= 0 && now - shardsAt <= SHARD_LEAD_MS;
            long n = dup ? shards : 0;
            shardsAt = -1;
            counted = true; // at most one mount per completion
            Mount k = lookup(mount);
            return new Drop(
                    k != null ? k.name() : mount, k == null ? null : k.dungeon(), k == null ? 0 : k.tier(), dup, n);
        }

        public void reset() {
            shardsAt = -1;
            counted = false;
        }
    }

    private DungeonMounts() {}
}
