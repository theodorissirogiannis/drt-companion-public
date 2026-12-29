package com.drtheory.companion.core.dry;

import com.drtheory.companion.core.domain.ProcKind;
import com.drtheory.companion.core.domain.RiftTitan;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.stats.StatsTally;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The rules that turn kills, drops and completed dungeon runs into a {@link DryModel}'s counters and marks (pure). Live play and the
 * one-time reading of the history both run through this class, so the seeded numbers follow the same rules as the live ones.
 *
 * <ul>
 *   <li>A kill in the overworld counts for its tier (1 to 5), unless it is a rift's or gateway's mob (they drop nothing; the event pays by its reward). A kill in a dungeon counts for the dungeon's roll count instead: DR's dungeon
 *       mobs drop nothing; the run's rewards (with a chance of a mythic for every mob killed) come when it is completed. Kills anywhere else
 *       (rifts, conquests, events) count for neither.
 *   <li>A gear drop for you from a mob of tier T and rarity R starts T's and T-R's counts again; a named elite's item also starts that
 *       elite's count again.
 *   <li>A completed dungeon run adds one roll per mob you killed in it to its dungeon and to the overall count; a mythic among its rewards
 *       starts both counts again.
 * </ul>
 */
public final class DryTally {

    /** The overworld, where mob drops come from. */
    public static final String OVERWORLD = "minecraft:overworld";
    /** The prefix of a dungeon instance's dimension ({@code core.domain.world.MapWorld} has the same text; a test pins them together). */
    public static final String DUNGEON_PREFIX = "minecraft:dungeon_";

    private final DryModel model;
    private String dungeonDim;
    private long dungeonKills;
    private final Map<Long, LootFacts.MobKill> lootKills = new LinkedHashMap<>();

    public DryTally(DryModel model) {
        this.model = model;
    }

    public DryModel model() {
        return model;
    }

    /** Whether a dimension is a dungeon instance. */
    public static boolean isDungeon(String dim) {
        return dim != null && dim.startsWith(DUNGEON_PREFIX);
    }

    /**
     * One kill of yours of tier {@code tier} in dimension {@code dim}; {@code event} is a kill of a rift's or gateway's mob, which drops
     * nothing of its own and so counts for no tier (in a dungeon every kill is a roll whatever it is).
     */
    public void kill(String dim, int tier, boolean event) {
        if (isDungeon(dim)) {
            if (!dim.equals(dungeonDim)) {
                dungeonDim = dim; // another instance: the earlier one's kills were never completed
                dungeonKills = 0;
            }
            dungeonKills++;
        } else if (OVERWORLD.equals(dim) && !event) {
            model.killTier(tier);
        }
    }

    /** One kill of a named elite (counted once per elite kill, however many lines told it). */
    public void killElite(String elite) {
        model.killElite(elite);
    }

    /** A gear drop for you from a mob: tier, rarity ({@code COMMON} ... {@code RED_MYTHIC}) and the time. */
    public void mobDrop(int tier, String rarity, long now) {
        model.gearDrop(tier, rarity, now);
    }

    /** A named elite's item dropped for you (a mob's drop or a dungeon reward). */
    public void eliteDrop(String elite, long now) {
        model.eliteDrop(elite, now);
    }

    /** The kills of the dungeon not yet completed (what the next completion rolls). */
    public long pendingRolls() {
        return dungeonKills;
    }

    /** A completed dungeon run: its kills become rolls, and {@code mythic} (a mythic among its rewards) starts the counts again. */
    public void dungeonCompleted(String dungeon, boolean mythic, long now) {
        if (dungeon != null && !dungeon.isEmpty()) {
            model.rolls(dungeon, dungeonKills);
            if (mythic) model.dungeonMythic(dungeon, now);
        }
        dungeonKills = 0;
        dungeonDim = null;
    }

