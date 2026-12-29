package com.drtheory.companion.feature.capture.conquest;

import com.drtheory.companion.core.chat.parse.Rule;
import com.drtheory.companion.core.chat.parse.WorldRules;
import com.drtheory.companion.core.config.GameState;
import com.drtheory.companion.core.domain.RiftTitan;
import com.drtheory.companion.core.domain.RunCounters.AltarItemsLost;
import com.drtheory.companion.core.domain.RunCounters.AltarRewards;
import com.drtheory.companion.core.domain.RunCounters.Altars;
import com.drtheory.companion.core.domain.RunCounters.GatewayRewards;
import com.drtheory.companion.core.domain.RunCounters.GatewayScores;
import com.drtheory.companion.core.domain.RunCounters.Gateways;
import com.drtheory.companion.core.domain.RunCounters.RiftTitanRewards;
import com.drtheory.companion.core.domain.RunCounters.RiftTitans;
import com.drtheory.companion.core.domain.RunCounters.RiftTitansByGrade;
import com.drtheory.companion.core.domain.RunCounters.RiftTitansByTier;
import com.drtheory.companion.core.domain.RunCounters.Rifts;
import com.drtheory.companion.core.domain.Shard;
import com.drtheory.companion.core.domain.event.WorldEvent;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.capture.RunTracker;
import com.drtheory.companion.feature.capture.StatsFacts;
import com.drtheory.companion.platform.input.ChatLine;
import com.drtheory.companion.platform.item.ItemRecord;
import com.drtheory.companion.platform.session.PlayerState;
import com.drtheory.companion.platform.session.Session;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

/**
 * Rifts, Infernal Gateways and altars (wording from the 1.12 + 26.3 instance logs):
 *
 *   A level 7 Lesser Rift Tear near Stonehenge is active for 25m.        (also "has appeared near X.")
 *   Rift Tear - you joined!                                               (gateways: "<…> - you joined!")
 *   >> A T1 Rift Titan has been slain by an adventurer!                   (rift cleared — broadcast)
 *   The level 7 Lesser Rift Tear near Stonehenge has closed.
 *   An Infernal Gateway has been summoned!
 *
 * A rift / gateway you joined counts as COMPLETED when its boss broadcast arrives or it closes well before its timer;
 * closing at the timer = EXPIRED. Altars: you place items on an end portal frame (UseBlockCallback records what you
 * held), then "The ritual was a success! You have received: SHOW" (hover = reward) / "The ritual has failed! Your
 * items have been destroyed." / "Cancelled ritual." / "You need N more T# portal shards to complete this ritual."
 */
public final class WorldEvents {

    private static final class Ev {
        final String kind, grade, near;
        final int level;
        final long seen;
        long expiresAt;
        boolean joined, done, exact;
        String joinedRun;

        Ev(String kind, String grade, String near, int level, long seen) {
            this.kind = kind;
            this.grade = grade;
            this.near = near;
            this.level = level;
            this.seen = seen;
        }

        String bucket() {
            return kind.startsWith("Rift") ? Rifts.CAT : Gateways.CAT;
        }

        String label() {
            return grade + " L" + level + " (" + near + ")";
        }
    }

    private static final Map<String, Ev> ACTIVE_EVENTS = new LinkedHashMap<>();

    /**
     * When the open rift / gateway of `kind` ("Infernal Gateway") ends — the one you joined, else the newest — from DR's
     * "… is active for 14m." broadcast (minute precision), or 15 min after "has appeared" until the first broadcast.
     * {end ms, 1 if from a broadcast}, or null. DR's objectives panel shows no gateway timer (2026-11), PanelsHud adds this.
     */
    public static long[] expiry(String kind) {
        Ev best = null;
        for (Ev e : ACTIVE_EVENTS.values()) {
            if (e.done || !e.kind.equals(kind)) continue;
            if (best == null || (e.joined && !best.joined) || (e.joined == best.joined && e.seen > best.seen)) best = e;
        }
        if (best == null) return null;
        long end = best.expiresAt > 0 ? best.expiresAt : best.seen + 15 * 60000L;
        return end > System.currentTimeMillis() - 5000L ? new long[] {end, best.exact ? 1 : 0} : null;
    }

