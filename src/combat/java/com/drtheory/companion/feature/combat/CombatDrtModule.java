package com.drtheory.companion.feature.combat;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.InputFailure;
import com.drtheory.companion.api.v0.InputPhase;
import com.drtheory.companion.api.v0.MenuEntry;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.api.v0.fact.CombatLine;
import com.drtheory.companion.api.v0.fact.MobKilled;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.hudtext.FixedBosses;
import com.drtheory.companion.platform.input.PlayerAction;
import com.drtheory.companion.platform.input.ProjectileSeen;
import com.drtheory.companion.platform.input.SoundHeard;
import com.drtheory.companion.platform.session.SharedCooldownJumps;
import java.util.List;

/**
 * The combat module: the combat tracker ({@link CombatLive}) and the DPS meter state ({@link DpsMeter}) that read the damage
 * lines and the sounds, the meter's window ({@link DpsMeterHud}, a UI contribution), the statistics' tick, their forgetting on
 * disconnect and their save on exit. Which names are fixed bosses comes from the map module's {@code FixedBosses} service
 * (none are fixed without it). The combat screen opens from the menu.
 */
public final class CombatDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:combat}. */
    public static final Id ID = Id.of("combat");

    /** The official tick position (after the map's {@code map-perf-log}); {@code FeaturesTest} pins the sequence. */
    static final int TICK_ORDER = 210;

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.combat",
                        ModuleDescriptor.Stage.STABLE,
                        "0",
                        List.of(),
                        List.of(Id.of("map")),
                        true,
                        ModuleDescriptor.Activation.SESSION)
                .withOrder(45);
    }

    @Override
    public void register(ModuleContext ctx) {
        CombatSettings.register(ctx);
        CombatScreen.register(ctx);
        ctx.menus()
                .tab(
                        new MenuEntry(Id.of("combat", "screen"), ID, "drtcompanion.tab.combat", null, from -> {
                            net.minecraft.client.gui.screens.Screen s = ctx.ui().screen(CombatScreen.ID, from);
                            return s != null ? s : from;
                        }),
                        "combat",
                        60);
        ServiceRef<FixedBosses> bosses = ctx.services().ref(FixedBosses.class);
        CombatLive.bosses(name -> {
            FixedBosses b = bosses.find();
            return b != null && b.isFixed(name);
        });
        // The damage, heal and notice lines feed the meter and the records; the DMG chat section reads the same lines.
        ctx.facts().subscribe(CombatLine.class, "dps-meter", f -> DpsMeter.onChat(f.clean()));
        // Death Rites counts your kills (hit or inferred), from the core's kill watch: no run setting is needed.
        ctx.facts().subscribe(MobKilled.class, "death-rites-kill", f -> {
            if (f.mine()) SharedCooldownJumps.get().kill(System.currentTimeMillis());
        });
        ctx.inputs().row(SoundHeard.class, InputPhase.MONITOR, "combat-procs", "combat-procs", InputFailure.PASS, s -> {
            CombatLive.sound(s.id(), s.pitch(), s.x(), s.y(), s.z());
            return false;
        });
        // The entity you attacked is the one a hit line soon after landed on (ailments, shock and void are per entity).
        ctx.inputs()
                .row(PlayerAction.class, InputPhase.MONITOR, "combat-target", "combat-target", InputFailure.PASS, a -> {
                    if (a.kind() == PlayerAction.Kind.ATTACK_ENTITY && a.entity() != null)
                        CombatLive.attacked(a.entity());
                    return false;
                });
        // Your bolts landing tell the crossbow's hits from the main weapon's.
        ctx.inputs()
                .row(ProjectileSeen.class, InputPhase.MONITOR, "combat-bolts", "combat-bolts", InputFailure.PASS, p -> {
                    CombatLive.projectile(p);
                    return false;
                });
        ctx.ui().contribute(DpsMeterHud.contribution(ctx.ui().layout()));
        ctx.lifecycle().onReset("dps-meter", DpsMeter::reset);
        ctx.lifecycle().onReset("combat-live", CombatLive::reset);
        ctx.lifecycle().onStop("combat-live", CombatLive::reset);
        ctx.lifecycle().onStop("combat-live-flush", CombatLive::flush);
        ctx.ticks().every("combat", TICK_ORDER, TickGate.NONE, CombatLive::tick);
    }
}
