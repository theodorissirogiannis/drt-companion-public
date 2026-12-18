package com.drtheory.companion.platform.input;

/**
 * A sound the server played.
 *
 * @param id the sound event's location
 * @param x where (the emitting entity's position for an entity sound)
 * @param y where
 * @param z where
 * @param volume as sent
 * @param pitch as sent
 * @param entityId the emitting entity's id, -1 for a positional sound
 */
public record SoundHeard(String id, double x, double y, double z, float volume, float pitch, int entityId) {}
