package com.drtheory.companion.feature.run;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.DungeonTiers;
import com.drtheory.companion.core.domain.RunCounters.Experience;
import com.drtheory.companion.core.domain.RunCounters.HotZoneElitesCounts;
import com.drtheory.companion.core.domain.RunCounters.Kills;
import com.drtheory.companion.core.domain.RunCounters.KillsByMob;
import com.drtheory.companion.core.domain.RunCounters.KillsByTier;
import com.drtheory.companion.core.domain.RunCounters.NearbyDeaths;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.io.Json;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.feature.hud.RecentHits;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.obs.HotPromotions;
import com.drtheory.companion.feature.map.obs.HotZoneElites;
import com.drtheory.companion.feature.map.obs.KillCredit;
import com.drtheory.companion.feature.map.obs.LiveEntities;
import com.drtheory.companion.feature.map.obs.SpawnObserver;
import com.drtheory.companion.feature.map.obs.VaultKeyObserver;
import com.drtheory.companion.feature.run.parse.Text;
import com.drtheory.companion.platform.input.EntitySnapshot;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.platform.text.Legacy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;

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
public final class KillTracker {

    private static final Pattern DIGITS = Pattern.compile("\\d+");

    private static final Set<String> HOLO_LOGGED = new HashSet<>();
    private static volatile int lastKillTier = 0;

    private static final KillScan.State STATE = new KillScan.State();

    /** Most recent logged death, used as acquisition context. */
    private static volatile Json lastKillJson = null;

    private static volatile long lastKillT = 0;

    /** Fabric AttackEntityCallback (client side). */
    public static void onAttack(Player player, Entity target) {
        Minecraft mc = Minecraft.getInstance();
        if (!Settings.TRACK_KILLS.get() || player != mc.player || target == null) return;
        // Armor stands are holograms (capture 5: hitting "0 XP" popups logged 6 fake kills).
        if (target instanceof ArmorStand || !(target instanceof LivingEntity)) return;
        STATE.hit(target, target.getId(), "melee", System.currentTimeMillis());
    }

    /** What the HUD's mob health frame and nameplate bars ask about the hits: the mob you hit most recently, and whether you hit a given one lately. */
    public static final RecentHits.Source HITS = new RecentHits.Source() {
        @Override
        public Entity lastTarget(long withinMs) {
            return (Entity) STATE.lastHitTarget(withinMs, System.currentTimeMillis());
        }

        @Override
        public boolean within(Entity e, long withinMs) {
            return STATE.hitWithin(e, e == null ? 0 : e.getId(), withinMs, System.currentTimeMillis());
        }
    };

    public static void tick(Minecraft mc) {
        if (!Settings.TRACK_KILLS.get()) return;
        if (mc.level == null || mc.player == null) {
            STATE.clearWorld();
            return;
        }
        long now = System.currentTimeMillis();
        List<KillScan.Ent> ents = new ArrayList<>();
        for (Entity en : EntitySnapshot.of(mc)) ents.add(view(en, mc.player));
        boolean dead = mc.player.getHealth() <= 0.0F || mc.player.isRemoved();
        List<KillScan.Action> actions = KillScan.step(
                STATE, ents, now, Settings.KILL_TRACK_SECONDS.get() * 1000L, dead, t -> ((Entity) t).isRemoved());
        for (KillScan.Action a : actions) apply(a, now);
    }

    /** The scan's view of one entity. */
    private static KillScan.Ent view(Entity e, LocalPlayer me) {
        KillScan.Kind kind = e instanceof AbstractArrow
                ? KillScan.Kind.ARROW
                : e instanceof ArmorStand
                        ? KillScan.Kind.ARMOR_STAND
                        : e instanceof LivingEntity && e != me && !(e instanceof Player)
                                ? KillScan.Kind.MOB
                                : KillScan.Kind.OTHER;
        LivingEntity l = e instanceof LivingEntity le ? le : null;
        return new KillScan.Ent(
                e,
                e.getId(),
                kind,
                e.getX(),
                e.getY(),
                e.getZ(),
                e.getBbHeight(),
                e instanceof AbstractArrow a && a.getOwner() == me,
                kind == KillScan.Kind.ARROW ? e.distanceToSqr(me.getX(), me.getY() + me.getEyeHeight(), me.getZ()) : 0,
                e.distanceToSqr(me),
                l == null ? 0 : l.hurtTime,
                l != null && (l.getHealth() <= 0.0F || l.deathTime > 0),
                e.hasCustomName(),
                e.tickCount,
                () -> Legacy.of(e.getCustomName()));
    }