    /** Forgets the kills of a dungeon in progress (a reset of the dungeons). */
    public void forgetPending() {
        dungeonKills = 0;
        dungeonDim = null;
    }
    /** Applies the same chronological loot stream for replay and live tracking. */
    public void loot(LootFacts f) {
        switch (f) {
            case LootFacts.MobKill k -> {
                lootKills.put(k.t(), k);
                while (lootKills.size() > 400)
                    lootKills.remove(lootKills.keySet().iterator().next());
                if (k.kind() == LootFacts.KillKind.NORMAL && k.tier() >= 1 && k.tier() <= 5)
                    model.add("L|scroll|combat", 1);
            }
            case LootFacts.ItemFromKill i -> slime(i);
            case LootFacts.OreMined o -> {
                if (o.tier() >= 1 && o.tier() <= 5) model.add("L|scroll|mining", 1);
            }
            case LootFacts.FishCaught c -> {
                if (c.tier() >= 1 && c.tier() <= 5) model.add("L|scroll|fishing", 1);
            }
            case LootFacts.TreasureScroll s ->
                model.mark("L|scroll|" + s.source().name().toLowerCase(java.util.Locale.ROOT), s.t());
            case LootFacts.Proc p -> {
                if (p.kind() == ProcKind.TREASURE_FIND && p.activity() == LootFacts.Activity.MINING)
                    model.add("L#mining", 1);
                if (p.kind() == ProcKind.TREASURE_FIND && p.activity() == LootFacts.Activity.FISHING)
                    model.add("L#fishing", 1);
            }
            case LootFacts.ProfessionTreasure p -> profession(p);
            case LootFacts.DungeonResult d -> {
                if (d.eligible() && d.dungeon() != null && !d.dungeon().isBlank()) {
                    String key = "L|dungeon|" + d.dungeon();
                    model.add(key, 1);
                    model.add("L|dungeon|*", 1);
                    if (d.transOrbs() > 0) {
                        model.mark(key, d.t());
                        model.mark("L|dungeon|*", d.t());
                    }
                }
            }
            case LootFacts.TitanKilled t -> {
                String type = t.type() == null ? "" : t.type().replaceFirst("^T[1-5]\\s+", "");
                String grade = RiftTitan.grade(type);
                if (!grade.equals("unknown")) {
                    model.add("L#titan", 1);
                    model.mark("L|titan|" + grade, t.t());
                }
            }
            case LootFacts.TrinketResult r -> {
                if (r.kind() != null
                        && r.rarity() != null
                        && List.of("headhunter", "merchant").contains(r.kind())
                        && List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY")
                                .contains(r.rarity())) {
                    model.add("L#trinket", 1);
                    model.mark("L|trinket|" + r.rarity(), r.t());
                }
            }
            default -> {}
        }
    }

    private void profession(LootFacts.ProfessionTreasure p) {
        String reward = p.reward();
        if (p.source() == LootFacts.Activity.MINING && ("Chaos".equals(reward) || "Wisdom".equals(reward)))
            model.mark("L|mining|" + reward, p.t());
        if (p.source() == LootFacts.Activity.FISHING && ("Name Tag".equals(reward) || "Lore Book".equals(reward)))
            model.mark("L|fishing|" + reward, p.t());
    }

    private void slime(LootFacts.ItemFromKill i) {
        LootFacts.MobKill kill = lootKills.get(i.killT());
        if (kill == null || kill.kind() != LootFacts.KillKind.SLIME) return;
        String kind = StatsTally.itemKind(i.category(), i.itemName());
        if (kind.equals("other") || kind.equals("Healing potion")) return;
        model.add("L#slime", 1);
        String outcome = switch (kind) {
            case "Orb of Duplication" -> "Duplication";
            case "Orb of Chaos" -> "Chaos";
            case "Orb of Wisdom" -> "Wisdom";
            case "Fated Tablet" -> "Fated Tablet";
            default -> null;
        };
        if (outcome != null) model.mark("L|slime|" + outcome, i.t());
    }
}