    private static final List<ItemRecord> OFFERED = new ArrayList<>();
    private static long lastAltarClick = 0;
    private static BlockPos altarPos = null;
    /** Particle type → count around the altar while a ritual is running (does success/failure show beforehand?). */
    private static final Map<String, Long> ALTAR_PARTICLES = new LinkedHashMap<>();

    /**
     * On disconnect: a ritual at an altar of the world that was left is over (the offered items, the particle counts
     * and the altar's position). Events and the run stay: the run continues in the next session.
     */
    public static void resetAltar() {
        OFFERED.clear();
        ALTAR_PARTICLES.clear();
        altarPos = null;
        lastAltarClick = 0;
        stoneTier = 0;
        stoneAt = 0;
    }

    /** What the world rules may ask about the tracker. */
    private static final WorldRules.State STATE = WorldEvents::titanRewardsDue;

    private static boolean titanRewardsDue(long now) {
        return titanConfirmed && now - titanDefeatedAt < 10000L;
    }

    /**
     * Runs the line through {@link WorldRules#ALL}: the first rule that applies yields an event, which is applied
     * here. Returns true when the line was consumed.
     */
    public static boolean onLine(ChatLine line) {
        WorldRules.Line wl = new WorldRules.Line(line.clean().trim(), System.currentTimeMillis(), STATE);
        for (Rule<WorldRules.Line> rule : WorldRules.ALL) {
            Matcher m = rule.match(wl);
            if (m == null) continue;
            rule.translate(m, wl).ifPresent(e -> apply((WorldEvent) e, wl.now(), line));
            if (rule.disposition() != Rule.Disposition.CONTINUE) return rule.disposition() == Rule.Disposition.CONSUME;
        }
        return false;
    }

    private static void apply(WorldEvent event, long now, ChatLine line) {
        switch (event) {
            case WorldEvent.RiftSighted e -> sighted(e, now, line);
            case WorldEvent.Joined e -> joined(e.rift());
            case WorldEvent.TitanNamed e -> {
                titanGrade = e.grade();
                titanNameAt = now;
            }
            case WorldEvent.TitanDefeated e -> {
                // Not counted yet: only once the "Group: ..." line shows your name (completions are broadcast):
                // titanGroup().
                titanDefeatedAt = now;
                titanConfirmed = false;
                titanFinalized = false;
                titanTier = now - stoneAt < 900000L ? stoneTier : 0;
            }
            case WorldEvent.TitanSlain e -> {
                // Right after "Titan Defeated!": the tier of that titan. Anyone else's titan is not a rift-tear
                // completion.
                if (titanTier == 0 && now - titanDefeatedAt < 5000L) titanTier = e.tier();
                if (titanConfirmed && !titanFinalized) finishTitan(now);
            }
            case WorldEvent.TitanRewards e -> titanRewards(line.items());
            case WorldEvent.GatewayScore e -> gatewayScore(e.scores(), line.items());
            case WorldEvent.RiftClosed e -> closed(e, now);
            case WorldEvent.GatewaySummoned e -> RunTracker.count(Gateways.CAT, Gateways.SUMMONED, 1);
            case WorldEvent.RitualSucceeded e -> {
                List<ItemRecord> rewards = line.items();
                if (rewards.isEmpty() && line.hoverItem() != null) rewards = List.of(line.hoverItem());
                RunTracker.count(Altars.CAT, Altars.SUCCESS, 1);
                if (rewards.isEmpty()) RunTracker.count(AltarRewards.CAT, "?", 1);
                for (ItemRecord reward : rewards)
                    RunTracker.count(AltarRewards.CAT, reward.cleanName(), Math.max(1, reward.count));
                altar("success", rewards);
            }
            case WorldEvent.RitualFailed e -> {
                RunTracker.count(Altars.CAT, Altars.FAILED, 1);
                for (ItemRecord r : OFFERED) RunTracker.count(AltarItemsLost.CAT, r.cleanName(), Math.max(1, r.count));
                altar("failed", List.of());
            }
            case WorldEvent.RitualCancelled e -> {
                RunTracker.count(Altars.CAT, Altars.CANCELLED, 1);
                altar("cancelled", List.of());
            }
            case WorldEvent.RitualNeedsShards e ->
                Session.eventsWriter()
                        .write(Session.baseRow("chat_event")
                                .put("kind", "altar_needs_shards")
                                .put("shards", e.shards())
                                .put("tier", e.tier())
                                .toString());
        }
    }

