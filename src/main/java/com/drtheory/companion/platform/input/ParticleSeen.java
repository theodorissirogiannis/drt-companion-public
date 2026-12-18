package com.drtheory.companion.platform.input;

import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.Identifier;

/**
 * A particle burst the server sent.
 *
 * @param type the particle type's path ({@code happy_villager}, {@code witch}, ...)
 * @param x where
 * @param y where
 * @param z where
 * @param count how many particles
 * @param colour "#rrggbb" for a tinted particle (entity_effect, effect, dust), else null
 * @param atMillis when the packet was handled (wall clock)
 */
public record ParticleSeen(String type, double x, double y, double z, int count, String colour, long atMillis) {

    /** The record for a packet, or null when its particle type is not registered. */
    public static ParticleSeen of(ClientboundLevelParticlesPacket p) {
        Identifier id = BuiltInRegistries.PARTICLE_TYPE.getKey(p.particle().getType());
        if (id == null) return null;
        return new ParticleSeen(
                id.getPath(), p.x(), p.y(), p.z(), p.count(), colour(p.particle()), System.currentTimeMillis());
    }

    /** The colour of a tinted particle as "#rrggbb", null for the rest: logged so a capture can tell purple effects apart. */
    static String colour(ParticleOptions o) {
        float r, g, b;
        if (o instanceof ColorParticleOption c) {
            r = c.getRed();
            g = c.getGreen();
            b = c.getBlue();
        } else if (o instanceof DustParticleOptions d) {
            r = d.getColor().x();
            g = d.getColor().y();
            b = d.getColor().z();
        } else {
            return null;
        }
        return String.format("#%02x%02x%02x", Math.round(r * 255), Math.round(g * 255), Math.round(b * 255));
    }
}
