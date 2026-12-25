package com.drtheory.companion.feature.hud.skills;

import com.drtheory.companion.core.skills.Passives;
import com.drtheory.companion.core.text.LineKinds;
import com.drtheory.companion.platform.session.SkillStore;
import java.util.List;
import java.util.regex.Matcher;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

/** The live side of {@link Passives}: kills and combat lines come as facts, blocking and Speed are read from the player. */
public final class PassiveWatch {

    private static final Passives PASSIVES = new Passives(SkillStore::node);

    private PassiveWatch() {}

    public static void kill() {
        PASSIVES.kill(System.currentTimeMillis());
    }

    public static void combatLine() {
        PASSIVES.combatLine(System.currentTimeMillis());
    }

    /** An {@code AbilityUsed} line: the player's own "has worn off" ends that ability (Berserk starts Bloodthirsty). */
    public static void abilityLine(String clean, String me) {
        Matcher m = LineKinds.ABILITY_WORN_OFF.matcher(clean);
        if (m.matches() && m.group(1).equals(me))
            PASSIVES.abilityEnded(m.group(2).trim(), System.currentTimeMillis());
    }

    public static void reset() {
        PASSIVES.reset();
        SkillStore.reset();
    }

    /** The status lines now; {@code hp} the HP share (negative when unknown), {@code rogue} whether The Fast is the class ability. */
    public static List<Passives.Line> lines(Player p, float hp, boolean rogue) {
        long now = System.currentTimeMillis();
        if (p.isBlocking()) PASSIVES.blocking(now);
        MobEffectInstance speed = p.getEffect(MobEffects.SPEED);
        long speedLeft = speed == null ? 0 : speed.isInfiniteDuration() ? 0 : speed.getDuration() * 50L;
        return PASSIVES.active(now, hp, speedLeft, rogue);
    }
}