    private static void sighted(WorldEvent.RiftSighted e, long now, ChatLine line) {
        if (line.clean().contains(" has appeared near "))
            StatsFacts.publish(new LootFacts.PortalAppeared(now, e.kind()));
        String key = e.kind() + "|" + e.near();
        Ev ev = ACTIVE_EVENTS.get(key);
        if (ev == null || ev.done) ACTIVE_EVENTS.put(key, ev = new Ev(e.kind(), e.grade(), e.near(), e.level(), now));
        // Minute-rounded broadcast: only re-sync when it disagrees by more than a minute.
        if (e.minutes() > 0 && Math.abs(ev.expiresAt - (now + e.minutes() * 60000L)) > 60000L) {
            ev.expiresAt = now + e.minutes() * 60000L;
            ev.exact = true;
        }
    }

    private static void joined(boolean rift) {
        Ev e = latest(rift ? "Rift Tear" : "Infernal Gateway");
        if (e != null && !e.joined) {
            e.joined = true;
            e.joinedRun = RunTracker.id();
            RunTracker.count(e.bucket(), "joined", 1);
            remember(e);
            emit(e, "joined");
        }
    }

    private static void titanRewards(List<ItemRecord> items) {
        if (titanConfirmed && !titanFinalized) finishTitan(System.currentTimeMillis());
        StringBuilder names = new StringBuilder("[");
        for (ItemRecord r : items) {
            RunTracker.count(RiftTitanRewards.CAT, r.cleanName(), Math.max(1, r.count));
            String rarity = RiftTitan.rewardRarity(
                    r.drType,
                    r.cleanName(),
                    r.effectiveRarity(),
                    r.lore.stream().map(Strip::strip).toList());
            if (rarity != null)
                for (int i = 0; i < Math.min(64, Math.max(1, r.count)); i++)
                    StatsFacts.publish(
                            new LootFacts.TitanReward(System.currentTimeMillis(), titanTier, titanGrade, rarity));
            names.append(names.length() > 1 ? "," : "").append(r.toJson());
        }
        Session.eventsWriter()
                .write(Session.baseRow("rift_titan")
                        .put("grade", titanGrade)
                        .put("tier", titanTier)
                        .raw("rewards", names.append(']').toString())
                        .toString());
    }

    private static void closed(WorldEvent.RiftClosed c, long now) {
        String key = c.kind() + "|" + c.near();
        Ev e = ACTIVE_EVENTS.get(key);
        // After a reconnect / restart the "you joined" flag lives in the config (user's level 1 rift showed 0/1).
        if (e == null && rememberedJoin(c.kind(), c.near())) {
            e = new Ev(c.kind(), c.grade(), c.near(), c.level(), now);
            e.joined = true;
        } else if (e != null && !e.joined && rememberedJoin(e.kind, e.near)) e.joined = true;
        forget(c.kind(), c.near());
        if (e != null && e.joined && !e.done) {
            boolean early = e.expiresAt > 0 && e.expiresAt - now > 30000L;
            if (early) complete(e, "closed_early");
            else {
                e.done = true;
                RunTracker.count(e.bucket(), "expired", 1);
                emit(e, "expired");
            }
        }
        if (e != null) lastClosed = e;
        if (e != null && e.joined && "Infernal Gateway".equals(e.kind)) gatewayEndAt = now;
        ACTIVE_EVENTS.remove(key);
    }

