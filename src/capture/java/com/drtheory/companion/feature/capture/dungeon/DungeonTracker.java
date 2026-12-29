package com.drtheory.companion.feature.capture.dungeon;

import com.drtheory.companion.core.chat.parse.DungeonRules;
import com.drtheory.companion.core.chat.parse.ItemRules;
import com.drtheory.companion.core.chat.parse.Rule;
import com.drtheory.companion.core.domain.CurrentDungeon;
import com.drtheory.companion.core.domain.DrWorlds;
import com.drtheory.companion.core.domain.DungeonInfo;
import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.core.domain.RunCounters.DungeonClearSeconds;
import com.drtheory.companion.core.domain.RunCounters.DungeonMountsCounts;
import com.drtheory.companion.core.domain.RunCounters.DungeonRewards;
import com.drtheory.companion.core.domain.RunCounters.Dungeons;
import com.drtheory.companion.core.domain.dungeon.DungeonMounts;
import com.drtheory.companion.core.domain.event.DungeonEvent;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.dry.DryFacts;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.feature.capture.RunTracker;
import com.drtheory.companion.feature.capture.StatsFacts;
import com.drtheory.companion.feature.capture.conquest.api.ConquestEvents;
import com.drtheory.companion.feature.capture.dungeon.api.DungeonScore;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.item.HoverDrop;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.session.SharedDungeon;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import net.minecraft.client.Minecraft;

/**
 * One record per dungeon (dungeons.jsonl + run counters), built from DR's dungeon chat (verified on the instance logs):
 *
 *   [Dungeon] You have entered Infernal Abyss.
 *   Dungeon Modifiers:  /  - The damage of all monsters is increased by 160%.  (one line each)
 *   Base Loot Multiplier: 2.07  /  Completion Loot Multiplier: 2.60
 *   Mob Health Scaling: 0.75 (2 players)
 *   Upon completion of this dungeon, the final boss will have a 17.33% chance to drop an Orb of Transcendence.
 *   TITLE "Dungeon Complete!"                                       (T1 Bandit Trove)
 *   >> 'Daeyner, The Infernal Lord' has been slain by a group of adventurers!   (broadcast; ours if Group has us)
 *   Group: Player6, Player1  /  Loot Multiplier: 2.60  /  Completion Time: 33m 10s
 *   Kill Score Leaderboard:  /  1) Player1: 218
 *   Rewards:  /  +122G  /  'X' has been deposited in your collection bin…  /  Player1 has received: SHOW (hover = item)
 *   You will be teleported out in 30 seconds.  /  [Dungeon] Player1 has left the dungeon.
 *
 * Rewards are classified as Orb of Wisdom, Orb of Transcendence, scrap, gems or normal drops; the record says whether a
 * Wisdom / Transcendence orb actually dropped this time (not only the chance).
 */
public final class DungeonTracker {

    /** One reward item, aggregated per name across the three ways DR hands rewards out. */
    private static final class Reward {
        final String name;
        String kind = "other";
        int tier;
        String rarity;
        int received, binned, inventory; // "has received" (hover count), collection-bin lines, inventory gains

        Reward(String name) {
            this.name = name;
        }
        /** The sources overlap (an item can appear in all three), so the largest one is the real quantity. */
        int count() {
            return Math.max(received, Math.max(binned, inventory));
        }
    }

    private static final class Dungeon {
        String name;
        long enteredAt;
        String runId;
        Double baseMult, completionMult, lootMult, transcendenceChance, mobScaling;
        Integer players, killScore, killRank;
        String boss, group;
        /** Every row of the Kill Score Leaderboard, in DR's order. */
        final List<DungeonScore> scores = new ArrayList<>();

        long completedAt;
        long completionTimeSec = -1;
        long rewardGems;
        DungeonMounts.Drop mount;
        final List<String> modifiers = new ArrayList<>();
        final Map<String, Reward> rewards = new LinkedHashMap<>();
    }

    private static Dungeon cur = null;
    private static boolean inModifiers = false, inRewards = false, inScores = false;
    private static String pendingBoss = null;
    private static long pendingBossT = 0, ourGroupT = 0, finalizeAt = 0;

    private static DungeonInfo info;
    private static Dungeon infoOf;
    private static int infoMods = -1;
    private static Object[] infoKey;

