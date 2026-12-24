package com.drtheory.companion.feature.dry;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.MenuEntry;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.capture.CaptureDrtModule;
import com.drtheory.companion.feature.capture.DryLive;
import java.util.List;

/**
 * The dry module: the dry-streak tracker's tick, its forgetting on disconnect and its save on exit. The tracker's
 * state lives in {@code feature.capture} ({@code DryLive}), so the module requires {@code capture}. The dry screen opens from
 * the menu ({@code app.menu}).
 */
public final class DryDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:dry}. */
    public static final Id ID = Id.of("dry");

    /** The official tick position (after {@code death-messages}); {@code FeaturesTest} pins the sequence. */
    static final int TICK_ORDER = 290;

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.dry",
                        ModuleDescriptor.Stage.STABLE,
                        "0",
                        List.of(CaptureDrtModule.ID),
                        List.of(),
                        true,
                        ModuleDescriptor.Activation.SESSION)
                .withOrder(42);
    }

    @Override
    public void register(ModuleContext ctx) {
        DrySettings.register(ctx);
        DryScreen.register(ctx);
        ctx.menus()
                .tab(
                        new MenuEntry(Id.of("dry", "screen"), ID, "drtcompanion.tab.dry", null, from -> {
                            net.minecraft.client.gui.screens.Screen s = ctx.ui().screen(DryScreen.ID, from);
                            return s != null ? s : from;
                        }),
                        "dry",
                        70,
                        com.drtheory.companion.feature.capture.RunSettings.DRY_TRACKER
                                ::get); // the Dry tab is hidden while the tracker is off
        ctx.lifecycle().onReset("dry-live", DryLive::reset);
        ctx.lifecycle().onStop("dry-live-flush", DryLive::flush);
        ctx.ticks().every("dry", TICK_ORDER, TickGate.NONE, DryLive::tick);
    }
}
