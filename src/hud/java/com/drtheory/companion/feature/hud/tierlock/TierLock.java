package com.drtheory.companion.feature.hud.tierlock;

import com.drtheory.companion.platform.hudtext.parse.DrPanels;
import com.drtheory.companion.platform.hudtext.parse.TierLockRules;
import java.util.ArrayList;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/**
 * What the player knows of the tier lock of one character: the tiers unlocked through dungeons, the timed unlocks (kept as the moment
 * each one opens, so the countdown runs on across a relog), the level and dungeon the lines name for a tier, and the tiers the level
 * allows. It is filled by {@code /tierlock}'s output and kept up to date by the unlock and level-up lines ({@link TierLockRules}); the
 * mod never sends the command. A tier is open when its dungeon is done, its timer has run out and the level is high enough.
 * {@link #bar} is the objectives entry. Pure: every time comes in as a parameter.
 */
public final class TierLock {

    /** The highest tier. */
    public static final int MAX_TIER = 5;

    /** What a tier still wants: its dungeon (null when none was named) and the level to use it (0 = not named). */
    public record Need(@Nullable String dungeon, int level) {}

    /** The state as a file keeps it. */
    public record Snapshot(
            boolean read,
            int usableByLevel,
            java.util.Set<Integer> unlocked,
            Map<Integer, Long> timedAt,
            Map<Integer, Need> needs) {}

    private boolean read;
    private int usableByLevel;
    private final TreeSet<Integer> unlocked = new TreeSet<>();
    private final TreeMap<Integer, Long> timedAt = new TreeMap<>();
    private final TreeMap<Integer, Need> needs = new TreeMap<>();

    public TierLock() {}

    public TierLock(Snapshot s) {
        read = s.read();
        usableByLevel = s.usableByLevel();
        unlocked.addAll(s.unlocked());
        timedAt.putAll(s.timedAt());
        needs.putAll(s.needs());
    }

    public Snapshot snapshot() {
        return new Snapshot(read, usableByLevel, new TreeSet<>(unlocked), new TreeMap<>(timedAt), new TreeMap<>(needs));
    }

    /** Whether {@code /tierlock} has been read for this character. */
    public boolean read() {
        return read;
    }

    // ---- the readings

    /** Applies what a line said, at time {@code now}; returns whether the state changed. */
    public boolean apply(TierLockRules.Reading r, long now) {
        Snapshot before = snapshot();
        switch (r) {
            case TierLockRules.Reading.Unlocked u -> {
                // "Your unlocked tiers" opens a reading of /tierlock: what the earlier one said about timers and needs
                // is replaced
                read = true;
                unlocked.clear();
                unlocked.addAll(u.tiers());
                timedAt.clear();
                needs.clear();
            }
            case TierLockRules.Reading.Timed t -> {
                read = true;
                timedAt.put(t.tier(), now + t.seconds() * 1000L);
            }
            case TierLockRules.Reading.Need n -> {
                read = true;
                needs.put(n.tier(), new Need(n.dungeon(), n.level()));
                if (n.dungeon() == null) unlocked.add(n.tier());
            }
            case TierLockRules.Reading.WillUnlock w -> timedAt.put(w.tier(), now + w.seconds() * 1000L);
            case TierLockRules.Reading.TimerOver o -> timedAt.remove(o.tier());
            case TierLockRules.Reading.LevelUp l -> usableByLevel = l.tiersUpTo();
        }
        return !before.equals(snapshot());
    }

    /** The levels DR names for tiers 2 to 5 ("Reach level 20 / 40 / 60 / 80 to use tier N"), used when a tier's need was not read. */
    private static final int[] LEVEL_FOR_TIER = {0, 0, 20, 40, 60, 80};

