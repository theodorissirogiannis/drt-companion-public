package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.obs.places.api.PlaceLayers;
import com.drtheory.companion.feature.map.waypoints.api.Waypoints;
import com.drtheory.companion.platform.session.Session;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** What the map screen does on a click beyond moving the view: waypoints, the clipboard and the point-of-interest dialog. */
final class MapActions {

    private MapActions() {}

    /** Sets a waypoint at the point ({@code y} null when the height there is not known); a kept one is never removed on reaching it (an existing one at the spot becomes kept). */
    static void placeWaypoint(int bx, Integer y, int bz, boolean keep) {
        WorldCatalog.Place p = new WorldCatalog.Place("Map point", 0, bx, y, bz);
        if (keep) Waypoints.setKeep(p, true);
        else if (!Waypoints.isActive(p)) Waypoints.toggle(p);
        Session.chat((keep ? "Permanent waypoint set at §f" : "Waypoint set at §f")
                + Waypoints.coords(p)
                + (Settings.MODULE_WIKI.get() ? "" : "§7 (turn the Wiki module on to see it)"));
    }

    static void copy(Minecraft mc, String text) {
        mc.keyboardHandler.setClipboard(text);
        Session.chat("Copied §f" + text);
    }

    /** Right-click on a dungeon map: the dialog for a new point of interest at that spot (the floor height shown there, else the player's). */
    static void addPoi(Minecraft mc, Screen parent, String world, int bx, Integer floorY, int bz) {
        Integer y = floorY;
        if (y == null) y = mc.player != null && world.equals(MapModule.drawWorld()) ? mc.player.getBlockY() : 0;
        PlaceLayers.addPoi(parent, world, bx, y, bz);
    }
}
