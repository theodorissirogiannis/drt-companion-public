package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.combat.KillScan;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.domain.KillCredit;
import com.drtheory.companion.core.domain.RunCounters.Experience;
import com.drtheory.companion.core.domain.RunCounters.HotZoneElitesCounts;
import com.drtheory.companion.core.domain.RunCounters.Kills;
import com.drtheory.companion.core.domain.RunCounters.KillsByMob;
import com.drtheory.companion.core.domain.RunCounters.KillsByTier;
import com.drtheory.companion.core.domain.RunCounters.NearbyDeaths;
import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.dry.DryFacts;
import com.drtheory.companion.core.event.Service;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.feature.capture.drops.api.DropFacts;
import com.drtheory.companion.feature.capture.dungeon.api.DungeonFeature;
import com.drtheory.companion.hud.RecentHits;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.session.HotZoneQuery;
import com.drtheory.companion.platform.session.KillWatch;
import com.drtheory.companion.platform.session.Session;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

/**
 * Logs mob deaths to kills.jsonl and feeds run kill counters.
 *
 * Attribution (attributed=true) — you hit it within killTrackSeconds before it died, by either:
 *   - melee: AttackEntityEvent, or
 *   - crossbow: the mob's hurt timer ROSE this tick (it is decremented within the same tick it is set, so
 *            `hurtTime == maxHurtTime` never matches) while one of YOUR
 *            arrows was within 3 blocks of it in the last 3 ticks. An arrow is yours when
 *            shootingEntity == you OR it first appeared within 4 blocks of you (DR's arrows may not carry
 *            the shooter client-side).
 * Unattributed nearby deaths (≤16 blocks) are still logged — party kills, or hits we missed.
 *
 * Names: DR replaces a mob's name with a health bar ("▌||||▌ [Lv 19]") once it is in combat, so the
 * last non-health-bar name seen for each entity is cached and used in the kill row.
 */
public final class KillTracker implements KillWatch.Sink {

    private static final Pattern DIGITS = Pattern.compile("\\d+");

    private static final Set<String> HOLO_LOGGED = new HashSet<>();
    private static volatile int lastKillTier = 0;

    private static final Service<HotZoneQuery> HOT_ZONE = new Service<>();
    static final KillTracker SINK = new KillTracker();

    /** Most recent logged death, used as acquisition context. */
    private static volatile Json lastKillJson = null;

    private static volatile long lastKillT = 0;

    private KillTracker() {}

    /** What the HUD's mob health frame and nameplate bars ask about the hits: the mob you hit most recently, and whether you hit a given one lately. */
    public static final RecentHits.Source HITS = new RecentHits.Source() {
        @Override
        public Entity lastTarget(long withinMs) {
            return KillWatch.lastTarget(withinMs);
        }

        @Override
        public boolean within(Entity e, long withinMs) {
            return KillWatch.hitWithin(e, withinMs);
        }
    };

    /** Whether capture records what the watch sees: "Track kills" is on. */
    private static boolean tracking() {
        return RunSettings.TRACK_KILLS.get();
    }

    @Override
    public long windowMs() {
        return RunSettings.KILL_TRACK_SECONDS.get() * 1000L;
    }

    @Override
    public void tick() {
        DungeonFeature.lightTick();
    }

    @Override
    public void kill(KillWatch.Kill k, long now) {
        if (tracking()) log(k, now);
    }

    @Override
    public void xpPopup(long xp) {
        if (!tracking()) return;
        // Chat "+ N EXP [a/b]" is the authoritative XP source; popups are kept as a cross-check only.
        RunTracker.count(Experience.CAT, Experience.POPUP_XP, xp);
        RunTracker.count(Experience.CAT, Experience.POPUPS, 1);
    }

    @Override
    public void otherPopup(String text, String raw) {
        if (tracking()) logHologram(text, raw);
    }

    @Override
    public void playerDied() {
        if (tracking()) RunTracker.playerDied("health");
    }

    /**
     * Other popups near you (zone popups like Trollsbane Tavern's): log once for discovery + zone check. Countdown holograms
     * ("Boss Time Remaining: 5mins 4s") respawn every second, so each text shape is logged once.
     */
    private static void logHologram(String holo, String raw) {
        if (ChatEvents.handleZoneText(holo, "hologram") == null
                && RunSettings.LOG_CHAT.get()
                && Session.capturing()
                && HOLO_LOGGED.add(DIGITS.matcher(holo).replaceAll("#"))) {
            Session.chatWriter()
                    .write(Session.withPos(Session.baseRow("chat"))
                            .put("type", "HOLOGRAM")
                            .put("text", holo)
                            .put("raw", raw)
                            .toString());
        }
    }

