package com.drtheory.companion.feature.capture.finds;

import com.drtheory.companion.core.domain.profile.ProfileReading;
import com.drtheory.companion.core.domain.profile.SkillNode;
import com.drtheory.companion.core.domain.profile.Source;
import com.drtheory.companion.core.domain.profile.SourceKind;
import com.drtheory.companion.core.domain.profile.StatLine;
import com.drtheory.companion.core.domain.stats.Find;
import com.drtheory.companion.core.domain.stats.FindBuffText;
import com.drtheory.companion.core.domain.stats.FindStats;
import com.drtheory.companion.core.domain.stats.GuildPerkLine;
import com.drtheory.companion.core.domain.worldevent.HotZone;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.stats.FindStore;
import com.drtheory.companion.core.text.BuffTime;
import com.drtheory.companion.platform.stats.PlayerFinds;
import java.io.File;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * Follows the player's Item, Gem and Key Find live, one {@link FindStats} per character. The Profile menu's Utility page is the
 * truth ({@link #onProfile}); between readings the armor slots, own-guild perk lines, the skill tree's passives, fish buffs and hot
 * zones edit single sources. A reading that differs from the tracked value is written to the debug log with both breakdowns, so a
 * missed source shows up by name. The anchor is saved per character in {@code capture/finds.json} ({@link FindStore}): it is state
 * the tracker needs for the next session, not a run log, so it is written whatever "Save runs to disk" says (as {@code dry.json}
 * is). Not thread-safe: call it from the client thread.
 */
public final class FindTracker implements PlayerFinds {

    /** A running hot zone. */
    public record Hot(String zone, long untilMs) {}

    /** What the tracker needs from the game; the tests supply their own. */
    public interface Env {
        long now();

        /** The current character's key ({@code Identity.characterKey}), null while there is no player. */
        @Nullable
        String character();

        /** The player's own guild tag, null until it is seen. */
        @Nullable
        String guild();

        /** The region the player stands in, null when unknown. */
        @Nullable
        String area();

        /** The hot zone the game knows (the tab header's timer), null when none. */
        @Nullable
        Hot hotZone(long now);

        /** Where {@code finds.json} lives, null while nothing may be written. */
        @Nullable
        File dir();

        /** A reading that differs from the tracked value (debug log). */
        void drift(Json row);
    }

    /** The +10 Item, Gem and Key Find of standing in a hot zone's region. */
    static final double HOT_ZONE_BONUS = 10;

    static final String HOT_ZONE = "Hot Zone";
    static final String FISH_BUFF = "Fish Buff";

    /** Skill passives that give a find: node name to the find. */
    private static final Map<String, Find> PASSIVES = Map.of("Grave Robber", Find.ITEM, "Greedy", Find.GEM);

    private static final double EPSILON = 0.0001;

    private final Env env;
    private final Map<String, FindStats> stats = new HashMap<>();
    private final Map<String, FindStore.Saved> saved = new TreeMap<>();
    private boolean loaded;
    private @Nullable Hot eventHot;

    public FindTracker(Env env) {
        this.env = env;
    }

    // ------------------------------------------------------------------ inputs

    /** A Profile page was read. */
    public void onProfile(ProfileReading r) {
        String key = env.character();
        if (key == null) return;
        switch (r.page()) {
            case OVERVIEW -> anchor(key, r);
            case SKILL_TREE -> passives(key, r);
            case TRINKETS -> trinkets(key, r);
            case SHARDS -> {}
        }
    }

    /**
     * The item in an armor slot, null when it is empty: its old share is replaced by the new item's lore values. {@code label} is the
     * item's name as the Profile menu shows it ({@code [+6] Lucky Helmet}).
     */
    public void onArmor(String slot, @Nullable String label, Map<Find, Double> lore) {
        String key = env.character();
        if (key == null) return;
        FindStats s = current(key);
        FindStore.Saved sv = saved(key);
        String old = sv.slots().get(slot);
        if (java.util.Objects.equals(old, label)) return;
        for (Find f : Find.values()) {
            // The first sighting of an item the anchor already lists keeps the menu's value.
            if (old == null && label != null && s.permanent(f).containsKey(label)) continue;
            s.withGear(f, old, label, lore.getOrDefault(f, 0.0));
        }
        if (label == null) sv.slots().remove(slot);
        else sv.slots().put(slot, label);
        persist(key);
    }

    /** A system line: an upgrade of a guild perk the player's own guild bought. */
    public void onChat(String clean) {
        String key = env.character();
        GuildPerkLine line = GuildPerkLine.of(clean);
        if (key == null || line == null || line.find() == null || !ownGuild(clean)) return;
        current(key).withGuildPerk(line);
        persist(key);
    }

    /** A fish buff was eaten: its find parts count for its duration. */
    public void onFishBuff(String buff, long seconds) {
        String key = env.character();
        if (key == null) return;
        long until = env.now() + seconds * 1000;
        FindBuffText.parse(buff).forEach((f, v) -> current(key).withBuff(f, FISH_BUFF, v, until));
    }

    /** The chat said a zone is an active hot zone for a time ("35mins 12s"). */
    public void onHotZone(String zone, String remaining) {
        eventHot = new Hot(zone, env.now() + BuffTime.seconds(remaining) * 1000L);
    }

    /** The connection ended: the hot zone the chat named is forgotten (the characters' values are kept). */
    public void reset() {
        eventHot = null;
    }

    // ------------------------------------------------------------------ PlayerFinds

    @Override
    public double total(Find find) {
        String key = env.character();
        if (key == null) return 0;
        FindStats s = current(key);
        hotZone(s);
        return s.total(find, env.now());
    }

    @Override
    public boolean estimate(Find find) {
        String key = env.character();
        return key == null || current(key).estimate(find);
    }

    @Override
    public Map<String, Double> sources(Find find) {
        String key = env.character();
        if (key == null) return Map.of();
        FindStats s = current(key);
        hotZone(s);
        Map<String, Double> out = new LinkedHashMap<>(s.permanent(find));
        s.buffs(find, env.now()).forEach(b -> out.merge(b.label(), b.value(), Double::sum));
        return out;
    }

    // ------------------------------------------------------------------ internals

    private void anchor(String key, ProfileReading r) {
        FindStats s = current(key);
        hotZone(s);
        long now = env.now();
        boolean any = false;
        for (StatLine line : r.stats()) {
            Find f = Find.ofName(line.name());
            if (f == null) continue;
            // With no source known yet (a new character) the whole reading would be the drift: nothing to compare.
            double drift = s.permanent(f).isEmpty() ? 0 : s.drift(line, now);
            if (Math.abs(drift) > EPSILON) env.drift(driftRow(f, drift, line, s, now));
            s.anchor(line);
            // The sources that are trinkets are remembered so a trinket taken off can be dropped later.
            for (Source src : line.sources())
                if (src.kind() == SourceKind.TRINKET) saved(key).trinkets().add(src.label());
            any = true;
        }
        if (any) persist(key);
    }

    private static Json driftRow(Find f, double drift, StatLine line, FindStats s, long now) {
        Map<String, Double> read = new LinkedHashMap<>();
        for (Source src : line.sources()) read.merge(src.label(), src.value(), Double::sum);
        Map<String, Double> tracked = new LinkedHashMap<>(s.permanent(f));
        s.buffs(f, now).forEach(b -> tracked.merge(b.label(), b.value(), Double::sum));
        return Json.obj()
                .put("event", "find_drift")
                .put("t", now)
                .put("find", f.label())
                .put("read", line.total())
                .put("tracked", s.total(f, now))
                .put("drift", drift)
                .raw("readSources", breakdown(read))
                .raw("trackedSources", breakdown(tracked));
    }

    private static String breakdown(Map<String, Double> m) {
        StringBuilder b = new StringBuilder("{");
        m.forEach((k, v) -> {
            if (b.length() > 1) b.append(',');
            b.append(Json.str(k)).append(':').append(Json.num(v));
        });
        return b.append('}').toString();
    }

    private void passives(String key, ProfileReading r) {
        FindStats s = current(key);
        boolean any = false;
        for (SkillNode n : r.nodes()) {
            Find f = PASSIVES.get(n.name());
            if (f == null || n.kind() != SkillNode.Kind.PASSIVE) continue;
            s.withPassive(f, n.name(), n.currentValue());
            any = true;
        }
        if (any) persist(key);
    }

    private void trinkets(String key, ProfileReading r) {
        FindStats s = current(key);
        FindStore.Saved sv = saved(key);
        boolean changed = false;
        var it = sv.trinkets().iterator();
        while (it.hasNext()) {
            String label = it.next();
            boolean worn = r.trinkets().stream().anyMatch(t -> t.name().equalsIgnoreCase(label));
            if (worn) continue;
            for (Find f : Find.values()) s.dropSource(f, label);
            it.remove();
            changed = true;
        }
        if (changed) persist(key);
    }

    /** The hot zone's +10 is a buff while the player stands in its region, and is dropped otherwise. */
    private void hotZone(FindStats s) {
        long now = env.now();
        Hot h = eventHot != null && eventHot.untilMs() > now ? eventHot : env.hotZone(now);
        String area = env.area();
        boolean here = h != null && h.untilMs() > now && area != null && HotZone.sameRegion(h.zone(), area);
        for (Find f : Find.values()) {
            if (here) s.withBuff(f, HOT_ZONE, HOT_ZONE_BONUS, h.untilMs());
            else s.dropBuff(f, HOT_ZONE);
        }
    }

    private boolean ownGuild(String clean) {
        String guild = env.guild();
        if (guild == null) return false;
        String tag = guild.replaceAll("[\\[\\]\\s]", "");
        return !tag.isEmpty() && clean.replaceAll("\\s", "").startsWith("[" + tag + "]");
    }

    private FindStats current(String key) {
        return stats.computeIfAbsent(key, k -> {
            FindStats s = new FindStats();
            FindStore.Saved sv = saved(k);
            sv.sources().forEach(s::restore);
            return s;
        });
    }

    private FindStore.Saved saved(String key) {
        File dir = loaded ? null : env.dir();
        if (dir != null) {
            loaded = true;
            saved.putAll(FindStore.read(dir));
        }
        return saved.computeIfAbsent(key, k -> new FindStore.Saved());
    }

    private void persist(String key) {
        FindStats s = current(key);
        FindStore.Saved sv = saved(key);
        for (Find f : Find.values()) sv.sources().put(f, new LinkedHashMap<>(s.permanent(f)));
        File dir = env.dir();
        if (dir == null) return;
        dir.mkdirs();
        FindStore.write(dir, saved);
    }
}
