package com.drtheory.companion.platform.input;

/**
 * A plugin-channel payload (never its contents).
 *
 * @param id the channel id
 * @param decoded the client has a codec for it (a vanilla channel such as {@code minecraft:brand}); false for a
 *     discarded payload (every plugin channel)
 */
public record Payload(String id, boolean decoded) {}
