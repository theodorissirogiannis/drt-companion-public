package com.drtheory.companion.platform;

/**
 * When {@code CustomPayloadMixin} reports a plugin-channel payload. {@code handleCustomPayload} is entered once for a
 * payload the client has no codec for ({@code DiscardedPayload}: it returns before the hop to the main thread), but
 * twice for a decoded one such as {@code minecraft:brand}: first on the network thread, where
 * {@code PacketUtils.ensureRunningOnSameThread} (or Fabric API's own {@code scheduleIfPossible}) queues the packet and
 * throws, then again on the main thread when the queued packet runs. Fabric API consumes some decoded payloads (the
 * {@code minecraft:register} and {@code minecraft:unregister} channel lists) on the network thread without ever
 * rescheduling them, so the main-thread entry does not exist for those. The network thread is the only entry every
 * payload has, so the first entry of each payload is the one counted. A decoded payload never enters on the main
 * thread first: packets are read by Netty (also for an integrated server's local channel) and only the rescheduled
 * copy runs on the main thread.
 */
public final class PayloadTap {

    private PayloadTap() {}

    /**
     * @param discarded the payload is a {@code DiscardedPayload}: this entry is its only one
     * @param onMainThread the entry runs on the main thread
     * @return true for the one entry of this payload that should be logged: a discarded payload's only entry, or a
     *     decoded payload's first (network thread) one
     */
    public static boolean shouldLog(boolean discarded, boolean onMainThread) {
        return discarded || !onMainThread;
    }
}
