package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.InputFailure;
import com.drtheory.companion.api.v0.InputPhase;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.hudtext.RunViews;
import com.drtheory.companion.platform.input.ChatLine;
import com.drtheory.companion.platform.run.RunLog;
import java.util.List;

/**
 * The Dungeon module: the T5 helper window ({@link T5Hud}, fed by {@link T5Helper} from the boss chat lines and the
 * entities {@link T5Scan} reads) and the key builder ({@link KeyPanel}, beside DR's Dungeoneer modifier page). Part of the default jar; it can be switched off in Settings → Modules.
 */
public final class DungeonDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:dungeon}. */
    public static final Id ID = Id.of("dungeon");

    /** The tick position (after the combat tick); {@code FeaturesTest} pins the sequence. */
    static final int TICK_ORDER = 215;

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.dungeon",
                        ModuleDescriptor.Stage.STABLE,
                        "0",
                        List.of(),
                        List.of(Id.of("wiki"), Id.of("capture")),
                        true,
                        ModuleDescriptor.Activation.SESSION)
                .withOrder(46);
    }

    /** Whether the one-time T5 sound switch ({@link DungeonSettings#soundsOnOnce}) ran this launch. */
    private static boolean soundsChecked;

    @Override
    public void register(ModuleContext ctx) {
        DungeonSettings.register(ctx);
        KeyPanel.register(ctx);
        // The run browser draws these views for dungeon and conquest runs; without this module it looks as before.
        ServiceRef<RunLog> runs = ctx.services().ref(RunLog.class);
        PastRuns.source(runs);
        ctx.services().provide(RunViews.class, new RunViewsProvider(runs));
        // MODIFY: before the capture chain, whose dungeon rules may consume a line.
        ctx.inputs().row(ChatLine.class, InputPhase.MODIFY, "dungeon-t5", "dungeon-t5", InputFailure.PASS, line -> {
            if (!line.actionBar()) T5Hud.chat(line.clean());
            return false;
        });
        ctx.ui().contribute(T5Hud.contribution(ctx.ui().layout()));
        ctx.lifecycle().onReset("dungeon-t5", T5Hud::reset);
        ctx.ticks().every("dungeon-t5", TICK_ORDER, TickGate.NONE, () -> {
            if (!soundsChecked) {
                DungeonSettings.soundsOnOnce();
                soundsChecked = true;
            }
            T5Hud.tick();
            ItemScan.tickStorage();
        });
    }
}
