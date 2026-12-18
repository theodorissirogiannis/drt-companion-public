package com.drtheory.companion.platform.input;

import net.minecraft.network.protocol.Packet;

/** A packet the client is about to send; a handler that consumes it cancels the send. */
public record Outbound(Packet<?> packet) {}
