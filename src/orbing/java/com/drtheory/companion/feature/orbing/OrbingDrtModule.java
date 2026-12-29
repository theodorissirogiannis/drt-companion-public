package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.MenuEntry;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.orbing.imprint.api.AutoImprints;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * The orbing module: the Enchanter panel and the orbing run. Uses protection.
 * It has no input rows of its own; the panel and the Enchanter dialog reader are registered by {@link OrbingModule#wire}.
 */
public final class OrbingDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:orbing}. */
    public static final Id ID = Id.of("orbing");

    /** The official tick position (after {@code augment-once}); {@code FeaturesTest} pins the sequence. */
    static final int TICK_ORDER = 50;

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.orbing",
                        ModuleDescriptor.Stage.STABLE,
                        "0",
                        List.of(),
                        List.of(Id.of("protection"), Id.of("capture")),
                        true,
                        ModuleDescriptor.Activation.SESSION)
                .withOrder(70);
    }

    @Override
    public void register(ModuleContext ctx) {
        OrbingScreen.register(ctx);
        ctx.menus()
                .tab(
                        new MenuEntry(Id.of("orbing", "screen"), ID, "drtcompanion.tab.orbing", null, from -> {
                            net.minecraft.client.gui.screens.Screen s = ctx.ui().screen(OrbingScreen.ID, from);
                            return s != null ? s : from;
                        }),
                        "orbing",
                        30);
        OrbingSettings.register(ctx);
        OrbingModule.init(ctx);
        OrbingModule.wire();
        ctx.ticks().every("orbing", TICK_ORDER, TickGate.NONE, () -> {
            OrbingModule.tick(Minecraft.getInstance());
            AutoImprints.get().tick(Minecraft.getInstance());
        });
    }
}
