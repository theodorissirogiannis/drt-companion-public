package com.drtheory.companion.platform.input;

/**
 * An entity animation the server sent: an arm swing ({@code 0} main hand, {@code 3} off hand), a hurt flash, the crit sparks
 * on a target ({@code 4} critical hit, {@code 5} magic critical hit) and the like. The client gets the swings of other
 * players only, never its own.
 *
 * @param entityId the animated entity
 * @param action the packet's action id
 */
public record EntityAnimated(int entityId, int action) {}