    /**
     * The entry facts of the dungeon you are in (modifiers, loot multipliers, mob health, transcendence chance), or null outside one. Client
     * thread (chat and the HUD both run there); the snapshot is rebuilt only when the chat added something.
     */
    public static DungeonInfo info() {
        Dungeon d = cur;
        if (d == null) return info = null;
        Object[] key = {d.baseMult, d.completionMult, d.mobScaling, d.players, d.transcendenceChance};
        if (info == null || infoOf != d || infoMods != d.modifiers.size() || !Arrays.equals(key, infoKey)) {
            info = new DungeonInfo(
                    d.name, d.modifiers, d.baseMult, d.completionMult, d.mobScaling, d.players, d.transcendenceChance);
            infoOf = d;
            infoMods = d.modifiers.size();
            infoKey = key;
        }
        return info;
    }

    /** What the dungeon rules may ask about the tracker. */
    private static final DungeonRules.State STATE = new DungeonRules.State() {
        @Override
        public boolean active() {
            return cur != null;
        }

        @Override
        public boolean inModifiers() {
            return inModifiers;
        }

        @Override
        public boolean inScores() {
            return inScores;
        }

        @Override
        public boolean inRewards() {
            return inRewards;
        }

        @Override
        public boolean afterOurBoss(long now) {
            return now - ourGroupT < 3000L;
        }
    };

    /**
     * Runs the line through {@link DungeonRules#ALL}: the first rule that applies yields an event, which is applied
     * here. True when the line was a dungeon line (consumed); collection-bin lines are observed, not consumed.
     */
    public static boolean onLine(String clean, ItemRecord hoverItem) {
        boolean rows = Session.capturing();
        DungeonRules.Line line = new DungeonRules.Line(clean.trim(), System.currentTimeMillis(), STATE);
        try {
            for (Rule<DungeonRules.Line> rule : DungeonRules.ALL) {
                Matcher m = rule.match(line);
                if (m == null) continue;
                rule.translate(m, line).ifPresent(e -> {
                    if (rows) apply((DungeonEvent) e, line.now(), hoverItem);
                    else applyLight((DungeonEvent) e, line.now());
                });
                if (rule.disposition() != Rule.Disposition.CONTINUE)
                    return rows && rule.disposition() == Rule.Disposition.CONSUME;
            }
            return false;
        } finally {
            publish();
        }
    }

    /**
     * What a dungeon line changes with nothing recorded (the run module off, or capture paused): the current dungeon only, so the T5 helper and
     * the kill tiers know it. No run, row or counter is touched.
     */
    private static void applyLight(DungeonEvent event, long now) {
        switch (event) {
            case DungeonEvent.DungeonEntered e -> {
                if (cur != null && cur.completedAt == 0 && e.name().equalsIgnoreCase(cur.name)) {
                    cur.modifiers.clear();
                    inModifiers = false;
                    return;
                }
                cur = new Dungeon();
                cur.name = e.name();
                cur.enteredAt = now;
            }
            case DungeonEvent.ModifiersStarted e -> inModifiers = true;
            case DungeonEvent.ModifiersEnded e -> inModifiers = false;
            case DungeonEvent.Modifier e -> {
                if (cur != null) cur.modifiers.add(e.text());
            }
            case DungeonEvent.DungeonCompleted e -> {
                if (cur != null && cur.completedAt == 0) cur.completedAt = now;
            }
            case DungeonEvent.ScoresStarted e -> inScores = true;
            case DungeonEvent.ScoresEnded e -> inScores = false;
            case DungeonEvent.RewardsStarted e -> inRewards = true;
            case DungeonEvent.TeleportOut e -> finalizeAt = now + 35000L;
            case DungeonEvent.DungeonLeft e -> {
                if (isMe(e.player())) dropLight();
            }
            default -> {}
        }
    }

    /** Forgets the dungeon without a record (nothing was being recorded). */
    private static void dropLight() {
        cur = null;
        inRewards = inModifiers = inScores = false;
        finalizeAt = 0;
    }

    /** Hands the current dungeon to {@link SharedDungeon} when it changed. */
    private static void publish() {
        Dungeon d = cur;
        CurrentDungeon now =
                d == null ? null : new CurrentDungeon(d.name, d.enteredAt, d.modifiers, d.completedAt != 0);
        if (!java.util.Objects.equals(now, SharedDungeon.get())) SharedDungeon.set(now);
    }

