package com.drtheory.companion.feature.hud;

import net.minecraft.world.entity.Entity;

/** The mobs the player hit lately, as the mob health frame and the nameplate bars ask for them; the kill tracker supplies the answers. */
public final class RecentHits {

    /** Where the hits are remembered. */
    public interface Source {
        /** The mob hit most recently, if within {@code withinMs}, else null. */
        Entity lastTarget(long withinMs);

        /** Whether this entity was hit (melee or a projectile of the player's) within the last {@code withinMs}. */
        boolean within(Entity e, long withinMs);
    }

    private static volatile Source source = new Source() {
        @Override
        public Entity lastTarget(long withinMs) {
            return null;
        }

        @Override
        public boolean within(Entity e, long withinMs) {
            return false;
        }
    };

    /** Installs the source (the composition root). */
    public static void source(Source s) {
        source = s;
        installed = true;
    }

    private static boolean installed;

    /** Whether a source was installed (the wiring test). */
    public static boolean hasSource() {
        return installed;
    }

    public static Entity lastTarget(long withinMs) {
        return source.lastTarget(withinMs);
    }

    public static boolean within(Entity e, long withinMs) {
        return source.within(e, withinMs);
    }

    private RecentHits() {}
}
