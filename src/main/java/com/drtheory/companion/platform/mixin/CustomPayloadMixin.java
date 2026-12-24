package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.core.io.Failures;
import com.drtheory.companion.platform.PayloadTap;
import com.drtheory.companion.platform.input.Inputs;
import com.drtheory.companion.platform.input.Payload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Plugin-channel tap for debug/channels.jsonl. {@code handleCustomPayload} returns early for {@link DiscardedPayload}
 * (every channel the client has no codec for — all plugin channels) before it hops to the main thread, so the hook sits at
 * HEAD, runs on the network thread and hands the {@code Payload} input to the main thread. A decoded payload enters the
 * handler twice (network thread, then main thread) unless Fabric API consumes it on the network thread;
 * {@link PayloadTap} logs its first entry, so every payload is logged once. Covers the configuration and the
 * play phase (both extend ClientCommonPacketListenerImpl). Contents are never read.
 */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class CustomPayloadMixin {

    @Inject(
            method = "handleCustomPayload(Lnet/minecraft/network/protocol/common/ClientboundCustomPayloadPacket;)V",
            at = @At("HEAD"))
    private void drt$channel(ClientboundCustomPayloadPacket p, CallbackInfo ci) {
        try {
            CustomPacketPayload payload = p.payload();
            boolean discarded = payload instanceof DiscardedPayload;
            if (!PayloadTap.shouldLog(discarded, Minecraft.getInstance().isSameThread())) return;
            String id = payload instanceof DiscardedPayload d
                    ? d.id().toString()
                    : payload.type().id().toString();
            Payload input = new Payload(id, !discarded);
            Minecraft.getInstance().execute(() -> Inputs.dispatch(input));
        } catch (Throwable t) {
            Failures.boundary("CustomPayloadMixin.drt$channel", t);
        }
    }
}
