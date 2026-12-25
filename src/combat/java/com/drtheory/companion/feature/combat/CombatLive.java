package com.drtheory.companion.feature.combat;

import com.drtheory.companion.core.combat.CombatStore;
import com.drtheory.companion.core.combat.CombatTracker;
import com.drtheory.companion.core.combat.FightClock;
import com.drtheory.companion.core.combat.HealSources;
import com.drtheory.companion.core.combat.Proc;
import com.drtheory.companion.core.combat.Tally;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.io.DataDirs;
import com.drtheory.companion.core.io.DataLayout;
import com.drtheory.companion.core.text.LineKinds;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.hudtext.DrBarsState;
import com.drtheory.companion.platform.hudtext.DrHudText;
import com.drtheory.companion.platform.input.ProjectileSeen;
import com.drtheory.companion.platform.session.CastArtifact;
import com.drtheory.companion.platform.session.SessionLocation;
import com.drtheory.companion.platform.session.SkillStore;
import java.io.File;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.jspecify.annotations.Nullable;

/**
 * The game side of the combat records ({@link CombatTracker}): the damage lines and notices {@link DpsMeter} reads, the sounds, the
 * potion uses and heals, and the status glyphs of Strength and Resistance feed one tracker; its rows go to {@code combat.jsonl}
 * ({@link CombatStore}), and its current fight is what the estimate lines under the meter show. A boss is a fixed boss of the world the map
 * knows (set by {@code app}) or a named elite that has an enemy card; the rest of the mobs are PvE. Your bolts (from the projectile
 * input) tell the tracker which hits were the crossbow's, and the artifact in hand names an ability's hits.
 */
public final class CombatLive {

    private static Predicate<String> bossHook = name -> false;
    /** A crossbow shot's sound within 4 blocks of you is yours (squared). */
    private static final double OWN_SHOT_SQ = 4 * 4;
    /** A bolt removed this close to a living entity's box landed on it (measured: 0–2.6 blocks), squared. */
    private static final double LAND_SQ = 3 * 3;
    /** A bolt removed this long after it appeared was stuck in the ground (a landed bolt goes within a second). */
    private static final long STUCK_MS = 3000;
    /** An ability hit up to this long after the artifact left your hand is still its (Cannonball's blast lands later). */
    private static final long ABILITY_HELD_MS = 2000;