    // ---- rift titan / gateway state
    private static String titanGrade = "?";
    private static long titanNameAt = 0, titanDefeatedAt = 0;
    private static int titanTier = 0, stoneTier = 0;
    private static long stoneAt = 0;

    private static boolean titanConfirmed, titanFinalized;

    /**
     * The "Group: …" line after a titan kill (DungeonTracker hands it over). Only a group with your name in it — alive
     * or struck through because you died — makes it your titan; otherwise it was someone else's broadcast.
     */
    public static void titanGroup(boolean mine) {
        long now = System.currentTimeMillis();
        if (now - titanDefeatedAt > 5000L || titanConfirmed) return;
        if (!mine) {
            titanDefeatedAt = 0;
            return;
        }
        titanConfirmed = true;
        if (titanTier > 0) finishTitan(now);
    }

    private static void finishTitan(long now) {
        if (titanFinalized) return;
        titanFinalized = true;
        stoneTier = 0;
        stoneAt = 0;
        String grade = now - titanNameAt < 8000L ? titanGrade : "?";
        titanGrade = grade;
        StatsFacts.publish(new LootFacts.TitanKilled(now, titanTier > 0 ? "T" + titanTier + " " + grade : grade));
        RunTracker.count(RiftTitans.CAT, RiftTitans.DEFEATED, 1);
        RunTracker.count(RiftTitansByGrade.CAT, grade, 1);
        if (titanTier > 0) RunTracker.count(RiftTitansByTier.CAT, "T" + titanTier, 1);
        Session.eventsWriter()
                .write(Session.baseRow("chat_event")
                        .put("kind", "rift_titan_defeated")
                        .put("grade", grade)
                        .put("tier", titanTier)
                        .toString());
    }

    /** When a gateway you were in ended (score message / close): its reward items arrive server-side right after. */
    private static long gatewayEndAt = 0;

    /** True for 15 s after a joined gateway ended — server-given items then are the gateway's end drops. */
    public static boolean gatewayRewardWindow() {
        return System.currentTimeMillis() - gatewayEndAt < 15000L;
    }

    /** Rift tear boss ("28 portal shards fall from Rift Lurker."): the rift you joined is completed. */
    public static void riftBossKilled(String mob) {
        if (!mob.startsWith("Rift ") || mob.contains("Titan")) return;
        Ev e = latestJoined("Rift Tear");
        if (e != null) complete(e, "boss " + mob);
    }

    /** The gateway score message: your score + reward on the gateway you joined. */
    private static void gatewayScore(List<WorldEvent.PlayerScore> scores, List<ItemRecord> items) {
        gatewayEndAt = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        String me = mc != null && mc.player != null ? mc.player.getName().getString() : null;
        long score = -1;
        for (WorldEvent.PlayerScore p : scores)
            if (p.player().equals(me)) score = Long.parseLong(p.score().replace(",", ""));
        int players = scores.size();
        Ev e = latestJoined("Infernal Gateway");
        if (e == null) e = latestAny("Infernal Gateway");
        String label = e != null ? e.label() : "?";
        if (score >= 0) {
            RunTracker.count(GatewayScores.CAT, label, score);
            RunTracker.count(Gateways.CAT, Gateways.SCORE_TOTAL, score);
        }
        StringBuilder rewards = new StringBuilder("[");
        for (ItemRecord r : items) {
            RunTracker.count(GatewayRewards.CAT, r.cleanName(), Math.max(1, r.count));
            rewards.append(rewards.length() > 1 ? "," : "").append(r.toJson());
        }
        Session.eventsWriter()
                .write(Session.baseRow("gateway_result")
                        .put("gateway", label)
                        .put("score", score)
                        .put("players", players)
                        .raw("rewards", rewards.append(']').toString())
                        .toString());
    }

    /** Newest event of a kind, done or not (the score can arrive right after the gateway closed). */
    private static Ev latestAny(String kind) {
        Ev best = lastClosed != null && lastClosed.kind.equals(kind) ? lastClosed : null;
        for (Ev e : ACTIVE_EVENTS.values()) if (e.kind.equals(kind) && (best == null || e.seen > best.seen)) best = e;
        return best;
    }

