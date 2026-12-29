package com.drtheory.companion.feature.map.waypoints.api;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.core.domain.TextHover;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.feature.map.waypoints.WaypointBook;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleToLongFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;

/**
 * The entry point of the waypoint book for the rest of the map module and the features' layers: the active waypoints
 * (the player's, the death one, the events', the mod's own), the places other modules add, and what the map draws for
 * them. A thin facade over the book, which stays inside the feature.
 */
public final class Waypoints {

    // The book.

    public static boolean isActive(WorldCatalog.Place p) {
        return WaypointBook.isActive(p);
    }

    /** Turns a place on or off as a waypoint. */
    public static void toggle(WorldCatalog.Place p) {
        WaypointBook.toggle(p);
    }

    /** The place's coordinates as shown in chat and on the panel. */
    public static String coords(WorldCatalog.Place p) {
        return WaypointBook.coords(p);
    }

    public static void setKeep(WorldCatalog.Place p, boolean keep) {
        WaypointBook.setKeep(p, keep);
    }

    public static boolean isKept(WorldCatalog.Place p) {
        return WaypointBook.isKept(p);
    }

    public static void setHidden(WorldCatalog.Place p, boolean hidden) {
        WaypointBook.setHidden(p, hidden);
    }

    /** Gives a pinned waypoint another name; the waypoint as it is now, or null when none was renamed. */
    public static WorldCatalog.Place rename(WorldCatalog.Place p, String typed) {
        return WaypointBook.rename(p, typed);
    }

    /** The waypoints the map draws in a world. */
    public static List<WorldCatalog.Place> activeIn(String world) {
        return WaypointBook.activeIn(world);
    }

    /** The waypoints the panel lists, with the live rift and gateway ones. */
    public static List<WorldCatalog.Place> listedWithEvents() {
        return WaypointBook.listedWithEvents();
    }

    /** Removes a waypoint of the panel (an event's is dismissed, any other deleted). */
    public static void removeListed(WorldCatalog.Place p) {
        WaypointBook.removeListed(p);
    }

    /** The pinned waypoint nearest to a screen point within {@code reach} pixels, or null. */
    public static WorldCatalog.Place keptNear(
            String world, DoubleToLongFunction toX, DoubleToLongFunction toZ, int sx, int sy, int reach) {
        return WaypointBook.keptNear(world, toX, toZ, sx, sy, reach);
    }

    // What the other features set.

    /** The waypoints the mod sets itself (a conquest's beacons): drawn but never saved or listed. */
    public static void setAuto(List<WorldCatalog.Place> places) {
        WaypointBook.setAuto(places);
    }

    /** The death waypoint; whether it was set. */
    public static boolean setDeath(double x, double y, double z, String dimension) {
        return WaypointBook.setDeath(x, y, z, dimension);
    }

    /** The extra places other modules want drawn (the marked shops), asked every frame. */
    public static void extra(Supplier<List<WorldCatalog.Place>> source) {
        WaypointBook.extra(source);
    }

    /** What the owner of the extra places does to take one off, and how the map's menu names it. */
    public static void extraRemover(Consumer<WorldCatalog.Place> remover, Function<WorldCatalog.Place, String> label) {
        WaypointBook.extraRemover(remover, label);
    }

    public static void removeExtra(WorldCatalog.Place p) {
        WaypointBook.removeExtra(p);
    }

    public static String removeLabel(WorldCatalog.Place p) {
        return WaypointBook.removeLabel(p);
    }

    /** The extra place nearest to a screen point within {@code reach} pixels, or null. */
    public static WorldCatalog.Place extraNear(
            String world, DoubleToLongFunction toX, DoubleToLongFunction toZ, int sx, int sy, int reach) {
        return WaypointBook.extraNear(world, toX, toZ, sx, sy, reach);
    }

    // Time, chat and drawing.

    /** The client tick: removes the waypoints the player has reached. */
    public static void tick(Minecraft mc) {
        WaypointBook.tick(mc);
    }

    /** One conquest chat line: rift and gateway waypoints, tracked by their settings even with capture off. */
    public static void conquestChat(String clean, List<TextHover> hovers) {
        WaypointBook.conquestChat(clean, hovers);
    }

    /** On disconnect: forgets the live rift and gateway waypoints. */
    public static void resetEvents() {
        WaypointBook.resetEvents();
    }

    /** The waypoints over their places in the world: a full-frame canvas of the HUD's world layer. */
    public static UiContribution contribution() {
        return WaypointBook.contribution();
    }

    /** The death skull, centred on {@code (cx, cy)}. */
    public static void skull(Painter g, int cx, int cy, float scale) {
        WaypointBook.skull(g, cx, cy, scale);
    }

    private Waypoints() {}
}
