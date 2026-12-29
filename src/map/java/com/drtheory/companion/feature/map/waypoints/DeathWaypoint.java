package com.drtheory.companion.feature.map.waypoints;

import com.drtheory.companion.core.domain.DrWorlds;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The death waypoint (pure): made where the player died, drawn with a skeleton skull, only the latest one kept, removed within
 * {@link WaypointBook#REACHED} blocks once the player has been farther away since the death (and never while a spectator), or by hand, never by time, never made in a dungeon or conquest. It is an ordinary entry of
 * {@code waypoints.json} with {@code "kind":"death"} ({@link WaypointFile}), so it survives a relog.
 */
final class DeathWaypoint {

    /** The name it is listed and drawn under. */
    public static final String NAME = "Death point";

    /**
     * Whether a death makes a waypoint and under which map world.
     *
     * @param create the setting is on and the death was not in a dungeon or conquest
     * @param world the map world to file it under; null when the world is not known (it then shows in every world)
     */
    public record Decision(boolean create, @Nullable String world) {}

    /**
     * @param on the {@code deathWaypoint} setting
     * @param world the map world the mod resolved, or null; {@code drawWorld} the position-based one, or null
     * @param dimension the dimension id the player died in
     */
    public static Decision decide(
            boolean on, @Nullable String world, @Nullable String drawWorld, @Nullable String dimension) {
        if (!on || DrWorlds.isDungeonDimension(dimension) || DrWorlds.isConquestDimension(dimension))
            return new Decision(false, null);
        String w = world != null ? world : drawWorld;
        if (MapWorld.isInstance(w)) return new Decision(false, null);
        return new Decision(true, w);
    }

    /** The waypoint for a death at this spot. */
    public static WorldCatalog.Place at(double x, double y, double z, @Nullable String world) {
        return new WorldCatalog.Place(
                NAME,
                0,
                (int) Math.floor(x),
                (int) Math.floor(y),
                (int) Math.floor(z),
                world,
                0,
                WorldCatalog.Place.DEATH);
    }

    /** The list with any earlier death waypoint taken out and this one added last: only the latest death is kept. */
    public static List<WorldCatalog.Place> replacing(List<WorldCatalog.Place> places, WorldCatalog.Place death) {
        List<WorldCatalog.Place> out = new ArrayList<>();
        for (WorldCatalog.Place p : places) if (!p.isDeath()) out.add(p);
        out.add(death);
        return out;
    }

    /** Straight-line distance from a spot to a waypoint (horizontal when its height is not known). */
    public static double distance(double px, double py, double pz, WorldCatalog.Place p) {
        double dx = p.x() + 0.5 - px, dz = p.z() + 0.5 - pz;
        double dy = p.y() == null ? 0 : p.y() - py;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** The waypoints the player has reached (within {@code reach} blocks) among those that show in {@code world}. */
    public static List<WorldCatalog.Place> reached(
            List<WorldCatalog.Place> places, double px, double py, double pz, @Nullable String world, double reach) {
        List<WorldCatalog.Place> out = new ArrayList<>();
        for (WorldCatalog.Place p : places) if (p.shownIn(world) && distance(px, py, pz, p) <= reach) out.add(p);
        return out;
    }

    /** Identifies a waypoint in the armed set. */
    public static String key(WorldCatalog.Place p) {
        return p.name() + "|" + p.x() + "|" + p.y() + "|" + p.z() + "|" + p.world();
    }

    /**
     * The waypoints a tick removes by reaching them. An ordinary one is removed within {@code reach} as before. A death waypoint is
     * removed only once the player has been farther than {@code reach} from it at some earlier tick ({@code armed} holds those, and
     * is updated here), and never while the player is a spectator: DR keeps a dead player in spectator mode on the death spot for a
     * few seconds, which is not a return to it.
     */
    public static List<WorldCatalog.Place> removable(
            List<WorldCatalog.Place> places,
            double px,
            double py,
            double pz,
            @Nullable String world,
            double reach,
            boolean spectator,
            Set<String> armed) {
        List<WorldCatalog.Place> out = new ArrayList<>();
        for (WorldCatalog.Place p : places) {
            if (!p.shownIn(world)) continue;
            boolean near = distance(px, py, pz, p) <= reach;
            if (!p.isDeath()) {
                if (near && !p.keep()) out.add(p); // a pinned waypoint stays
                continue;
            }
            if (!near) armed.add(key(p));
            else if (!spectator && armed.contains(key(p))) out.add(p);
        }
        return out;
    }

    private DeathWaypoint() {}
}
