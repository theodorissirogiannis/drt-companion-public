package com.drtheory.companion.core.domain.stats;

import com.drtheory.companion.core.domain.profile.Source;
import com.drtheory.companion.core.domain.profile.SourceKind;
import com.drtheory.companion.core.domain.profile.StatLine;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The player's Item, Gem and Key Find, split by source. A Profile reading ({@link #anchor}) replaces the permanent sources
 * of a find with the menu's breakdown; between readings gear swaps, guild perk upgrades and skill-tree changes edit single
 * sources, and timed buffs (fish, beacons, hot zones) sit on top until they expire and never become part of an anchor.
 * Not thread-safe: use it from one thread.
 */
public final class FindStats {

    /** A timed addition to a find. */
    public record Buff(String label, double value, long untilMs) {}

    private final Map<Find, Map<String, Double>> permanent = new EnumMap<>(Find.class);
    private final Map<Find, List<Buff>> buffs = new EnumMap<>(Find.class);
    private final Set<Find> anchored = EnumSet.noneOf(Find.class);

    public FindStats() {
        for (Find f : Find.values()) {
            permanent.put(f, new LinkedHashMap<>());
            buffs.put(f, new ArrayList<>());
        }
    }

    /**
     * Takes a Profile stat line as the truth for its find when it is one: the permanent sources are replaced by its non-buff
     * sources. Returns the find, or null when the line is another stat.
     */
    public @Nullable Find anchor(StatLine line) {
        Find f = Find.ofName(line.name());
        if (f == null) return null;
        Map<String, Double> m = permanent.get(f);
        m.clear();
        for (Source s : line.sources()) if (s.kind() != SourceKind.BUFF) m.merge(s.label(), s.value(), Double::sum);
        anchored.add(f);
        return f;
    }

    /**
     * What a reading adds up to compared with the tracked value just before it: the reading's total minus {@link #total}.
     * Call it before {@link #anchor}; a non-zero result is a source the tracking missed. NaN for a line that is no find.
     */
    public double drift(StatLine line, long nowMs) {
        Find f = Find.ofName(line.name());
        return f == null ? Double.NaN : line.total() - total(f, nowMs);
    }

    /** True until the first reading of {@code f}: its value is then only the sum of the known sources. */
    public boolean estimate(Find f) {
        return !anchored.contains(f);
    }

    /** True while any of the three finds has not been read from the menu yet. */
    public boolean estimate() {
        return anchored.size() < Find.values().length;
    }

    /** An item swap: its old share (by label, if any) is dropped and the new item's share is set. */
    public void withGear(Find f, @Nullable String oldLabel, @Nullable String newLabel, double newValue) {
        Map<String, Double> m = permanent.get(f);
        if (oldLabel != null) m.remove(oldLabel);
        if (newLabel != null && newValue != 0) m.put(newLabel, newValue);
    }

    /** A guild perk upgrade: the building's share grows by {@code step}. */
    public void withGuildPerk(Find f, String building, double step) {
        permanent.get(f).merge("Guild Village " + building, step, Double::sum);
    }

    /** A guild perk chat line; ignored when it is not a find perk. */
    public void withGuildPerk(GuildPerkLine line) {
        Find f = line.find();
        if (f != null) withGuildPerk(f, line.building(), line.step());
    }

    /** A skill node's share is set to {@code value} (0 removes it). */
    public void withPassive(Find f, String node, double value) {
        if (value == 0) permanent.get(f).remove(node);
        else permanent.get(f).put(node, value);
    }

    /** A source of a find is dropped by its label (a trinket that left its slot); nothing happens when it is not there. */
    public void dropSource(Find f, String label) {
        permanent.get(f).remove(label);
    }

    /** A buff is dropped by its label (the player left a hot zone); nothing happens when it is not there. */
    public void dropBuff(Find f, String label) {
        buffs.get(f).removeIf(b -> b.label().equals(label));
    }

    /**
     * Starts a find from a saved breakdown (the last session's anchor). It stays an {@link #estimate} until the menu is read:
     * the gear may have changed since.
     */
    public void restore(Find f, Map<String, Double> sources) {
        Map<String, Double> m = permanent.get(f);
        m.clear();
        m.putAll(sources);
    }

    /** A timed buff until {@code untilMs}; a buff with the same label is replaced. */
    public void withBuff(Find f, String label, double value, long untilMs) {
        List<Buff> l = buffs.get(f);
        l.removeIf(b -> b.label().equals(label));
        l.add(new Buff(label, value, untilMs));
    }

    /** The find's value at {@code nowMs}: the permanent sources plus the buffs not yet expired. */
    public double total(Find f, long nowMs) {
        double t = 0;
        for (double v : permanent.get(f).values()) t += v;
        for (Buff b : buffs.get(f)) if (b.untilMs() > nowMs) t += b.value();
        return t;
    }

    /** The permanent sources of a find (label to value), in the order they were set. */
    public Map<String, Double> permanent(Find f) {
        return Collections.unmodifiableMap(permanent.get(f));
    }

    /** The buffs of a find that have not expired at {@code nowMs}. */
    public List<Buff> buffs(Find f, long nowMs) {
        return buffs.get(f).stream().filter(b -> b.untilMs() > nowMs).toList();
    }
}
