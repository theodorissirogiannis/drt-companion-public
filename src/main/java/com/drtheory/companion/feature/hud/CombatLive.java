package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.combat.CombatStore;
import com.drtheory.companion.core.combat.CombatTracker;
import com.drtheory.companion.core.combat.HealSources;
import com.drtheory.companion.core.combat.Tally;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.session.Session;
import java.io.File;
import java.time.Instant;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/**
 * The game side of the combat records ({@link CombatTracker}): the damage lines and notices {@link DpsMeter} reads, the sounds, the
 * potion uses and heals, and the status glyphs of Strength and Resistance feed one tracker; its rows go to {@code combat.jsonl}
 * ({@link CombatStore}), and its current fight is what the Beta lines under the meter show. A boss is a fixed boss of the world the map
 * knows (set by {@code app}) or a named elite that has an enemy card; the rest of the mobs are PvE.
 */
public final class CombatLive {

    private static Predicate<String> bossHook = name -> false;
    /** A crossbow shot's sound within 4 blocks of you is yours (squared). */
    private static final double OWN_SHOT_SQ = 4 * 4;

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
                public boolean artifact() {
                    return holdsArtifact();
                }
            },
            row -> {
                File base = Session.baseDir();
                if (base != null) CombatStore.append(base, row);
            },
            () -> Settings.COMBAT_SOUNDS.get());

    private CombatLive() {}

    /** Which names are bosses of the world you are in (from the map's boss table); installed once by {@code app}. */
    public static void bosses(Predicate<String> fixedBoss) {
        bossHook = fixedBoss;
    }

    private static boolean effect(String name) {
        for (DrHudText.Effect e : BossBars.effects()) if (e.name.equalsIgnoreCase(name)) return true;
        return false;
    }

    /** The main hand holds an ability artifact (DR's {@code WEAPON_ARTIFACT}). */
    private static boolean holdsArtifact() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return false;
        ItemStack st = mc.player.getMainHandItem();
        return !st.isEmpty() && "WEAPON_ARTIFACT".equals(DrItem.str(st, DrTags.TYPE));
    }

    private static boolean isBoss(String name) {
        String n = Strip.strip(name).trim();
        if (bossHook.test(n)) return true;
        for (String e : BossBars.eliteNames()) if (Strip.strip(e).trim().equalsIgnoreCase(n)) return true;
        return false;
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    /** A hit line was read; {@code mark} is its crit mark or a space. */
    static void hit(boolean out, String who, long amount, char mark, String source) {
        TRACKER.hit(now(), out, who, amount, mark, source);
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
    }

    /** On disconnect and when the game closes: every open fight is saved and forgotten, the meter starts empty. */
    public static void reset() {
        TRACKER.end(now());
    }

    /** The current fight, or an empty tally when none ran in the last {@code withinMs} ms. */
    static Tally live(long withinMs) {
        return now() - TRACKER.liveLast() <= withinMs ? TRACKER.live() : new Tally();
    }

    static List<CombatTracker.PvpLine> pvp(long withinMs) {
        return TRACKER.pvpLines(now(), withinMs);
    }

    /** On join: deletes the records that ended more than 7 days ago unless the player keeps them. */
    public static void prune() {
        File base = Session.baseDir();
        if (base == null || Settings.COMBAT_KEEP.get()) return;
        CombatStore.prune(
                base, Instant.now().minusSeconds(CombatStore.KEEP_DAYS * 86400L).toEpochMilli());
    }

    /** Waits for the rows still being written (the game's exit). */
    public static void flush() {
        CombatStore.await();
    }
}
