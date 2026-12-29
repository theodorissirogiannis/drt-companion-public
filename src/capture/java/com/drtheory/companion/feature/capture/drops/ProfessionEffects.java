package com.drtheory.companion.feature.capture.drops;

import com.drtheory.companion.core.chat.parse.ItemRules;
import com.drtheory.companion.core.chat.parse.ProfessionRules;
import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.core.domain.ProcKind;
import com.drtheory.companion.core.domain.RunCounters.Experience;
import com.drtheory.companion.core.domain.RunCounters.ExperienceBonus;
import com.drtheory.companion.core.domain.RunCounters.ExperienceByTier;
import com.drtheory.companion.core.domain.RunCounters.FishBuffs;
import com.drtheory.companion.core.domain.RunCounters.FishCaughtMessages;
import com.drtheory.companion.core.domain.RunCounters.FishFortune;
import com.drtheory.companion.core.domain.RunCounters.FishMissed;
import com.drtheory.companion.core.domain.RunCounters.Fishing;
import com.drtheory.companion.core.domain.RunCounters.FishingJunk;
import com.drtheory.companion.core.domain.RunCounters.LureFish;
import com.drtheory.companion.core.domain.RunCounters.Mining;
import com.drtheory.companion.core.domain.event.ProfessionEvent;
import com.drtheory.companion.core.domain.event.ProfessionEvent.ExpGain;
import com.drtheory.companion.core.domain.event.ProfessionEvent.FishBuff;
import com.drtheory.companion.core.domain.event.ProfessionEvent.FishCaught;
import com.drtheory.companion.core.domain.event.ProfessionEvent.FishExamine;
import com.drtheory.companion.core.domain.event.ProfessionEvent.Lure;
import com.drtheory.companion.core.domain.event.ProfessionEvent.OreAttempt;
import com.drtheory.companion.core.domain.event.ProfessionEvent.ProfessionLevel;
import com.drtheory.companion.core.domain.event.ProfessionEvent.Resurgence;
import com.drtheory.companion.core.domain.event.ProfessionEvent.ToolProc;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.domain.stats.LootOutcomes;
import com.drtheory.companion.core.text.Text;
import com.drtheory.companion.feature.capture.ChatRow;
import com.drtheory.companion.feature.capture.KillTracker;
import com.drtheory.companion.feature.capture.RunTracker;
import com.drtheory.companion.feature.capture.StatsFacts;
import com.drtheory.companion.feature.capture.finds.FindLive;
import com.drtheory.companion.hud.ProfessionXp;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.session.PlayerState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

/** Applies the mining and fishing events: run counters, the profession bar and events.jsonl rows. */
final class ProfessionEffects {

    private static long lastMiningT = 0;
    private static long lastFishingT = 0;

    private ProfessionEffects() {}

    /** Forgets which tool was used last (tests that dispatch lines share the JVM). */
    static void resetForTest() {
        lastMiningT = 0;
        lastFishingT = 0;
    }

    static void apply(ProfessionEvent event) {
        switch (event) {
            case ToolProc e -> proc(e);
            case FishExamine e -> {
                lastFishingT = System.currentTimeMillis();
                RunTracker.count(Fishing.CAT, Fishing.CATCHES_EXAMINED, 1);
                ChatRow.of("fish_examine").write();
            }
            case FishCaught e -> {
                RunTracker.count(Fishing.CAT, Fishing.CAUGHT_MESSAGES, 1);
                RunTracker.count(FishCaughtMessages.CAT, e.fish(), 1);
                ChatRow.of("fish_caught").put("fish", e.fish()).write();
            }
            case Resurgence e -> {
                lastMiningT = System.currentTimeMillis();
                RunTracker.count(Mining.CAT, Mining.RESURGENCE, 1);
                ChatRow.of("resurgence").write();
            }
            case Lure e -> {
                lastFishingT = System.currentTimeMillis();
                RunTracker.count(Fishing.CAT, Fishing.LURE, 1);
                RunTracker.count(LureFish.CAT, e.fish(), 1);
                ChatRow.of("lure").put("fish", e.fish()).write();
            }
            case OreAttempt e -> {
                lastMiningT = System.currentTimeMillis();
                RunTracker.count(Mining.CAT, e.saved() ? Mining.ORE_SAVED : Mining.FAILED, 1);
                ChatRow.of(e.saved() ? "mining_saved" : "mining_failed").write();
            }
            case ProfessionLevel e -> level(e);
            case ExpGain e -> exp(e);
            case FishBuff e -> {
                FindLive.onFishBuff(e);
                RunTracker.count(FishBuffs.CAT, e.kind(), 1);
                ChatRow.of("fish_buff")
                        .put("kind", e.kind())
                        .put("buff", e.buff())
                        .put("seconds", e.seconds())
                        .write();
            }
        }
    }