    /**
     * The character's level as the tab list shows it. The level-up line is the only chat line that names the tiers a level allows, and
     * a character that was already past a level when the mod first read {@code /tierlock} never prints it, so the tiers the level
     * allows are also taken from this level: a tier is usable when the level reaches what its need (or DR's usual level) asks for.
     * Returns whether the state changed.
     */
    public boolean observeLevel(int level) {
        if (level <= 0) return false;
        int upTo = usableByLevel;
        for (int t = 2; t <= MAX_TIER; t++) {
            Need n = needs.get(t);
            int need = n != null && n.level() > 0 ? n.level() : LEVEL_FOR_TIER[t];
            if (level >= need) upTo = Math.max(upTo, t);
        }
        if (upTo == usableByLevel) return false;
        usableByLevel = upTo;
        return true;
    }

    // ---- the answer

    /** The lowest tier above 1 that is not open yet, or 0 when every tier is (or nothing was read). */
    public int nextTier(long now) {
        if (!read) return 0;
        for (int t = 2; t <= MAX_TIER; t++) if (!open(t, now)) return t;
        return 0;
    }

    private boolean open(int tier, long now) {
        if (!unlocked.contains(tier)) return false;
        if (timedAt.getOrDefault(tier, 0L) > now) return false;
        Need n = needs.get(tier);
        return n == null || n.level() <= 0 || usableByLevel >= tier;
    }

    /** Seconds until the tier's timed unlock, 0 when it has none or it is over. */
    public long secondsLeft(int tier, long now) {
        return Math.max(0, (timedAt.getOrDefault(tier, 0L) - now + 999L) / 1000L);
    }

    /** Whether the dungeon that opens the tier is cleared. */
    public boolean dungeonDone(int tier) {
        return unlocked.contains(tier);
    }

    public @Nullable Need need(int tier) {
        return needs.get(tier);
    }

    /** Whether the character has reached the last tier (it is open, or its level allows it): nothing is left to track. */
    public boolean reachedTop(long now) {
        return usableByLevel >= MAX_TIER || open(MAX_TIER, now);
    }

    /**
     * Whether the entry shows: before the first reading it asks for {@code /tierlock}; once every tier is open, or the character has
     * reached tier 5, it hides.
     */
    public boolean visible(long now) {
        return !reachedTop(now) && (!read || nextTier(now) != 0);
    }

    /**
     * The objectives entry, or null when it is hidden. Before the first reading: "Type /tierlock". Then the next tier, the time to its
     * timed unlock, its dungeon (done or not) and the level to use it.
     */
    public DrPanels.@Nullable Objective bar(long now) {
        if (!visible(now)) return null;
        DrPanels.Objective o = new DrPanels.Objective();
        o.title = "Tierlock";
        o.kind = DrPanels.Kind.TIERLOCK;
        if (!read) {
            o.rows.add(new Object[] {"text", "§eType /tierlock"});
            return o;
        }
        int t = nextTier(now);
        o.rows.add(new Object[] {"text", "§fNext: tier " + t});
        long left = secondsLeft(t, now);
        if (left > 0) o.rows.add(new Object[] {"timer", "", left, now, "Unlocks in"});
        Need n = needs.get(t);
        if (dungeonDone(t)) o.rows.add(new Object[] {"text", "§aDungeon done"});
        else
            o.rows.add(new Object[] {
                "text", "§cClear " + (n != null && n.dungeon() != null ? n.dungeon() : "its dungeon")
            });
        if (n != null && n.level() > 0 && usableByLevel < t)
            o.rows.add(new Object[] {"text", "§7Level " + n.level() + " to use it"});
        return o;
    }

    /** A sample entry for Move HUD: tier 3 in 25 minutes, its dungeon not done, level 40. */
    public static DrPanels.Objective preview(long now) {
        TierLock t = new TierLock();
        t.apply(new TierLockRules.Reading.Unlocked(java.util.List.of(1, 2)), now);
        t.apply(new TierLockRules.Reading.Timed(3, 25 * 60L), now);
        t.apply(new TierLockRules.Reading.Need(3, "The Conjurer's Chapel", 40), now);
        return t.bar(now);
    }

    /** The tiers the player has unlocked, ascending (a copy). */
    public java.util.List<Integer> unlockedTiers() {
        return new ArrayList<>(unlocked);
    }
}