    /** Every tick with nothing recorded: the teleport-out timer, and a dungeon the client has left (a dimension not a dungeon's). */
    public static void lightTick() {
        if (cur == null || Session.capturing()) return;
        long now = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        boolean timedOut = finalizeAt > 0 && now > finalizeAt;
        boolean away = mc.level != null
                && now - cur.enteredAt > 10_000L
                && !DrWorlds.isDungeonDimension(
                        mc.level.dimension().identifier().toString());
        if (timedOut || away) {
            dropLight();
            publish();
        }
    }

    private static void apply(DungeonEvent event, long now, ItemRecord hoverItem) {
        switch (event) {
            case DungeonEvent.DungeonEntered e -> entered(e.name(), now);
            case DungeonEvent.BossAnnounced e -> {
                pendingBoss = e.boss();
                pendingBossT = now;
            }
            case DungeonEvent.GroupLine e -> group(e.group(), now);
            case DungeonEvent.MountShards e -> MOUNTS.shards(e.shards(), now);
            case DungeonEvent.MountFound e -> {
                DungeonMounts.Drop drop = MOUNTS.found(e.mount(), now, ourGroupT); // null for another party's broadcast
                if (drop != null) onMount(drop);
            }
            case DungeonEvent.ModifiersStarted e -> inModifiers = true;
            case DungeonEvent.ModifiersEnded e -> inModifiers = false;
            case DungeonEvent.Modifier e -> {
                cur.modifiers.add(e.text());
                RunTracker.dungeonModifier(e.text());
            }
            case DungeonEvent.BaseMultiplier e -> cur.baseMult = e.value();
            case DungeonEvent.CompletionMultiplier e -> cur.completionMult = e.value();
            case DungeonEvent.MobScaling e -> {
                cur.mobScaling = e.health();
                cur.players = e.players();
            }
            case DungeonEvent.TranscendenceChance e -> cur.transcendenceChance = e.percent();
            case DungeonEvent.LootMultiplier e -> cur.lootMult = e.value();
            case DungeonEvent.CompletionTime e -> cur.completionTimeSec = e.seconds();
            case DungeonEvent.DungeonCompleted e -> {
                if (cur.completedAt == 0) cur.completedAt = now;
            }
            case DungeonEvent.ScoresStarted e -> inScores = true;
            case DungeonEvent.ScoresEnded e -> inScores = false;
            case DungeonEvent.KillScore e -> {
                cur.scores.add(new DungeonScore(e.rank(), e.player(), e.score()));
                if (isMe(e.player())) {
                    cur.killRank = e.rank();
                    cur.killScore = e.score();
                }
            }
            case DungeonEvent.RewardsStarted e -> rewardsStarted(now);
            case DungeonEvent.RewardGems e -> cur.rewardGems += e.amount();
            case DungeonEvent.RewardReceived e -> received(e.player(), hoverItem);
            case DungeonEvent.TeleportOut e -> finalizeAt = now + 35000L; // the "left" line normally comes first
            case DungeonEvent.DungeonLeft e -> {
                if (isMe(e.player())) finish("left"); // ChatEvents still logs dungeon_left
            }
        }
    }

    private static void entered(String name, long now) {
        if (cur != null && cur.completedAt == 0 && name.equalsIgnoreCase(cur.name) && RunTracker.dungeonRunActive()) {
            // The same dungeon again while its run is on (reconnect, /djoin): the same record and run go on; DR
            // repeats the modifier lines.
            cur.modifiers.clear();
            RunTracker.dungeonModifiersCleared();
            inModifiers = false;
            event("dungeon_reenter").put("dungeon", cur.name).write();
            return;
        }
        if (cur != null) finish("re-entered");
        cur = new Dungeon();
        RECENT.clear();
        cur.name = name;
        cur.enteredAt = now;
        RunTracker.dungeonEntered(cur.name); // may start the run this record belongs to
        cur.runId = RunTracker.id();
        RunTracker.dungeonModifiersCleared();
        MOUNTS.reset();
        RunTracker.count(Dungeons.CAT, "entered: " + cur.name, 1);
        event("dungeon_enter").put("dungeon", cur.name).write();
    }

    private static void group(String group, long now) {
        // The same "Group: ..." line follows a rift titan kill: let WorldEvents decide whether that titan was ours.
        ConquestEvents.titanGroup(containsMe(group));
        boolean ours = pendingBoss != null && now - pendingBossT < 3000L && containsMe(group);
        if (ours) {
            if (cur == null) {
                cur = new Dungeon();
                cur.name = "unknown";
                cur.enteredAt = now;
                cur.runId = RunTracker.id();
            }
            cur.boss = pendingBoss;
            cur.group = group;
            if (cur.completedAt == 0) cur.completedAt = now;
            ourGroupT = now;
        }
        pendingBoss = null;
    }

