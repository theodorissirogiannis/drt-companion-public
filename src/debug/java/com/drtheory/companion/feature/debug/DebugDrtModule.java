package com.drtheory.companion.feature.debug;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.InputFailure;
import com.drtheory.companion.api.v0.InputPhase;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.debug.DebugStreams;
import com.drtheory.companion.platform.debug.DebugStreams.Stream;
import com.drtheory.companion.platform.hudtext.BarDescriber;
import com.drtheory.companion.platform.input.BossBarState;
import com.drtheory.companion.platform.input.ContainerSnapshot;
import com.drtheory.companion.platform.input.Dialog;
import com.drtheory.companion.platform.input.EntityAnimated;
import com.drtheory.companion.platform.input.Outbound;
import com.drtheory.companion.platform.input.ParticleSeen;
import com.drtheory.companion.platform.input.Payload;
import com.drtheory.companion.platform.input.ProjectileSeen;
import com.drtheory.companion.platform.input.Sidebar;
import com.drtheory.companion.platform.input.SoundHeard;
import com.drtheory.companion.platform.input.TabHeader;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

/**
 * The debug module (capture, off by default): the capture tick and its input rows, which are skipped while it is off.
 * The stream gates and the session folders ({@code platform.debug}) belong to the core whatever its state (a module
 * switched on later needs them), and so does the stop hook that closes the session on game exit, because a module
 * switched off in a session no longer runs its own.
 */
public final class DebugDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:debug}. */
    public static final Id ID = Id.of("debug");

    /** The official tick position (after {@code chest-tracker}); {@code FeaturesTest} pins the sequence. */
    static final int TICK_ORDER = 110;

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.debug",
                        ModuleDescriptor.Stage.STABLE,
                        "0",
                        List.of(),
                        List.of(),
                        false,
                        ModuleDescriptor.Activation.SESSION)
                .withOrder(110);
    }

    @Override
    public void register(ModuleContext ctx) {
        DebugSettings.register(ctx);
        ctx.ticks().every("debug-logger", TICK_ORDER, TickGate.NONE, () -> DebugLogger.tick(Minecraft.getInstance()));
        DebugLogger.install();
        ServiceRef<BarDescriber> bars = ctx.services().ref(BarDescriber.class);
        DebugLogger.describeBars(bar -> {
            BarDescriber d = bars.find();
            return d == null ? "" : d.describe(bar);
        });
        monitor(
                ctx,
                ParticleSeen.class,
                "debug-logger",
                p -> DebugLogger.particle(p.type(), p.x(), p.y(), p.z(), p.count(), p.colour()));
        monitor(
                ctx,
                SoundHeard.class,
                "debug-logger",
                s -> DebugLogger.sound(s.id(), s.x(), s.y(), s.z(), s.volume(), s.pitch(), s.entityId()));
        // Projectiles added and removed and entity animations, into entities.jsonl: which entity a bolt landed on, and
        // the
        // swings and crit sparks of the players around you (combat rework C0).
        monitor(ctx, ProjectileSeen.class, "debug-logger", DebugLogger::projectile);
        monitor(ctx, EntityAnimated.class, "debug-logger", DebugLogger::animated);
        // A dialog the server showed or cleared (the smiths read DialogState in the core), the button actions sent
        // back, and the layout of the screen that shows it.
        monitor(ctx, Dialog.class, "dialog-capture", d -> {
            if (!DebugStreams.on(Stream.DIALOGS)) return;
            if (d.isCleared()) DialogCapture.cleared();
            else DialogCapture.shown(d.shown());
        });
        monitor(ctx, Outbound.class, "dialog-capture", o -> {
            if (DebugStreams.on(Stream.DIALOGS)) DialogCapture.sent(o.packet());
        });
        ctx.screens().afterInit("dialog-capture", (screen, in) -> {
            if (DebugStreams.on(Stream.DIALOGS)) DialogCapture.screen(screen);
        });
        // A plugin channel's id, for debug channels.jsonl (the mixin hands it to the main thread).
        monitor(ctx, Payload.class, "debug-logger", p -> DebugLogger.channel(p.id()));
        // The polled HUD sources, dispatched on change by the HUD poller, and the container contents.
        monitor(ctx, Sidebar.class, "debug-logger", DebugLogger::onSidebar);
        monitor(ctx, TabHeader.class, "debug-logger", DebugLogger::onTabHeader);
        monitor(ctx, BossBarState.class, "debug-logger", DebugLogger::onBossBars);
        monitor(ctx, ContainerSnapshot.class, "debug-logger", DebugLogger::onContainer);
    }

    private static <T> void monitor(ModuleContext ctx, Class<T> type, String id, Consumer<T> observer) {
        ctx.inputs().row(type, InputPhase.MONITOR, id, id, InputFailure.PASS, in -> {
            observer.accept(in);
            return false;
        });
    }
}
