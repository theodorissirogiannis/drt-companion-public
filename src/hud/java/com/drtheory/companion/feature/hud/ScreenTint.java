package com.drtheory.companion.feature.hud;

import org.jspecify.annotations.Nullable;

/**
 * The colour and strength of the screen-edge tint (pure): yellow below 30 % HP, red and gently pulsing below 10 % (all four
 * edges), and a faint steady green glow at the bottom edge below 20 % energy that deepens as energy falls. HP wins
 * when both are low.
 */
public final class ScreenTint {

    /** Below this fraction of HP the tint starts; red below {@link #CRITICAL}. */
    static final float LOW = 0.3F, CRITICAL = 0.1F;
    /** Below this fraction of energy the green glow starts. */
    static final float ENERGY_LOW = 0.2F;

    static final int YELLOW = 0xEAB308, RED = 0xDC2626, GREEN = 0x22C55E;
    /** The green's alpha at 20 % energy and at 0 %. */
    static final int GREEN_MIN_ALPHA = 0x10, GREEN_MAX_ALPHA = 0x30;

    /**
     * {@code rgb} without alpha; {@code maxAlpha} is the alpha of the outermost band; {@code bottomOnly} draws just the
     * bottom edge instead of all four.
     */
    public record Tint(int rgb, int maxAlpha, boolean bottomOnly) {}

    /**
     * The tint to draw, or null for none. {@code hp} and {@code energy} are fractions; a switch that is off takes its
     * tint out ({@code hpOn} is the existing low-HP setting, {@code energyOn} the low-energy one).
     */
    public static @Nullable Tint pick(boolean hpOn, float hp, boolean energyOn, float energy, long nowMs) {
        if (hpOn && hp < LOW) {
            boolean critical = hp < CRITICAL;
            float pulse = critical ? 0.75F + 0.25F * (float) Math.sin(nowMs / 250.0) : 1F;
            return new Tint(critical ? RED : YELLOW, (int) ((critical ? 0x70 : 0x48) * pulse), false);
        }
        if (energyOn && energy < ENERGY_LOW) return new Tint(GREEN, greenAlpha(energy), true);
        return null;
    }

    /** Deepens linearly from {@link #GREEN_MIN_ALPHA} at 20 % to {@link #GREEN_MAX_ALPHA} at 0 % energy. */
    static int greenAlpha(float energy) {
        float depth = Math.max(0F, Math.min(1F, (ENERGY_LOW - energy) / ENERGY_LOW));
        return Math.round(GREEN_MIN_ALPHA + (GREEN_MAX_ALPHA - GREEN_MIN_ALPHA) * depth);
    }

    private ScreenTint() {}
}
