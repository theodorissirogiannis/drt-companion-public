package com.drtheory.companion.feature.protection;

import com.drtheory.companion.api.v0.DrtModule;
import com.drtheory.companion.api.v0.InputFailure;
import com.drtheory.companion.api.v0.InputPhase;
import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ModuleDescriptor;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.input.ContainerClick;
import com.drtheory.companion.platform.input.Outbound;
import com.drtheory.companion.platform.item.ItemRefusal;
import java.util.List;

/**
 * The protection module: the item lock and the protected-item panel. Its two input rows (the outgoing dialog answer and
 * the container click) are fail-closed guards ({@link InputFailure#CANCEL}): a throw cancels, they are never switched off
 * by failures, they are registered first so a later crash in {@link #register} cannot lose them, and the host keeps them
 * when the module crashes; only the player's switch turns them off.
 */
public final class ProtectionDrtModule implements DrtModule {

    /** The module id, {@code drtcompanion:protection}. */
    public static final Id ID = Id.of("protection");

    @Override
    public ModuleDescriptor descriptor() {
        return new ModuleDescriptor(
                        ID,
                        "module.protection",
                        ModuleDescriptor.Stage.STABLE,
                        "0",
                        List.of(),
                        List.of(),
                        true,
                        ModuleDescriptor.Activation.SESSION)
                .withOrder(90);
    }

    @Override
    public void register(ModuleContext ctx) {
        // The guards first: nothing below may throw before they are in.
        // A packet about to be sent: a dialog answer on a protected item is cancelled (and then nothing logs it).
        ctx.inputs()
                .row(
                        Outbound.class,
                        InputPhase.GUARD,
                        "protection",
                        "ClientCommonPacketListenerMixin.drt$send",
                        InputFailure.CANCEL,
                        o -> ProtectionHook.blocksSend(o.packet()));
        // Every container click, before its packet is built.
        ctx.inputs()
                .row(
                        ContainerClick.class,
                        InputPhase.GUARD,
                        "protection",
                        "MultiPlayerGameModeMixin.drt$protection",
                        InputFailure.CANCEL,
                        c -> ProtectionHook.blocks(c.containerId(), c.slot(), c.button(), c.input(), c.player()));
        ctx.services().provide(ItemRefusal.class, ProtectionGate.INSTANCE);
        ProtectionModule.registerPanel();
        ctx.ui().contribute(ProtectionOutline.contribution());
        ProtectionModule.init(ctx);
        ProtectionSettings.register(ctx);
    }
}