    private static void rewardsStarted(long now) {
        inRewards = true;
        for (Object[] g : RECENT) {
            if (now - (Long) g[0] <= 3000L) addInventory((ItemRecord) g[1], (Integer) g[2]);
        }
        RECENT.clear();
        if (cur.completedAt == 0) cur.completedAt = now;
    }

    /** The hover carries the stack size: capture 9 "has received" = 2x Orb of Wisdom in one line. */
    private static void received(String player, ItemRecord hoverItem) {
        if (!isMe(player) || hoverItem == null) return;
        Reward r = reward(hoverItem.cleanName());
        r.received += Math.max(1, hoverItem.count);
        HoverDrop d = new HoverDrop(hoverItem);
        r.tier = d.tier;
        r.rarity = d.rarity;
        r.kind = kind(r.name, hoverItem, null);
    }

    /** A collection-bin line ('X' has been deposited…) while rewards are being handed out = a reward. */
    public static void onCollectionBin(String itemName) {
        if (cur != null && inRewards) reward(itemName).binned++;
    }

    /**
     * An item entering the inventory while rewards are handed out (capture 9: 48 scrap went straight into the
     * inventory with no reward line, so the dungeon record missed it).
     */
    public static void onInventoryGain(ItemRecord r, int amount) {
        if (cur == null || r.drType == null || ItemRules.kind(r.drType) == ItemKind.GEM) return;
        if (!inRewards) {
            // The reward stack can land a tick before the "Rewards:" chat line (both at 19:04:47 in capture 9):
            // remember it and adopt it if "Rewards:" follows within 3 s.
            RECENT.add(new Object[] {System.currentTimeMillis(), r, amount});
            while (RECENT.size() > 64) RECENT.remove(0);
            return;
        }
        addInventory(r, amount);
    }

    private static final List<Object[]> RECENT = new ArrayList<>();

    private static void addInventory(ItemRecord r, int amount) {
        Reward w = reward(r.cleanName().replaceAll("\\s*\\d+g$", ""));
        w.inventory += amount;
        if (w.tier == 0) w.tier = r.tier;
        if (w.rarity == null) w.rarity = r.effectiveRarity();
        w.kind = kind(w.name, null, r.drType);
    }

    /** Called every client tick: finalize after the teleport-out timer if no "left" line arrived. */
    public static void tick() {
        if (cur != null && finalizeAt > 0 && System.currentTimeMillis() > finalizeAt) finish("teleported_out");
        publish();
    }

    private static Reward reward(String name) {
        Reward r = cur.rewards.get(name);
        if (r == null) {
            cur.rewards.put(name, r = new Reward(name));
            r.kind = kind(name, null, null);
        }
        return r;
    }

