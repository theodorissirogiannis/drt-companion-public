package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.platform.input.Dialog;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.input.Outbound;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Dialog taps: every dialog the server shows or clears becomes a {@link Dialog} input (DR's smiths and Enchanter are
 * dialogs since 2026-12-03), every packet the client sends an {@link Outbound} one that a guard may cancel. Like
 * {@link ClientPacketListenerMixin}, the handlers are tapped right after their hop to the main thread.
 */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ClientCommonPacketListenerMixin {

    private static final String ENSURE = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread("
            + "Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V";

    @Inject(method = "handleShowDialog", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER))
    private void drt$showDialog(ClientboundShowDialogPacket p, CallbackInfo ci) {
        try {
            Inputs.dispatch(Dialog.shown(p.dialog().value()));
        } catch (Throwable t) {
            Failures.boundary("ClientCommonPacketListenerMixin.drt$showDialog", t);
        }
    }

    @Inject(method = "handleClearDialog", at = @At(value = "INVOKE", target = ENSURE, shift = At.Shift.AFTER))
    private void drt$clearDialog(ClientboundClearDialogPacket p, CallbackInfo ci) {
        try {
            Inputs.dispatch(Dialog.cleared());
        } catch (Throwable t) {
            Failures.boundary("ClientCommonPacketListenerMixin.drt$clearDialog", t);
        }
    }

    /** A dialog answer: Protection may cancel it (Augment / Imprint on a protected item); the debug capture logs it. */
    @Inject(method = "send", at = @At("HEAD"), cancellable = true)
    private void drt$send(Packet<?> p, CallbackInfo ci) {
        if (Inputs.dispatch(new Outbound(p))) ci.cancel();
    }
}
