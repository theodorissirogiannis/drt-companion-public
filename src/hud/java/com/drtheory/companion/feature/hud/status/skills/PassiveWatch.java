package com.drtheory.companion.feature.hud.status.skills;

import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.core.skills.Passives;
import com.drtheory.companion.feature.hud.status.AbilityTimers;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.session.SharedAbilities;
import com.drtheory.companion.platform.session.SkillStore;
import java.util.List;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The live side of {@link Passives}: kills and combat lines come as facts, blocking and Speed are read from the player. */
public final class PassiveWatch {

    private static final Passives PASSIVES = new Passives(SkillStore::node, SharedAbilities.get());
    /** The dimension the timers belong to; a change (realm, dungeon, teleport between worlds) clears them. */
    private static @Nullable Object world;

    private PassiveWatch() {}

    public static void kill() {
        PASSIVES.kill(System.currentTimeMillis());
    }

    public static void combatLine(String clean) {
        PASSIVES.combatLine(clean, System.currentTimeMillis());
    }

    public static void reset() {
        world = null;
        PASSIVES.reset();
    }

    /**
     * The status lines now; {@code hp} the HP share (negative when unknown), {@code rogue} whether The Fast is the class ability,
     * {@code allies} / {@code alliesLow} the allies within 15 blocks and those of them below 50 % HP, {@code enemies} the hostile
     * mobs within 25.
     */
    public static List<Passives.Line> lines(Player p, float hp, boolean rogue, int allies, int alliesLow, int enemies) {
        PASSIVES.allies(allies, alliesLow);
        PASSIVES.enemies(enemies);
        PASSIVES.drCombat(AbilityTimers.combatEnd());
        long now = System.currentTimeMillis();
        Object here = p.level().dimension();
        if (world != null && !world.equals(here)) PASSIVES.leftWorld();
        world = here;
        if (p.isBlocking()) PASSIVES.blocking(now);
        MobEffectInstance speed = p.getEffect(MobEffects.SPEED);
        long speedLeft = speed == null ? 0 : speed.isInfiniteDuration() ? 0 : speed.getDuration() * 50L;
        return PASSIVES.active(now, hp, speedLeft, rogue, weaponTier(p));
    }

    /** The held main-hand weapon's tier ({@code dr:tier}), 0 without one or with a profession tool, for The Furious. */
    static int weaponTier(Player p) {
        ItemStack held = p.getMainHandItem();
        String type = DrItem.str(held, DrTags.TYPE);
        if (ItemKind.isTool(type)) return 0;
        return Math.max(0, DrItem.num(held, DrTags.TIER, 0));
    }
}
