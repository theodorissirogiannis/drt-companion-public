package com.drtheory.companion.feature.capture;

import com.drtheory.companion.api.v0.fact.PlayerSlain;
import com.drtheory.companion.api.v0.fact.PvpKill;
import com.drtheory.companion.core.domain.RunCounters.AlignmentChanges;
import com.drtheory.companion.core.domain.RunCounters.KilledBy;
import com.drtheory.companion.core.domain.RunCounters.Pvp;
import com.drtheory.companion.core.domain.RunCounters.PvpKills;
import com.drtheory.companion.core.domain.event.SessionEvent;
import com.drtheory.companion.core.domain.event.SessionEvent.AlignmentChange;
import com.drtheory.companion.core.domain.event.SessionEvent.DeathPenalty;
import com.drtheory.companion.core.domain.event.SessionEvent.DungeonLeftLine;
import com.drtheory.companion.core.domain.event.SessionEvent.EliteArea;
import com.drtheory.companion.core.domain.event.SessionEvent.HotZone;
import com.drtheory.companion.core.domain.event.SessionEvent.PvpSlain;
import com.drtheory.companion.core.domain.event.SessionEvent.RegionLine;
import com.drtheory.companion.core.domain.event.SessionEvent.ShardLine;
import com.drtheory.companion.core.domain.event.SessionEvent.ZoneBanner;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.session.OnlinePlayers;
import net.minecraft.client.Minecraft;

/** Applies the zone, region, alignment, death and PvP events: run state and events.jsonl rows. */
final class SessionEffects {

    private SessionEffects() {}

    static void apply(SessionEvent event) {
        switch (event) {
            case ZoneBanner e -> {
                ChatRow.of("zone").put("zone", e.zone()).put("rule", e.rule()).write();
                RunTracker.onZone(e.zone());
            }
            case RegionLine e -> {
                ChatRow.of("region")
                        .put("text", e.text())
                        .put("safeKeyword", e.safe())
                        .write();
                if (e.safe()) RunTracker.onZone("SAFE");
                else RunTracker.onRegionLine(e.text());
            }
            case ShardLine e -> ChatRow.of("shard").put("shard", e.shard()).write();
            case HotZone e ->
                ChatRow.of("hot_zone")
                        .put("zone", e.zone())
                        .put("remaining", e.remaining())
                        .write();
            case EliteArea e -> ChatRow.of("elite_area").put("elite", e.elite()).write();
            case AlignmentChange e -> {
                RunTracker.count(AlignmentChanges.CAT, e.alignment(), 1);
                ChatRow.of("alignment").put("alignment", e.alignment()).write();
            }
            case DeathPenalty e -> RunTracker.playerDied("death_penalty:" + e.kind());
            case PvpSlain e -> pvp(e);
            case DungeonLeftLine e ->
                ChatRow.of("dungeon_left").put("player", e.player()).write();
        }
    }

    /** "X was slain by Y with W": your kills (pvpKills by victim) and who killed you (killedBy). */
    private static void pvp(PvpSlain e) {
        String victim = e.victim(), killer = e.killer(), weapon = e.weapon();
        Minecraft mc = Minecraft.getInstance();
        String me = mc != null && mc.player != null ? mc.player.getName().getString() : null;
        if (me == null) return;
        if (victim.equals(me))
            Inputs.dispatcher().publish(new PlayerSlain(victim, killer, weapon, e.weaponLore(), e.raw()));
        // a mob's kill line matches too ("slain by Giant Orc"): only a player's counts as PvP
        if (!OnlinePlayers.killerIsPlayer(e.raw())) return;
        if (killer.equals(me)) {
            RunTracker.count(Pvp.CAT, Pvp.KILLS, 1);
            RunTracker.count(PvpKills.CAT, victim, 1);
            Inputs.dispatcher().publish(new PvpKill(victim, RunTracker.runKills()));
            ChatRow.of("pvp_kill").put("victim", victim).put("weapon", weapon).write();
        } else if (victim.equals(me)) {
            RunTracker.count(Pvp.CAT, Pvp.DEATHS, 1);
            RunTracker.count(KilledBy.CAT, killer + (weapon != null ? " (" + weapon + ")" : ""), 1);
            ChatRow.of("pvp_death").put("killer", killer).put("weapon", weapon).write();
        }
    }
}
