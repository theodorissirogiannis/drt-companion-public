package com.drtheory.companion.feature.map.model;

/**
 * The clock of the full map that closed because the player started to move (pure): {@link #start} when it closes, {@link #sample} each
 * tick with whether a movement key is held, {@link #reopenDue} once the player has stood still for {@value #HOLD_MS} ms. The small map
 * the HUD draws meanwhile is {@value #FADED_PERCENT} % opaque. The clock is passed in.
 */
public final class MoveFade {

    /** How long the player must stand still before the full map reopens. */
    public static final long HOLD_MS = 2000L;
    /** The small map's opacity in percent. */
    public static final int FADED_PERCENT = 25;
    /** The small map's alpha (0-255): 25 %. */
    public static final int FADED_ALPHA = Math.round(255 * FADED_PERCENT / 100F);

    private boolean active;
    private long lastMoving;

    /** The map closed because the player moves: from now on {@link #reopenDue} can become true. */
    public void start(long now) {
        active = true;
        lastMoving = now;
    }

    /** One tick: whether a movement key is held now. */
    public void sample(boolean keyHeld, long now) {
        if (active && keyHeld) lastMoving = now;
    }

    public boolean active() {
        return active;
    }

    /** Whether the full map is to reopen: it closed because of movement and no movement key was held for {@value #HOLD_MS} ms. */
    public boolean reopenDue(long now) {
        return active && now - lastMoving >= HOLD_MS;
    }

    /** Forgets the closed map (it reopened, or another screen took over). */
    public void reset() {
        active = false;
    }
}