    private static void log(KillWatch.Kill k, long now) {
        if (!Session.capturing()) return;
        Entity e = k.entity();
        KillScan.Target tg = k.target();
        String outcome = k.outcome();
        String baseName = k.baseName();
        String nameRaw = k.nameRaw();
        String current = k.currentName();
        boolean bold = k.bold();
        int tier = k.tier();
        int level = k.level();
        int others = k.others();
        Identifier type = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        String hotWhy = hotZoneReason(e, baseName, bold, others, tg != null);
        Json j = Session.baseRow("kill", now)
                .put("attributed", tg != null)
                .put("via", tg != null ? tg.via : null)
                .put("outcome", outcome)
                .put("entityId", e.getId())
                .put("uuid", e.getUUID().toString())
                .put("type", type != null ? type.toString() : e.getClass().getSimpleName())
                .put("name", baseName)
                .put("nameKnown", k.nameKnown())
                .put("level", level)
                .put("tier", tier)
                .put("bold", bold)
                .put("raw", nameRaw)
                .put("rawAtDeath", current)
                .put("x", e.getX())
                .put("y", e.getY())
                .put("z", e.getZ())
                .put("cx", (e.getBlockX() >> 4))
                .put("cz", (e.getBlockZ() >> 4))
                .put("distance", Math.sqrt(e.distanceToSqr(Minecraft.getInstance().player)))
                .put("otherPlayersNearby", others);
        if (hotWhy != null) j.put("hotZoneElite", hotWhy);
        if (tg != null)
            j.put("hits", tg.hits).put("msSinceLastHit", now - tg.lastHit).put("fightMs", now - tg.firstHit);
        Session.killsWriter().write(j.toString());

        countForRun(e, tg, baseName, bold, tier, others, now);
        countHotZoneElite(
                baseName,
                bold,
                tg != null || KillCredit.soloInferred(others, e.distanceToSqr(Minecraft.getInstance().player)),
                hotWhy,
                now);
        lastKillT = now;
        lastKillTier = tier;
        lastKillJson = Json.obj()
                .put("t", now)
                .put("name", baseName)
                .put("level", level)
                .put("attributed", tg != null)
                .put("x", e.getX())
                .put("y", e.getY())
                .put("z", e.getZ())
                .put("uuid", e.getUUID().toString());
    }

    /** Installs the map's hot-zone answer; without it no kill counts as a hot-zone elite. */
    public static void hotZone(HotZoneQuery q) {
        HOT_ZONE.install(q);
    }

    /** Tells the dry tally about a kill of yours. */
    private static void announce(String dim, int tier, String baseName, boolean bold, Entity e, long now) {
        Inputs.dispatcher().publish(new DryFacts.Kill(now, dim, tier, baseName, e.getX(), e.getZ()));
        StatsFacts.kill(
                now,
                dim,
                tier,
                baseName,
                e.getX(),
                e.getZ(),
                bold && !baseName.isEmpty(),
                CompanionConfig.namedElites().containsKey(baseName));
    }

    /** Runs count YOUR kills; unattributed nearby deaths are tracked separately. */
    private static void countForRun(
            Entity e, KillScan.Target tg, String baseName, boolean bold, int tier, int others, long now) {
        boolean elite = bold && !baseName.isEmpty();
        String dim = Minecraft.getInstance().level == null
                ? ""
                : Minecraft.getInstance().level.dimension().identifier().toString();
        if (tg != null) {
            announce(dim, tier, baseName, bold, e, now);
            if ("Mystic Realmbinder".equals(baseName))
                StatsFacts.publish(new LootFacts.RealmbinderEncounter(now, tg.firstHit));
            RunTracker.count(Kills.CAT, Kills.TOTAL, 1);
            RunTracker.count(Kills.CAT, Kills.ATTRIBUTED, 1);
            RunTracker.count(KillsByTier.CAT, "T" + tier, 1);
            RunTracker.count(KillsByMob.CAT, baseName.isEmpty() ? "unknown" : baseName, 1);
            if (elite) DropFacts.eliteKill(baseName, "kill_" + (tg.via == null ? "?" : tg.via));
            return;
        }
        RunTracker.count(NearbyDeaths.CAT, "T" + tier, 1);
        // No other player within 32 blocks and close to you: almost certainly your kill.
        if (!KillCredit.soloInferred(others, e.distanceToSqr(Minecraft.getInstance().player))) return;
        RunTracker.count(Kills.CAT, Kills.SOLO_INFERRED, 1);
        announce(dim, tier, baseName, bold, e, now);
        if (elite) DropFacts.eliteKill(baseName, "kill_solo_inferred");
    }

    /**
     * Why this death is a hot-zone elite kill ("promoted" / "region", asked of the {@link HotZoneQuery}), or null. Only your kills (hit by you, or a
     * solo death close to you) can count.
     */
    private static String hotZoneReason(Entity e, String baseName, boolean bold, int others, boolean attributed) {
        if (!bold || baseName.isEmpty() || !"eliteKills".equals(DropFacts.eliteBucket(baseName))) return null;
        if (!KillCredit.creditsArea(attributed, others, e.distanceToSqr(Minecraft.getInstance().player))) return null;
        HotZoneQuery q = HOT_ZONE.get();
        return q == null
                ? null
                : q.eliteReason(
                        e.getUUID().toString(), baseName, e.getX(), e.getY(), e.getZ(), System.currentTimeMillis());
    }

    /** Counts the kill under the run's hot-zone counters (and the shards of its line when that arrived first) and records it for the shard matcher. */
    private static void countHotZoneElite(String baseName, boolean bold, boolean mine, String hotWhy, long now) {
        if (!bold || baseName.isEmpty() || !mine) return;
        long late = DropFacts.hotKillLate(baseName, hotWhy != null, now);
        if (hotWhy == null) return;
        RunTracker.count(HotZoneElitesCounts.CAT, HotZoneElitesCounts.KILLS, 1);
        if (late > 0) RunTracker.count(HotZoneElitesCounts.CAT, HotZoneElitesCounts.SHARDS, late);
    }

    /** Tier of the kill in the last 3 s (for XP attribution), else 0. */
    public static int recentKillTier() {
        return System.currentTimeMillis() - lastKillT < 3000L ? lastKillTier : 0;
    }

    /** Context for an acquisition: the latest death if it happened within the last 15 s. */
    public static String recentKillJson() {
        Json k = lastKillJson;
        if (k == null || System.currentTimeMillis() - lastKillT > 15000L) return "null";
        return Json.obj()
                .put("msAgo", System.currentTimeMillis() - lastKillT)
                .put("kill", k)
                .toString();
    }
}