    /**
     * Pickaxe / spear lines to mining / fishing counters. Treasure lines are shared ("YOU FOUND SOME TREASURE! -- X")
     * and go to the profession of the held tool / the last activity; the item that then lands in the inventory is a
     * find, not a drop (FoundItems).
     */
    private static void proc(ToolProc e) {
        String prof = switch (e.proc()) {
            case MINE_DOUBLE, MINE_TRIPLE, MINE_GEMS, MINE_DURABILITY, MINE_FRACTURED -> mining(e);
            case TREASURE -> treasure(e);
            case JUNK -> {
                RunTracker.count(Fishing.CAT, Fishing.JUNK_FIND, 1);
                RunTracker.count(FishingJunk.CAT, e.detail(), 1);
                FoundItems.mark(e.detail(), "fishing junk");
                yield Fishing.CAT;
            }
            default -> fishing(e);
        };
        procFact(e, prof);
        if (e.proc() == ProfessionEvent.Proc.TREASURE) {
            String reward = LootOutcomes.professionReward(e.detail(), java.util.List.of());
            if (reward != null)
                StatsFacts.publish(new LootFacts.ProfessionTreasure(
                        System.currentTimeMillis(),
                        prof.equals(Fishing.CAT) ? LootFacts.Activity.FISHING : LootFacts.Activity.MINING,
                        reward));
        }
        ChatRow.of(prof + "_proc").put("text", e.text()).write();
        stamp(prof);
    }

    /** The proc line to the Statistics module: the find kinds DR prints for ore, fish, treasure and junk. */
    private static void procFact(ToolProc e, String prof) {
        ProcKind kind = switch (e.proc()) {
            case MINE_DOUBLE, FISH_DOUBLE -> ProcKind.DOUBLE_FIND;
            case MINE_TRIPLE, FISH_TRIPLE -> ProcKind.TRIPLE_FIND;
            case MINE_GEMS -> ProcKind.GEM_FIND;
            case TREASURE -> ProcKind.TREASURE_FIND;
            case JUNK -> ProcKind.JUNK_FIND;
            default -> null;
        };
        if (kind == null) return;
        int amount = (int) Math.max(1, Math.min(e.amount(), Integer.MAX_VALUE));
        var activity = prof.equals(Mining.CAT) ? LootFacts.Activity.MINING : LootFacts.Activity.FISHING;
        StatsFacts.publish(new LootFacts.Proc(
                System.currentTimeMillis(), kind, amount, kind == ProcKind.GEM_FIND ? e.text() : e.detail(), activity));
    }

    private static String mining(ToolProc e) {
        switch (e.proc()) {
            case MINE_DOUBLE -> RunTracker.count(Mining.CAT, Mining.DOUBLE_FIND, 1);
            case MINE_TRIPLE -> RunTracker.count(Mining.CAT, Mining.TRIPLE_FIND, 1);
            case MINE_GEMS -> {
                RunTracker.count(Mining.CAT, Mining.GEM_FIND, 1);
                RunTracker.count(Mining.CAT, Mining.GEM_FIND_GEMS, e.amount());
            }
            case MINE_DURABILITY -> RunTracker.count(Mining.CAT, Mining.DURABILITY_SAVES, 1);
            default -> RunTracker.count(Mining.CAT, Mining.FRACTURED, 1);
        }
        return Mining.CAT;
    }