    /** wisdom / transcendence / scrap / gear / other — from the name, the hover, or the DR NBT type. */
    static String kind(String name, ItemRecord hover, String drType) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.contains("orb of wisdom")) return "wisdom";
        if (n.contains("transcendence") || "TRANSCENDENT_ORB".equals(drType)) return "transcendence";
        if (n.endsWith(" scrap") || ItemRules.kind(drType) == ItemKind.SCRAP) return "scrap";
        if (drType != null && ItemRules.isGear(drType)) return "gear";
        if (hover != null && new HoverDrop(hover).isGear()) return "gear";
        return "other";
    }

    private static final DungeonMounts.Watch MOUNTS = new DungeonMounts.Watch();

    /** A dungeon mount dropped for our run (new, or already unlocked and converted to portal shards). */
    private static void onMount(DungeonMounts.Drop drop) {
        cur.mount = drop;
        RunTracker.count(DungeonMountsCounts.CAT, drop.mount(), 1);
        if (drop.duplicate()) {
            RunTracker.count(DungeonMountsCounts.CAT, DungeonMountsCounts.UDUPLICATES, 1);
            RunTracker.count(DungeonMountsCounts.CAT, DungeonMountsCounts.USHARDS_FROM_DUPLICATES, drop.shards());
        }
        Session.eventsWriter()
                .write(Session.baseRow("chat_event")
                        .put("kind", "dungeon_mount")
                        .put("dungeon", cur.name)
                        .put("mount", drop.mount())
                        .put("mountDungeon", drop.dungeon())
                        .put("tier", drop.tier())
                        .put("duplicate", drop.duplicate())
                        .put("shards", drop.shards())
                        .toString());
        Session.chat("§d⚑ " + DungeonMounts.describe(drop.mount(), drop.duplicate(), drop.shards()));
    }

    /** The player is no longer in a dungeon dimension (seen by RunTracker): the dungeon is over. */
    public static void leftDimension() {
        if (cur != null) finish("left_dimension");
        else RunTracker.dungeonEnded();
        publish();
    }

    private static void finish(String why) {
        try {
            record(why);
        } finally {
            RunTracker.dungeonEnded(); // after the counts above: the run the dungeon started ends with it
        }
    }

    /** What a finished dungeon's rewards add up to, by kind. */
    private record Totals(int wisdom, int transcendence, int scrap, int gear, int other, String rewardsJson) {}

    private static void record(String why) {
        Dungeon d = cur;
        cur = null;
        inRewards = inModifiers = inScores = false;
        finalizeAt = 0;
        if (d == null || d.runId == null) return; // none, or seen with nothing recorded
        if (d.completedAt == 0) {
            event("dungeon_abandoned").put("dungeon", d.name).put("reason", why).write();
            return;
        }
        long measured = (d.completedAt - d.enteredAt) / 1000L;
        long seconds = d.completionTimeSec >= 0 ? d.completionTimeSec : measured;
        Totals t = totals(d);
        Session.dungeonsWriter()
                .write(row(d, t, why, seconds, d.completionTimeSec >= 0).toString());
        Session.dungeonsWriter().flush();
        count(d, t, seconds);
        Inputs.dispatcher().publish(new DryFacts.DungeonDone(System.currentTimeMillis(), d.name, mythicGear(d)));
        StatsFacts.publish(new LootFacts.DungeonResult(
                System.currentTimeMillis(),
                d.name,
                d.baseMult != null ? d.baseMult : 1.0,
                lootMultiplier(d),
                t.transcendence(),
                mythicGear(d),
                d.killScore != null ? d.killScore : 0,
                t.wisdom() + t.transcendence() + t.scrap() + t.gear() + t.other(),
                d.group != null && !d.group.isBlank()));
        if (d.killScore != null && d.killScore > 0 && d.boss != null && !d.boss.isBlank()) {
            List<String> mythics = new ArrayList<>();
            for (Reward reward : d.rewards.values())
                if ("gear".equals(reward.kind) && ItemRules.isMythic(reward.rarity) && reward.count() > 0)
                    mythics.add(reward.name);
            StatsFacts.publish(new LootFacts.BossMythics(System.currentTimeMillis(), d.name, d.boss, mythics));
        }
        Session.chat(summary(d, t, seconds));
    }

    /** Whether a mythic (or red mythic) gear piece is among the rewards: the dungeon's mythic roll came up. */
    private static boolean mythicGear(Dungeon d) {
        for (Reward r : d.rewards.values())
            if ("gear".equals(r.kind) && ItemRules.isMythic(r.rarity) && r.count() > 0) return true;
        return false;
    }

    private static Totals totals(Dungeon d) {
        int wisdom = 0, transc = 0, scrap = 0, gear = 0, other = 0;
        StringBuilder rewards = new StringBuilder("[");
        int i = 0;
        for (Reward r : d.rewards.values()) {
            int n = r.count();
            if (n <= 0) continue;
            switch (r.kind) {
                case "wisdom" -> wisdom += n;
                case "transcendence" -> transc += n;
                case "scrap" -> scrap += n;
                case "gear" -> gear += n;
                default -> other += n;
            }
            if (i++ > 0) rewards.append(',');
            rewards.append(Json.obj()
                    .put("name", r.name)
                    .put("kind", r.kind)
                    .put("count", n)
                    .put("tier", r.tier)
                    .put("rarity", r.rarity));
        }
        return new Totals(
                wisdom, transc, scrap, gear, other, rewards.append(']').toString());
    }

    private static Json row(Dungeon d, Totals t, String why, long seconds, boolean fromServer) {
        StringBuilder mods = new StringBuilder("[");
        for (int k = 0; k < d.modifiers.size(); k++)
            mods.append(k > 0 ? "," : "").append(Json.str(d.modifiers.get(k)));

        Json row = Session.baseRow("dungeon")
                .put("dungeon", d.name)
                .put("run", d.runId)
                .put("boss", d.boss)
                .put("group", d.group)
                .put("players", d.players == null ? 0 : d.players)
                .put("lootMultiplier", lootMultiplier(d))
                .raw("baseLootMultiplier", String.valueOf(d.baseMult))
                .raw("completionLootMultiplier", String.valueOf(d.completionMult))
                .raw("mobHealthScaling", String.valueOf(d.mobScaling))
                .put("completionTimeSec", seconds)
                .put("completionTimeSource", fromServer ? "server" : "measured")
                .raw("killScore", String.valueOf(d.killScore))
                .raw("killRank", String.valueOf(d.killRank))
                .raw("transcendenceChancePct", String.valueOf(d.transcendenceChance))
                .put("transcendenceDropped", t.transcendence() > 0)
                .put("transcendenceOrbs", t.transcendence())
                .put("wisdomDropped", t.wisdom() > 0)
                .put("wisdomOrbs", t.wisdom())
                .put("scrap", t.scrap())
                .put("gear", t.gear())
                .put("otherDrops", t.other())
                .put("rewardGems", d.rewardGems)
                .raw("modifiers", mods.append(']').toString())
                .raw("rewards", t.rewardsJson())
                .put("endReason", why);
        if (!d.scores.isEmpty()) row.raw("scores", DungeonScore.toJson(d.scores));
        if (d.mount != null)
            row.put("mount", d.mount.mount())
                    .put("mountDuplicate", d.mount.duplicate())
                    .put("mountShards", d.mount.shards())
                    .put("mountDungeon", d.mount.dungeon())
                    .put("mountTier", d.mount.tier());
        return row;
    }

    /** The loot multiplier the server announced for our group, else the completion one, else 1. */
    private static double lootMultiplier(Dungeon d) {
        return d.lootMult != null ? d.lootMult : d.completionMult != null ? d.completionMult : 1.0;
    }

    private static void count(Dungeon d, Totals t, long seconds) {
        RunTracker.count(Dungeons.CAT, "completed: " + d.name, 1);
        RunTracker.count(Dungeons.CAT, Dungeons.UCOMPLETED, 1);
        RunTracker.count(DungeonClearSeconds.CAT, d.name, seconds);
        RunTracker.count(DungeonRewards.CAT, DungeonRewards.ORB_OF_WISDOM, t.wisdom());
        RunTracker.count(DungeonRewards.CAT, DungeonRewards.ORB_OF_TRANSCENDENCE, t.transcendence());
        RunTracker.count(DungeonRewards.CAT, DungeonRewards.SCRAP, t.scrap());
        RunTracker.count(DungeonRewards.CAT, DungeonRewards.GEAR, t.gear());
        RunTracker.count(DungeonRewards.CAT, DungeonRewards.OTHER, t.other());
        RunTracker.count(DungeonRewards.CAT, DungeonRewards.GEMS, d.rewardGems);
    }

    /** The line shown in the DRT chat when a dungeon is recorded. */
    private static String summary(Dungeon d, Totals t, long seconds) {
        return "§d⚑ Dungeon §f" + d.name + " §7x" + lootMultiplier(d)
                + " · " + RunTracker.formatDuration(seconds * 1000L)
                + " · §bwisdom " + (t.wisdom() > 0 ? "§a✔" : "§c✘") + " §6transcendence "
                + (t.transcendence() > 0 ? "§a✔" : "§c✘")
                + " §7scrap " + t.scrap() + " · drops " + (t.gear() + t.other())
                + (d.mount != null
                        ? " · §d" + d.mount.mount()
                                + (d.mount.duplicate() ? " §7(+" + d.mount.shards() + " shards)" : "")
                        : "");
    }

    private static boolean containsMe(String group) {
        for (String p : group.split(",")) if (isMe(p.trim())) return true;
        return false;
    }

    private static boolean isMe(String name) {
        Minecraft mc = Minecraft.getInstance();
        String me = mc != null && mc.player != null ? mc.player.getName().getString() : null;
        return me != null && me.equalsIgnoreCase(name);
    }

    private static final class Ev {
        final Json j;

        Ev(String kind) {
            j = Session.baseRow("chat_event").put("kind", kind);
        }

        Ev put(String k, String v) {
            j.put(k, v);
            return this;
        }

        void write() {
            Session.eventsWriter().write(j.toString());
        }
    }

    private static Ev event(String kind) {
        return new Ev(kind);
    }

    private DungeonTracker() {}
}
