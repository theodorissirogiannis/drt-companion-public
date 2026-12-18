package com.drtheory.companion.core.dry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * One character's dry counters (pure). A <b>counter</b> counts the kills (or dungeon rolls) of one kind since the tracker started or was reset;
 * a <b>mark</b> remembers where that counter stood at the last drop, so what is "dry" is the counter minus the mark: no list of kills is kept
 * and a kill costs one addition however many marks read the counter.
 *
 * <p>Counters: {@code T<n>} (kills of tier n), {@code E|<elite>} (kills of a named elite), {@code D|<dungeon>} and {@code D|*} (dungeon rolls, one
 * per mob you killed in a completed run). Marks: {@code T<n>} (a gear drop of tier n), {@code T<n> <RARITY>} (of that tier and rarity; it reads the
 * counter {@code T<n>}), {@code E|<elite>} (the elite's item), {@code D|<dungeon>} and {@code D|*} (a mythic from a completed run).
 */
public final class DryModel {

    /** Where a counter stood at a drop: its value then, the time of the drop (0 = none seen) and how many drops were seen. */
    public record Mark(long at, long last, long drops) {}

    /** The rows' groups, as the menu lists them. */
    public enum Group {
        TIERS,
        RARITIES,
        ELITES,
        DUNGEONS;

        /** The group a mark key belongs to. */
        public static Group of(String key) {
            if (key.startsWith("E|")) return ELITES;
            if (key.startsWith("D|")) return DUNGEONS;
            return key.indexOf(' ') > 0 ? RARITIES : TIERS;
        }
    }

    /** The counter name for tier {@code tier}. */
    public static String tierKey(int tier) {
        return "T" + tier;
    }

    /** The mark key of a tier and rarity ({@code T5 RARE}). */
    public static String rarityKey(int tier, String rarity) {
        return "T" + tier + " " + rarity;
    }

    public static String eliteKey(String elite) {
        return "E|" + elite;
    }

    public static String dungeonKey(String dungeon) {
        return "D|" + dungeon;
    }

    /** The overall dungeon key: every dungeon together. */
    public static final String ALL_DUNGEONS = "D|*";

    /** The counter a mark reads: a tier-and-rarity mark reads its tier's counter, every other mark is named like its counter. */
    public static String counterOf(String markKey) {
        int sp = markKey.indexOf(' ');
        return isTierKey(markKey) && sp > 0 ? markKey.substring(0, sp) : markKey;
    }

    private static boolean isTierKey(String key) {
        return key.length() >= 2 && key.charAt(0) == 'T' && Character.isDigit(key.charAt(1));
    }

    private final Map<String, Long> kills = new TreeMap<>();
    private final Map<String, Mark> marks = new TreeMap<>();
    /** The version of the counting rules the history was read with; a model read with older rules is read again (see {@link #RULES}). */
    public static final int RULES = 2;

    private long seededAt;
    private int rules = RULES;

    /** When the history was read into this model (epoch ms), 0 while it has not been. */
    public long seededAt() {
        return seededAt;
    }

    public void seededAt(long ms) {
        seededAt = ms;
    }

    /** The counting rules the counters were built with: 1 counted every overworld kill (event mobs too), 2 leaves the events out. */
    public int rules() {
        return rules;
    }

    public void rules(int v) {
        rules = v;
    }

    /** Adds {@code n} to a counter. */
    public void add(String counter, long n) {
        if (n > 0) kills.merge(counter, n, Long::sum);
    }

    /** A kill of tier {@code tier} (1 to 5; others are not counted). */
    public void killTier(int tier) {
        if (tier >= 1 && tier <= 5) add(tierKey(tier), 1);
    }

    public void killElite(String elite) {
        if (elite != null && !elite.isEmpty()) add(eliteKey(elite), 1);
    }

    /** {@code rolls} mythic rolls of a completed run of {@code dungeon} (one per mob killed in it). */
    public void rolls(String dungeon, long rolls) {
        add(dungeonKey(dungeon), rolls);
        add(ALL_DUNGEONS, rolls);
    }

    /** A gear drop of tier {@code tier} and {@code rarity}: both the tier's and the tier-and-rarity's counts start again. */
    public void gearDrop(int tier, String rarity, long now) {
        if (tier < 1 || tier > 5) return;
        mark(tierKey(tier), now);
        if (rarity != null && !rarity.isEmpty()) mark(rarityKey(tier, rarity), now);
    }

    public void eliteDrop(String elite, long now) {
        if (elite != null && !elite.isEmpty()) mark(eliteKey(elite), now);
    }

    /** A mythic from a completed run of {@code dungeon}: that dungeon's and the overall count start again. */
    public void dungeonMythic(String dungeon, long now) {
        mark(dungeonKey(dungeon), now);
        mark(ALL_DUNGEONS, now);
    }

    private void mark(String key, long now) {
        Mark m = marks.get(key);
        marks.put(key, new Mark(count(counterOf(key)), now, (m == null ? 0 : m.drops) + 1));
    }

    private long count(String counter) {
        return kills.getOrDefault(counter, 0L);
    }

    /** What is dry for {@code key}: kills (or rolls) since its last drop, or since the start when there was none. */
    public long dry(String key) {
        Mark m = marks.get(key);
        return Math.max(0, count(counterOf(key)) - (m == null ? 0 : m.at));
    }

    /** The time of the key's last drop, 0 for none. */
    public long last(String key) {
        Mark m = marks.get(key);
        return m == null ? 0 : m.last;
    }

    /** How many drops of the key were seen. */
    public long drops(String key) {
        Mark m = marks.get(key);
        return m == null ? 0 : m.drops;
    }

    /** Every mark key seen so far (the menu adds the ones it always lists). */
    public List<String> markKeys() {
        return new ArrayList<>(marks.keySet());
    }

    /** Whether the key has a mark or a counter of its own. */
    public boolean has(String key) {
        return marks.containsKey(key) || kills.containsKey(key);
    }

    /**
     * Starts a group's counts again: each key in {@code universe} and each mark of the group read 0 and "never" from now on. The counters
     * stay (other marks read them).
     */
    public void reset(Group group, Collection<String> universe) {
        List<String> keys = new ArrayList<>(universe);
        for (String k : marks.keySet()) if (Group.of(k) == group && !keys.contains(k)) keys.add(k);
        for (String k : keys) if (Group.of(k) == group) marks.put(k, new Mark(count(counterOf(k)), 0, 0));
    }

    /** Forgets everything (the history is not read again: {@link #seededAt} stays). */
    public void resetAll() {
        kills.clear();
        marks.clear();
    }

    /** Whether nothing has been counted. */
    public boolean empty() {
        return kills.isEmpty() && marks.isEmpty();
    }

    /** The counters, for the store. */
    public Map<String, Long> counters() {
        return new TreeMap<>(kills);
    }

    /** The marks, for the store. */
    public Map<String, Mark> marks() {
        return new TreeMap<>(marks);
    }

    /** Puts a counter read from the file (the store). */
    public void putCounter(String counter, long value) {
        if (value > 0) kills.put(counter, value);
    }

    /** Puts a mark read from the file (the store). */
    public void putMark(String key, Mark mark) {
        marks.put(key, mark);
    }

    /** The oldest drop time of any mark (0 = none): what the clean-up window shows. */
    public long oldest() {
        return marks.values().stream()
                .mapToLong(Mark::last)
                .filter(t -> t > 0)
                .min()
                .orElse(0);
    }

    /** Resets each mark whose last drop is before {@code cutoff} (and each never-dropped one counts as old); returns how many. */
    public int resetOlderThan(long cutoff) {
        int n = 0;
        for (Map.Entry<String, Mark> e : new ArrayList<>(marks.entrySet())) {
            if (e.getValue().last >= cutoff) continue;
            marks.put(e.getKey(), new Mark(count(counterOf(e.getKey())), 0, 0));
            n++;
        }
        return n;
    }
}