    private static String fishing(ToolProc e) {
        switch (e.proc()) {
            case FISH_DOUBLE -> RunTracker.count(Fishing.CAT, Fishing.DOUBLE_FIND, 1);
            case FISH_TRIPLE -> RunTracker.count(Fishing.CAT, Fishing.TRIPLE_FIND, 1);
            case FISH_SAVED -> RunTracker.count(Fishing.CAT, Fishing.FISH_SAVED, 1);
            case FORTUNE -> {
                RunTracker.count(Fishing.CAT, Fishing.FORTUNE, 1);
                RunTracker.count(FishFortune.CAT, e.detail(), 1);
            }
            case SLIPPED -> {
                RunTracker.count(Fishing.CAT, Fishing.FAILED, 1);
                RunTracker.count(FishMissed.CAT, e.detail(), 1);
            }
            default -> {
                RunTracker.count(Fishing.CAT, Fishing.CAUGHT_MESSAGES, 1);
                RunTracker.count(FishCaughtMessages.CAT, e.detail(), e.amount());
            }
        }
        return Fishing.CAT;
    }

    private static String treasure(ToolProc e) {
        String prof = professionNow().equals("fishing") ? Fishing.CAT : Mining.CAT;
        RunTracker.count(prof, prof.equals(Fishing.CAT) ? Fishing.TREASURE_FIND : Mining.TREASURE_FIND, 1);
        RunTracker.count(prof + "Treasure", e.detail(), 1);
        FoundItems.mark(e.detail(), prof + " treasure");
        return prof;
    }

    private static void stamp(String prof) {
        if (prof.equals("fishing")) lastFishingT = System.currentTimeMillis();
        else lastMiningT = System.currentTimeMillis();
    }

    /** The run counter category of a profession tool: mining, fishing, or {@code profession:<label>} for the rest. */
    static String category(ItemKind tool, String label) {
        return switch (tool) {
            case PICKAXE -> Mining.CAT;
            case FISHING_TOOL -> Fishing.CAT;
            default -> "profession:" + label;
        };
    }

    private static void level(ProfessionLevel e) {
        String tool = e.tool();
        String prof = category(ProfessionRules.toolKind(tool), tool);
        RunTracker.count(prof, prof.equals(Fishing.CAT) ? Fishing.LEVEL_UPS : Mining.LEVEL_UPS, 1);
        RunTracker.count(prof, "reachedLevel " + e.level(), 1);
        ChatRow.of("profession_level").put("tool", tool).put("level", e.level()).write();
    }

    /**
     * Tool XP is counted from the item's dr:xp (InventoryWatcher): for a profession line only the level progress for
     * the profession bar is kept.
     */
    private static void exp(ExpGain e) {
        if (e.profession()) {
            String prof = professionNow();
            ProfessionXp.profXp(prof, e.current(), e.max());
            ChatRow.of("profession_xp")
                    .put("profession", prof)
                    .put("xp", e.amount())
                    .put("progress", e.progress())
                    .write();
            return;
        }
        int tier = KillTracker.recentKillTier();
        PlayerState.setXp(e.current(), e.max());
        RunTracker.count(Experience.CAT, Experience.TOTAL, e.amount());
        RunTracker.count(Experience.CAT, Experience.GAINS, 1);
        RunTracker.count(ExperienceByTier.CAT, "T" + tier, e.amount());
        if (e.bonus() != null) RunTracker.count(ExperienceBonus.CAT, Text.shape(e.bonus()), e.amount());
        ChatRow.of("xp_gain")
                .put("xp", e.amount())
                .put("killTier", tier)
                .put("bonus", e.bonus())
                .put("progress", e.progress())
                .write();
    }

    /** Which profession a "+N EXP [a/b EXP]" line belongs to: the held tool, else the latest activity. */
    private static String professionNow() {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            ItemStack held = mc.player.getMainHandItem();
            if (held.get(DataComponents.CUSTOM_DATA) != null) {
                switch (ItemRules.kind(new ItemRecord(held).drType)) {
                    case PICKAXE -> {
                        return "mining";
                    }
                    case FISHING_TOOL -> {
                        return "fishing";
                    }
                    default -> {}
                }
            }
        }
        return lastFishingT > lastMiningT ? "fishing" : lastMiningT > 0 ? "mining" : "profession:unknown";
    }
}
