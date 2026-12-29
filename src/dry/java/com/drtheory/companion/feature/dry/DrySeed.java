package com.drtheory.companion.feature.dry;

import com.drtheory.companion.core.chat.parse.ItemRules;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.dry.DryFacts;
import com.drtheory.companion.core.dry.DryModel;
import com.drtheory.companion.core.dry.DryTally;
import com.drtheory.companion.platform.run.PastActivity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * Reads the player's recorded history once ({@link PastActivity}: kills, named-elite kills, gear drops and completed dungeons of every run,
 * for one character, before a cut-off time), to start the dry counters with real numbers.
 *
 * <p>The events of all runs are put in the order of their time stamp (milliseconds) and run through {@link DryTally}, the rules live play
 * uses. Within one millisecond a kill comes first, then a named-elite kill, a drop, a completed dungeon. The precision is the log's: a drop's
 * time is when the item reached the inventory, a kill's when the mob died, so a kill that happened after you picked a drop up (picked up
 * late) can only be counted before it when the stamps say so. A mob drop of a run the log never saw (the mod was off) is missing, as are
 * kills made then.
 */
public final class DrySeed {

    private record Ev(long t, int rank, Consumer<DryTally> apply) {}

    /** The model read from {@code past} for {@code player}: only events before {@code cutoff} (epoch ms) count; its {@code seededAt} is the cut-off. */
    public static DryModel seed(PastActivity past, String player, long cutoff) {
        return seedTally(past, player, cutoff, false, null).model();
    }

    /** Replays new loot on a copy of an existing model, or all history for a new character. */
    static DryTally seedTally(PastActivity past, String player, long cutoff, boolean testShard, DryModel existing) {
        List<Ev> legacy = new ArrayList<>();
        DryEvents event = new DryEvents();
        boolean repairDungeon = existing != null && !existing.dungeonBinSeeded() && !existing.empty();
        for (DryFacts f :
                existing == null || repairDungeon ? past.of(player, cutoff, testShard) : List.<DryFacts>of()) {
            Ev ev = switch (f) {
                case DryFacts.Kill k ->
                    // The event check runs when the kill is applied, in time order: it remembers where the event mobs
                    // died.
                    new Ev(k.t(), 0, t -> t.kill(k.dim(), k.tier(), event.event(k.name(), k.x(), k.z(), k.t())));
                case DryFacts.EliteKill k -> new Ev(k.t(), 1, t -> t.killElite(k.elite()));
                case DryFacts.GearDrop g -> {
                    Consumer<DryTally> effects = dropEffects(g, g.t());
                    yield effects == null ? null : new Ev(g.t(), 2, effects);
                }
                case DryFacts.DungeonDone d ->
                    new Ev(d.t(), 3, t -> t.dungeonCompleted(d.dungeon(), d.mythic(), d.t()));
            };
            if (ev != null) legacy.add(ev);
        }
        List<Ev> events = new ArrayList<>();
        for (LootFacts f : past.loot(player, cutoff, testShard)) {
            int rank = f instanceof LootFacts.MobKill
                            || f instanceof LootFacts.OreMined
                            || f instanceof LootFacts.FishCaught
                    ? 0
                    : 1;
            events.add(new Ev(f.t(), rank, t -> t.loot(f)));
        }
        var order = Comparator.comparingLong(Ev::t).thenComparingInt(Ev::rank);
        DryTally tally = new DryTally(existing == null ? new DryModel() : copy(existing));
        if (existing == null) events.addAll(legacy);
        events.sort(order);
        if (existing == null || existing.lootSeededAt() == 0) for (Ev e : events) e.apply.accept(tally);
        if (existing != null && (!existing.professionSeeded() || repairDungeon) && !existing.empty()) {
            DryTally replay = new DryTally(new DryModel());
            events.addAll(legacy);
            events.sort(order);
            for (Ev e : events) e.apply.accept(replay);
            if (!existing.professionSeeded() && existing.lootSeededAt() != 0)
                tally.model().repairProfessionsFrom(replay.model());
            if (repairDungeon) tally.model().repairDungeonMarksFrom(replay.model());
        }
        if (existing == null) {
            tally.model().seededAt(cutoff);
            tally.model().rules(DryModel.RULES);
        }
        tally.model().lootSeededAt(cutoff);
        tally.model().professionSeeded(true);
        tally.model().dungeonBinSeeded(true);
        return tally;
    }

    static DryModel copy(DryModel original) {
        DryModel copy = new DryModel();
        copy.seededAt(original.seededAt());
        copy.rules(original.rules());
        copy.lootSeededAt(original.lootSeededAt());
        copy.professionSeeded(original.professionSeeded());
        copy.dungeonBinSeeded(original.dungeonBinSeeded());
        original.counters().forEach(copy::putCounter);
        original.marks().forEach(copy::putMark);
        return copy;
    }

    /**
     * What a gear drop does at {@code at}, or null when it counts for nothing: a mob's drop for you ({@code Monster Drop} or {@code Reward})
     * counts for its tier and rarity; an item of a named elite also counts for the elite when it came from a mob or as a dungeon reward.
     * Live play ({@link DryLive}) applies the same.
     */
    static Consumer<DryTally> dropEffects(DryFacts.GearDrop g, long at) {
        String elite = DryElites.of(g.set(), g.itemName());
        boolean mob = g.mine() && ItemRules.isMobDrop(g.originCategory());
        boolean named = elite != null && g.mine() && (mob || "Dungeon Reward".equals(g.originCategory()));
        if (!mob && !named) return null;
        return t -> {
            if (mob) t.mobDrop(g.tier(), g.rarity(), at);
            if (named) t.eliteDrop(elite, at);
        };
    }

    private DrySeed() {}
}