    private static Ev lastClosed;

    // ---- joined rifts / gateways survive a reconnect or a game restart (state/joined-events.json)
    private static void remember(Ev e) {
        GameState.joinedEvents().setString(e.kind + "|" + e.near, String.valueOf(System.currentTimeMillis()));
    }

    private static boolean rememberedJoin(String kind, String near) {
        String v = GameState.joinedEvents().getString(kind + "|" + near, "");
        try {
            return !v.isEmpty() && System.currentTimeMillis() - Long.parseLong(v) < 90 * 60000L;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private static void forget(String kind, String near) {
        if (!GameState.joinedEvents().getString(kind + "|" + near, "").isEmpty())
            GameState.joinedEvents().setString(kind + "|" + near, "");
    }

    /**
     * Fabric UseBlockCallback on an END_PORTAL_FRAME: only marks the altar's position (particles are counted around
     * it). What is offered comes from the inventory (itemLeft) — the held item is not reliable (the off-hand click
     * fires too, which recorded the shield instead of the tablets).
     */
    public static void altarClick(BlockPos pos) {
        altarPos = pos.immutable();
        lastAltarClick = System.currentTimeMillis();
    }

    /**
     * An item left the inventory with no menu open (InventoryWatcher: a dupe item gone or a stack shrinking). Next to
     * an end portal frame that is an altar offering; the first one after a finished / stale ritual starts a new one.
     */
    public static void itemLeft(Minecraft mc, ItemRecord r, int count) {
        if (r == null) return;
        if ("RIFT_STONE".equals(r.drType) && r.tier >= 1 && r.tier <= 5) {
            stoneTier = r.tier;
            stoneAt = System.currentTimeMillis();
        }
        if (mc.player == null || mc.level == null) return;
        BlockPos frame = nearbyFrame(mc);
        if (frame == null) return;
        long now = System.currentTimeMillis();
        if (now - lastAltarClick > 120000L) {
            OFFERED.clear();
            ALTAR_PARTICLES.clear();
        } // a new ritual
        if (OFFERED.isEmpty()) RunTracker.count(Altars.CAT, Altars.STARTED, 1);
        altarPos = frame;
        lastAltarClick = now;
        for (int i = 0; i < Math.max(1, count); i++) OFFERED.add(r);
    }

    /** Closest END_PORTAL_FRAME within 6 blocks of the player, or null. */
    private static BlockPos nearbyFrame(Minecraft mc) {
        BlockPos c = mc.player.blockPosition(), best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-6, -3, -6), c.offset(6, 3, 6))) {
            if (mc.level.getBlockState(p).getBlock() != Blocks.END_PORTAL_FRAME) continue;
            double d = p.distSqr(c);
            if (d < bestD) {
                bestD = d;
                best = p.immutable();
            }
        }
        return best;
    }

    /** From the particle packet hook: count effects within 8 blocks of the altar during a ritual. */
    public static void onParticle(String type, double x, double y, double z, int count) {
        if (altarPos == null || System.currentTimeMillis() - lastAltarClick > 120000L) return;
        double dx = x - altarPos.getX() - 0.5, dy = y - altarPos.getY(), dz = z - altarPos.getZ() - 0.5;
        if (dx * dx + dy * dy + dz * dz > 64) return;
        Long c = ALTAR_PARTICLES.get(type);
        ALTAR_PARTICLES.put(type, (c == null ? 0 : c) + Math.max(1, count));
    }

    private static LootFacts.AltarItem altarItem(ItemRecord item, int count) {
        return new LootFacts.AltarItem(
                item.cleanName(),
                count,
                item.tier,
                item.effectiveRarity(),
                item.drType,
                com.drtheory.companion.platform.item.ItemSnbt.encode(item.icon),
                item.itemId,
                item.lore);
    }

    private static String altarReward(ItemRecord item) {
        return item.toJson()
                .put("stack", com.drtheory.companion.platform.item.ItemSnbt.encode(item.icon))
                .toString();
    }

    private static void altar(String outcome, List<ItemRecord> rewards) {
        long now = System.currentTimeMillis();
        ItemRecord reward = rewards.isEmpty() ? null : rewards.getFirst();
        StatsFacts.publish(new LootFacts.AltarResult(now, reward != null ? reward.cleanName() : outcome));
        StatsFacts.publish(new LootFacts.AltarRitual(
                now,
                outcome,
                OFFERED.stream().map(item -> altarItem(item, 1)).toList(),
                rewards.stream()
                        .map(item -> altarItem(item, Math.max(1, item.count)))
                        .toList(),
                PlayerState.shardKind() == Shard.Kind.TEST));
        StringBuilder offered = new StringBuilder("[");
        for (int i = 0; i < OFFERED.size(); i++) {
            ItemRecord r = OFFERED.get(i);
            offered.append(i > 0 ? "," : "")
                    .append(Json.obj()
                            .put("name", r.cleanName())
                            .put("count", 1)
                            .put("tier", r.tier)
                            .put("rarity", r.effectiveRarity())
                            .put("type", r.drType)
                            .put("id", r.itemId)
                            .putStrings("lore", r.lore)
                            .put("stack", com.drtheory.companion.platform.item.ItemSnbt.encode(r.icon)));
        }
        Json j = Session.baseRow("altar", now)
                .put("outcome", outcome)
                .raw("offered", offered.append(']').toString());
        if (reward != null) j.raw("reward", altarReward(reward));
        if (rewards.size() > 1)
            j.raw(
                    "rewards",
                    rewards.stream()
                            .map(WorldEvents::altarReward)
                            .collect(java.util.stream.Collectors.joining(",", "[", "]")));
        Json parts = Json.obj();
        for (Map.Entry<String, Long> e : ALTAR_PARTICLES.entrySet()) parts.put(e.getKey(), e.getValue());
        j.raw("particles", parts.toString());
        if (altarPos != null)
            j.put("x", altarPos.getX()).put("y", altarPos.getY()).put("z", altarPos.getZ());
        ALTAR_PARTICLES.clear();
        Session.eventsWriter().write(j.toString());
        OFFERED.clear();
    }

    private static void complete(Ev e, String via) {
        if (e.done) return;
        e.done = true;
        // Joined in an earlier run (new run / relog in between): count the join here too, so this run reads 1/1.
        String run = RunTracker.id();
        if (run != null && !run.equals(e.joinedRun)) RunTracker.count(e.bucket(), "joined", 1);
        RunTracker.count(e.bucket(), "completed", 1);
        RunTracker.count(e.bucket() + "Cleared", e.label(), 1);
        emit(e, "completed:" + via);
    }

    private static Ev latest(String kind) {
        Ev best = null;
        for (Ev e : ACTIVE_EVENTS.values())
            if (e.kind.equals(kind) && !e.done && (best == null || e.seen > best.seen)) best = e;
        return best;
    }

    private static Ev latestJoined(String kind) {
        Ev best = null;
        for (Ev e : ACTIVE_EVENTS.values())
            if (e.kind.equals(kind) && e.joined && !e.done && (best == null || e.seen > best.seen)) best = e;
        return best;
    }

    private static void emit(Ev e, String what) {
        Session.eventsWriter()
                .write(Session.baseRow("chat_event")
                        .put("kind", e.bucket().replace("s", "") + "_" + what.split(":")[0])
                        .put("detail", what)
                        .put("grade", e.grade)
                        .put("level", e.level)
                        .put("near", e.near)
                        .toString());
    }

    /** Forget events that expired long ago (called from the tick). */
    public static void tick() {
        long now = System.currentTimeMillis();
        if (titanConfirmed && !titanFinalized && now - titanDefeatedAt >= 5000L) finishTitan(now);
        Iterator<Ev> it = ACTIVE_EVENTS.values().iterator();
        while (it.hasNext()) {
            Ev e = it.next();
            if (now - e.seen > 3 * 3600000L) it.remove();
        }
    }

    private WorldEvents() {}
}