    private static void apply(KillScan.Action a, long now) {
        switch (a) {
            case KillScan.Death d -> log((Entity) d.ref(), d.target(), d.outcome(), now);
            case KillScan.XpPopup p -> {
                // Chat "+ N EXP [a/b]" is the authoritative XP source; popups are kept as a cross-check only.
                RunTracker.count(Experience.CAT, Experience.POPUP_XP, p.xp());
                RunTracker.count(Experience.CAT, Experience.POPUPS, 1);
            }
            case KillScan.OtherPopup p -> logHologram(p.text(), p.raw());
            case KillScan.PlayerDied p -> RunTracker.playerDied("health");
        }
    }

    /**
     * Other popups near you (zone popups like Trollsbane Tavern's): log once for discovery + zone check. Countdown holograms
     * ("Boss Time Remaining: 5mins 4s") respawn every second, so each text shape is logged once.
     */
    private static void logHologram(String holo, String raw) {
        if (ChatEvents.handleZoneText(holo, "hologram") == null
                && Settings.LOG_CHAT.get()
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

    private static void log(Entity e, KillScan.Target tg, String outcome, long now) {
        if (!Session.capturing()) return;
        Identifier type = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        String current = e.hasCustomName() ? Legacy.of(e.getCustomName()) : Legacy.of(e.getName());
        String known = STATE.names.get(e.getId());
        String nameRaw = known != null ? known : current;
        String name = Strip.strip(nameRaw);
        String baseName =
                name == null ? "" : Text.stripGlyphs(Text.withoutLevelTag(name)).trim();
        int level = level(current, known);
        boolean bold = Text.hasBold(nameRaw);
        int tier = killTier(level, nameRaw);
        int others = otherPlayersWithin(e, 32);
        String hotWhy = hotZoneReason(e, baseName, bold, others, tg != null);
        Json j = Session.baseRow("kill")
                .put("attributed", tg != null)
                .put("via", tg != null ? tg.via : null)
                .put("outcome", outcome)
                .put("entityId", e.getId())
                .put("uuid", e.getUUID().toString())
                .put("type", type != null ? type.toString() : e.getClass().getSimpleName())
                .put("name", baseName)
                .put("nameKnown", known != null)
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

        countForRun(e, tg, baseName, bold, tier, others);
        countHotZoneElite(
                baseName,
                bold,
                tg != null || KillCredit.soloInferred(others, e.distanceToSqr(Minecraft.getInstance().player)),
                hotWhy,
                now);
        // The spawn area counts the kill too when it was a solo death (a skill's kill is no melee / arrow hit): its
        // Kills stayed 0 otherwise.
        if (KillCredit.creditsArea(tg != null, others, e.distanceToSqr(Minecraft.getInstance().player)))
            SpawnObserver.onKill(e.getUUID().toString(), e.getX(), e.getY(), e.getZ());
        if (KillCredit.creditsArea(tg != null, others, e.distanceToSqr(Minecraft.getInstance().player)))
            VaultKeyObserver.onKill(e.getUUID().toString(), baseName, tier, bold, e.getX(), e.getY(), e.getZ(), others);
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

    /** Runs count YOUR kills; unattributed nearby deaths are tracked separately. */
    private static void countForRun(Entity e, KillScan.Target tg, String baseName, boolean bold, int tier, int others) {
        boolean elite = bold && !baseName.isEmpty();
        String dim = Minecraft.getInstance().level == null
                ? ""
                : Minecraft.getInstance().level.dimension().identifier().toString();
        if (tg != null) {
            DryLive.onKill(dim, tier, baseName, e.getX(), e.getZ());
            RunTracker.count(Kills.CAT, Kills.TOTAL, 1);
            RunTracker.count(Kills.CAT, Kills.ATTRIBUTED, 1);
            RunTracker.count(KillsByTier.CAT, "T" + tier, 1);
            RunTracker.count(KillsByMob.CAT, baseName.isEmpty() ? "unknown" : baseName, 1);
            if (elite) DropEffects.eliteKill(baseName, "kill_" + (tg.via == null ? "?" : tg.via));
            return;
        }
        RunTracker.count(NearbyDeaths.CAT, "T" + tier, 1);
        // No other player within 32 blocks and close to you: almost certainly your kill.
        if (!KillCredit.soloInferred(others, e.distanceToSqr(Minecraft.getInstance().player))) return;
        RunTracker.count(Kills.CAT, Kills.SOLO_INFERRED, 1);
        DryLive.onKill(dim, tier, baseName, e.getX(), e.getZ());
        if (elite) DropEffects.eliteKill(baseName, "kill_solo_inferred");
    }

    /**
     * Why this death is a hot-zone elite kill ("promoted" / "region", see {@link HotZoneElites}), or null. Only your kills (hit by you, or a
     * solo death close to you) can count.
     */
    private static String hotZoneReason(Entity e, String baseName, boolean bold, int others, boolean attributed) {
        if (!bold || baseName.isEmpty() || !"eliteKills".equals(DropEffects.eliteBucket(baseName))) return null;
        Minecraft mc = Minecraft.getInstance();
        if (!KillCredit.creditsArea(attributed, others, e.distanceToSqr(mc.player))) return null;
        boolean promoted = HotPromotions.SHARED.isPromoted(e.getUUID().toString());
        boolean region = !promoted && LiveEntities.hotHere(mc, System.currentTimeMillis());
        boolean fixed = region
                && HotZoneElites.atFixedArea(
                        SpawnObserver.areas(MapModule.spawnWorld()), baseName, e.getX(), e.getY(), e.getZ());
        return HotZoneElites.reason(true, promoted, region, fixed);
    }

    /** Counts the kill under the run's hot-zone counters (and the shards of its line when that arrived first) and records it for the shard matcher. */
    private static void countHotZoneElite(String baseName, boolean bold, boolean mine, String hotWhy, long now) {
        if (!bold || baseName.isEmpty() || !mine) return;
        long late = HotKillShards.SHARED.onKill(baseName, hotWhy != null, now);
        if (hotWhy == null) return;
        RunTracker.count(HotZoneElitesCounts.CAT, HotZoneElitesCounts.KILLS, 1);
        if (late > 0) RunTracker.count(HotZoneElitesCounts.CAT, HotZoneElitesCounts.SHARDS, late);
    }

    private static int otherPlayersWithin(Entity e, double r) {
        Minecraft mc = Minecraft.getInstance();
        int n = 0;
        for (Entity p : mc.level.players()) {
            if (p != mc.player && p.distanceToSqr(e) <= r * r) n++;
        }
        return n;
    }

    private static int level(String a, String b) {
        for (String s : new String[] {a, b}) {
            if (s == null) continue;
            OptionalInt lv = Text.levelTag(Strip.strip(s));
            if (lv.isPresent()) return lv.getAsInt();
        }
        return 0;
    }

    /**
     * The tier a kill counts under: the plate's level, else the name colour (white / green / aqua / purple / yellow), else the dungeon's tier
     * while in a dungeon (dungeon plates carry no level), else 0.
     */
    static int killTier(int level, String nameRaw) {
        int colour = 0;
        if (nameRaw != null) {
            for (int i = 0; i + 1 < nameRaw.length(); i++) {
                if (nameRaw.charAt(i) == '\u00a7' && "0123456789abcdefABCDEF".indexOf(nameRaw.charAt(i + 1)) >= 0) {
                    colour = Tier.fromColourCode(nameRaw.charAt(i + 1)).number();
                    break;
                }
            }
        }
        return DungeonTiers.killTier(Tier.fromLevel(level).number(), colour, DungeonTracker.activeTier());
    }

    /** Tier of the kill in the last 3 s (for XP attribution), else 0. */
    static int recentKillTier() {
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