    private static final Map<Integer, Long> BOLTS = new LinkedHashMap<Integer, Long>(16, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, Long> e) {
            return size() > 64;
        }
    };

    /** Death's Grasp marks 5 s of your damage; its explosion's ✾ lines come 5.1 to 5.3 s after the activation line. */
    static final String DEATHS_GRASP = "Death's Grasp";

    private static final long GRASP_FROM = 4500, GRASP_TO = 7000, FAST_MS = 8000;
    private static long graspAt, fastUntil;

    /**
     * Your class ability from chat ({@code AbilityUsed}): "&lt;you&gt; has activated Death's Grasp." names the ✾ explosion that follows;
     * "has activated The Fast." starts Combo Strike's window (8 s, cut short by "&lt;you&gt;'s The Fast has worn off.").
     */
    static void onAbility(String clean, String me) {
        long now = now();
        Matcher m = LineKinds.ABILITY_ACTIVATED.matcher(clean);
        if (m.matches() && m.group(1).equals(me)) {
            String a = m.group(2).trim();
            if (a.equals(DEATHS_GRASP)) graspAt = now;
            if (a.equals("The Fast")) fastUntil = now + FAST_MS;
            return;
        }
        m = LineKinds.ABILITY_WORN_OFF.matcher(clean);
        if (m.matches() && m.group(1).equals(me) && m.group(2).trim().equals("The Fast")) fastUntil = now;
    }

    private static final CombatTracker TRACKER = new CombatTracker(
            DpsMeter::isPlayer,
            CombatLive::isBoss,
            new CombatTracker.Env() {
                @Override
                public boolean strength() {
                    return effect("strength");
                }

                @Override
                public boolean resistance() {
                    return effect("resistance");
                }

                @Override
                public @Nullable Set<Proc> ailments(String target) {
                    return CombatTargets.ailments(target);
                }

                @Override
                public long maxHp(String target) {
                    return CombatTargets.maxHp(target);
                }

                @Override
                public @Nullable String ability() {
                    long now = now();
                    String cast = CastArtifact.recent(now, ABILITY_HELD_MS);
                    if (cast != null) return cast;
                    // Death's Grasp: DR's ✾ explosion lands about 5 s after your activation (owner's test, 2026-12-24)
                    long since = now - graspAt;
                    return graspAt > 0 && since >= GRASP_FROM && since <= GRASP_TO ? DEATHS_GRASP : null;
                }

                @Override
                public boolean comboStrike() {
                    return now() < fastUntil && SkillStore.chosen("Combo Strike");
                }
            },
            row -> {
                File base = DataDirs.of(DataLayout.COMBAT);
                if (base != null) CombatStore.append(base, row);
            },
            () -> Settings.COMBAT_SOUNDS.get());

    /** True from the start and after each reset: the next tick with a player prunes the old records. */
    private static boolean pruneDue = true;

    private CombatLive() {}

    /** Which names are bosses of the world you are in (the map's boss table, through {@code FixedBosses}); installed by the combat module. */
    public static void bosses(Predicate<String> fixedBoss) {
        bossHook = fixedBoss;
    }

    private static boolean effect(String name) {
        for (DrHudText.Effect e : DrBarsState.effects()) if (e.name.equalsIgnoreCase(name)) return true;
        return false;
    }

    /** One of your arrows or bolts appeared or was removed; removed next to a living entity soon after it left, it landed. */
    public static void projectile(ProjectileSeen p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return;
        if (p.ownerId() != mc.player.getId() || !(p.projectile() instanceof AbstractArrow)) return;
        Entity bolt = p.projectile();
        long t = now();
        if (!p.gone()) {
            BOLTS.put(bolt.getId(), t);
            TRACKER.boltSpawned(t);
            return;
        }
        Long born = BOLTS.remove(bolt.getId());
        if (born != null && t - born > STUCK_MS) {
            TRACKER.boltGone(t);
            return;
        }
        for (Entity e : mc.level.getEntities(bolt, bolt.getBoundingBox().inflate(3)))
            if (e instanceof LivingEntity
                    && e != mc.player
                    && e.getBoundingBox().distanceToSqr(bolt.position()) <= LAND_SQ) {
                CombatTargets.boltLanded(e, t);
                TRACKER.boltLanded(t);
                return;
            }
        TRACKER.boltGone(t); // a miss
    }

    public static boolean isBoss(String name) {
        String n = Strip.strip(name).trim();
        if (bossHook.test(n)) return true;
        for (String e : DrBarsState.eliteNames()) if (Strip.strip(e).trim().equalsIgnoreCase(n)) return true;
        return false;
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    /** A hit line was read; {@code mark} is its crit mark or a space. */
    static void hit(boolean out, String who, long amount, char mark, String source, long hpAfter) {
        long t = now();
        TRACKER.hit(t, out, who, amount, mark, source, CombatTargets.of(who, t), hpAfter);
    }

    /** The PvE or PvP fight the meter lines divide by. */
    static FightClock clock(boolean pvp) {
        return TRACKER.clock(pvp);
    }

    /** You attacked an entity (the client's own attack): a hit line naming it soon after is on it. */
    public static void attacked(Entity e) {
        CombatTargets.attacked(e, now());
        TRACKER.attacked(now());
    }

    /** A heal line {@code +N HP (<source>) [..]}: the health came from regeneration, life steal, an ally or a potion. */
    static void heal(String source, long amount) {
        TRACKER.heal(now(), HealSources.of(source), amount);
    }

    /** A combat notice's inner text. */
    static void notice(String inner) {
        TRACKER.notice(now(), inner);
    }

    /** A sound the client heard. */
    public static void sound(String id, float pitch, double x, double y, double z) {
        if (id.endsWith("item.crossbow.shoot")) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.player != null && mc.player.distanceToSqr(x, y, z) <= OWN_SHOT_SQ)
                TRACKER.crossbowShot(now());
            return;
        }
        TRACKER.sound(now(), id, pitch);
    }

    /** Every client tick: closes the fights that ended and saves the PvE total now and then. */
    public static void tick() {
        long t = now();
        TRACKER.advance(t);
        SessionLocation.Tab tab = SessionLocation.tab();
        DpsMeter.zone(tab == null ? null : tab.zone(), t);
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) CastArtifact.watch(mc);
        if (pruneDue && mc != null && mc.player != null) {
            pruneDue = false;
            prune();
        }
    }

    /** On disconnect and when the game closes: every open fight is saved and forgotten, the meter starts empty. */
    public static void reset() {
        TRACKER.end(now());
        BOLTS.clear();
        CombatTargets.reset();
        graspAt = 0;
        fastUntil = 0;
        pruneDue = true;
    }

    /** The current fight, or an empty tally when none ran in the last {@code withinMs} ms. */
    public static Tally live(long withinMs) {
        return now() - TRACKER.liveLast() <= withinMs ? TRACKER.live() : new Tally();
    }

    public static List<CombatTracker.PvpLine> pvp(long withinMs) {
        return TRACKER.pvpLines(now(), withinMs);
    }

    /** Once per session (the first tick with a player): deletes the records that ended more than 7 days ago unless the player keeps them. */
    static void prune() {
        File base = DataDirs.of(DataLayout.COMBAT);
        if (base == null || CombatSettings.COMBAT_KEEP.get()) return;
        CombatStore.prune(
                base, Instant.now().minusSeconds(CombatStore.KEEP_DAYS * 86400L).toEpochMilli());
    }

    /** Waits for the rows still being written (the game's exit). */
    public static void flush() {
        CombatStore.await();
    }
}
