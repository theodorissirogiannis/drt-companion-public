package com.drtheory.companion.feature.augment;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.InputFailure;
import com.drtheory.companion.api.v0.InputPhase;
import com.drtheory.companion.api.v0.MenuEntry;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.input.Outbound;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * The augment module: the smith panel and the augment run (the panel hook, the run's tick and the one-shot roll). Uses protection
 * (it asks whether an item is protected). Its own rows: the player's own click on the smith dialog's Augment button
 * (an outgoing-packet monitor), the chat lines the run reads and the smith dialog reader.
 */
public final class AugmentDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:augment}. */
    public static final Id ID = Id.of("augment");

    /** Official tick positions (between {@code hud-poller} and {@code entities}); {@code FeaturesTest} pins the sequence. */
    static final int TICK_ORDER = 30, TICK_ONCE_ORDER = 40;

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.augment",
                        ModuleDescriptor.Stage.STABLE,
                        "0",
                        List.of(),
                        List.of(Id.of("protection")),
                        true,
                        ModuleDescriptor.Activation.SESSION)
                .withOrder(60);
    }

    @Override
    public void register(ModuleContext ctx) {
        AugmentsScreen.register(ctx);
        ctx.menus()
                .tab(
                        new MenuEntry(Id.of("augment", "screen"), ID, "drtcompanion.tab.augments", null, from -> {
                            net.minecraft.client.gui.screens.Screen s = ctx.ui().screen(AugmentsScreen.ID, from);
                            return s != null ? s : from;
                        }),
                        "augments",
                        20);
        AugmentModule.init(ctx);
        AugmentModule.wire();
        ctx.inputs()
                .row(Outbound.class, InputPhase.MONITOR, "augment-manual", "augment-manual", InputFailure.PASS, o -> {
                    AugmentModule.onSend(o.packet());
                    return false;
                });
        ctx.chat().onLine("augment", AugmentModule::onChat);
        ctx.ticks().every("augment", TICK_ORDER, TickGate.NONE, () -> AugmentModule.tick(Minecraft.getInstance()));
        ctx.ticks()
                .every(
                        "augment-once",
                        TICK_ONCE_ORDER,
                        TickGate.NONE,
                        () -> AugmentModule.tickOnce(Minecraft.getInstance()));
    }
}
