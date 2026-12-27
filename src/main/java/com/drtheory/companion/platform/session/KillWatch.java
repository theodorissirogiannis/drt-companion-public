package com.drtheory.companion.platform.session;

import com.drtheory.companion.api.v0.fact.MobKilled;
import com.drtheory.companion.api.v0.fact.MobKilled.Attribution;
import com.drtheory.companion.core.combat.KillScan;
import com.drtheory.companion.core.domain.DungeonTiers;
import com.drtheory.companion.core.domain.KillCredit;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.core.text.Text;
import com.drtheory.companion.platform.input.EntitySnapshot;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.text.Legacy;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.jspecify.annotations.Nullable;

/**
 * The Minecraft side of the kill scan ({@link KillScan} decides, this fills its entity input and publishes what it found). It runs
 * every tick whatever the modules say: each death near you becomes a {@link MobKilled} with its {@link Attribution}, so the on-kill
 * buff rows and Death Rites (which count {@link MobKilled#mine() your} kills) work with the run module off. The run module installs a
 * {@link Sink} for what it records (kills.jsonl, the run counters, the XP popups).
 */
public final class KillWatch {

    /** One death, read from the entity. */
    public record Kill(
            Entity entity,
            KillScan.@Nullable Target target,
            String outcome,
            String baseName,
            String nameRaw,
            String currentName,
            boolean nameKnown,
            int level,
            int tier,
            boolean bold,
            int others,
            double distSq,
            Attribution attribution) {}

    /** What the run module does with the scan's findings. */
    public interface Sink {
        /** How long after a hit a death still counts as yours. */
        default long windowMs() {
            return 20_000L;
        }

        /** A death, called before its {@link MobKilled} is published. */
        default void kill(Kill k, long now) {}

        default void xpPopup(long xp) {}

        default void otherPopup(String text, String raw) {}

        default void playerDied() {}

        /** Every tick, before the scan. */
        default void tick() {}
    }

    private static final KillScan.State STATE = new KillScan.State();
    private static volatile Sink sink = new Sink() {};

    private KillWatch() {}

    /** Installs the run module's sink. */
    public static void sink(Sink s) {
        sink = s;
    }

    /** Fabric AttackEntityCallback (client side): remembers the mob you hit. */
    public static void onAttack(Player player, @Nullable Entity target) {
        Minecraft mc = Minecraft.getInstance();
        if (player != mc.player || target == null) return;
        // Armor stands are holograms (capture 5: hitting "0 XP" popups logged 6 fake kills).
        if (target instanceof ArmorStand || !(target instanceof LivingEntity)) return;
        STATE.hit(target, target.getId(), "melee", System.currentTimeMillis());
    }

    /** The mob you hit most recently within {@code withinMs}, or null. */
    public static @Nullable Entity lastTarget(long withinMs) {
        return (Entity) STATE.lastHitTarget(withinMs, System.currentTimeMillis());
    }

    /** Whether you hit {@code e} within {@code withinMs}. */
    public static boolean hitWithin(@Nullable Entity e, long withinMs) {
        return STATE.hitWithin(e, e == null ? 0 : e.getId(), withinMs, System.currentTimeMillis());
    }

    public static void tick(Minecraft mc) {
        sink.tick();
        if (mc.level == null || mc.player == null) {
            STATE.clearWorld();
            return;
        }
        Sink s = sink;
        long now = System.currentTimeMillis();
        List<KillScan.Ent> ents = new ArrayList<>();
        for (Entity en : EntitySnapshot.of(mc)) ents.add(view(en, mc.player));
        boolean dead = mc.player.getHealth() <= 0.0F || mc.player.isRemoved();
        List<KillScan.Action> actions =
                KillScan.step(STATE, ents, now, s.windowMs(), dead, t -> ((Entity) t).isRemoved());
        for (KillScan.Action a : actions) {
            switch (a) {
                case KillScan.Death d -> died(mc, s, (Entity) d.ref(), d.target(), d.outcome(), now);
                case KillScan.XpPopup p -> s.xpPopup(p.xp());
                case KillScan.OtherPopup p -> s.otherPopup(p.text(), p.raw());
                case KillScan.PlayerDied p -> s.playerDied();
            }
        }
    }

    private static void died(Minecraft mc, Sink s, Entity e, KillScan.@Nullable Target tg, String outcome, long now) {
        String current = e.hasCustomName() ? Legacy.of(e.getCustomName()) : Legacy.of(e.getName());
        String known = STATE.names.get(e.getId());
        String nameRaw = known != null ? known : current;
        String name = Strip.strip(nameRaw);
        String baseName =
                name == null ? "" : Text.stripGlyphs(Text.withoutLevelTag(name)).trim();
        int level = level(current, known);
        int others = otherPlayersWithin(mc, e, KillCredit.OTHERS_RADIUS);
        double distSq = e.distanceToSqr(mc.player);
        Attribution attribution = attribute(tg != null, others, distSq);
        int tier = killTier(level, nameRaw);
        boolean bold = Text.hasBold(nameRaw);
        s.kill(
                new Kill(
                        e,
                        tg,
                        outcome,
                        baseName,
                        nameRaw,
                        current,
                        known != null,
                        level,
                        tier,
                        bold,
                        others,
                        distSq,
                        attribution),
                now);
        Inputs.dispatcher()
                .publish(new MobKilled(
                        e.getUUID().toString(),
                        baseName,
                        tier,
                        bold,
                        e.getX(),
                        e.getY(),
                        e.getZ(),
                        others,
                        attribution != Attribution.NEARBY,
                        attribution));
    }

    /**
     * How a death is credited: you hit it ({@code HIT}); no other player near it and it died within {@link KillCredit#SOLO_RANGE}
     * of you ({@code SOLO_INFERRED}); else {@code NEARBY}, most likely a party member's.
     */
    public static Attribution attribute(boolean hit, int othersNearby, double distanceToPlayerSq) {
        if (hit) return Attribution.HIT;
        return KillCredit.soloInferred(othersNearby, distanceToPlayerSq)
                ? Attribution.SOLO_INFERRED
                : Attribution.NEARBY;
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

    private static int otherPlayersWithin(Minecraft mc, Entity e, double r) {
        int n = 0;
        for (Entity p : mc.level.players()) {
            if (p != mc.player && p.distanceToSqr(e) <= r * r) n++;
        }
        return n;
    }

    private static int level(@Nullable String a, @Nullable String b) {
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
    static int killTier(int level, @Nullable String nameRaw) {
        int colour = 0;
        if (nameRaw != null) {
            for (int i = 0; i + 1 < nameRaw.length(); i++) {
                if (nameRaw.charAt(i) == '§' && "0123456789abcdefABCDEF".indexOf(nameRaw.charAt(i + 1)) >= 0) {
                    colour = Tier.fromColourCode(nameRaw.charAt(i + 1)).number();
                    break;
                }
            }
        }
        return DungeonTiers.killTier(Tier.fromLevel(level).number(), colour, SharedDungeon.activeTier());
    }
}
