package com.drtheory.companion.feature.droprates;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.core.id.Id;
import java.util.List;

/**
 * The maintainer drop-rate sampler (not part of the shipped jar): on a Beta Vendor category page it clicks the level (or Rarity) item
 * over and over, counts the rarity of every item of each redraw made with Rarity RANDOM and stops at a set number of legendaries.
 * It needs no other module. Build it in with {@code -Pdrt.modules=all,droprates}.
 */
public final class DropratesDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:droprates}. */
    public static final Id ID = Id.of("droprates");

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.droprates",
                        ModuleDescriptor.Stage.EXPERIMENTAL,
                        "0",
                        List.of(),
                        List.of(),
                        true,
                        ModuleDescriptor.Activation.SESSION)
                .withOrder(76);
    }

    @Override
    public void register(ModuleContext ctx) {
        DropratesSettings.register(ctx);
        ctx.ui().contribute(DropratesPanel.contribution());
        ctx.lifecycle().onReset("droprates", DropratesModule::reset);
        ctx.ticks().every("droprates", ModuleContext.Ticks.DEFAULT_ORDER, TickGate.NONE, DropratesModule::tick);
    }
}
