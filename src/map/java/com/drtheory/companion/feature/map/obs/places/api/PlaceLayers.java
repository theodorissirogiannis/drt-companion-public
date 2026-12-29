package com.drtheory.companion.feature.map.obs.places.api;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.feature.map.obs.api.MapLayer;
import com.drtheory.companion.feature.map.obs.api.ObsCategory;
import com.drtheory.companion.feature.map.obs.live.api.LivePlayer;
import com.drtheory.companion.feature.map.obs.places.Beacons;
import com.drtheory.companion.feature.map.obs.places.MapBeaconOverlay;
import com.drtheory.companion.feature.map.obs.places.MapPoiOverlay;
import com.drtheory.companion.feature.map.obs.places.MapVillageOverlay;
import com.drtheory.companion.feature.map.obs.places.NpcObserver;
import com.drtheory.companion.feature.map.obs.places.NpcSet;
import com.drtheory.companion.feature.map.obs.places.PlaceObs;
import com.drtheory.companion.feature.map.obs.places.PoiEditor;
import com.drtheory.companion.feature.map.obs.places.Pois;
import com.drtheory.companion.feature.map.obs.places.VillageBuildings;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** The entry point of the places for the map: the layers of the points of interest, the beacons and the village names. */
public final class PlaceLayers {

    public static List<MapLayer> layers() {
        return List.of(MapPoiOverlay.INSTANCE, MapBeaconOverlay.INSTANCE, MapVillageOverlay.INSTANCE);
    }

    /** Opens the dialog for a new point of interest at a spot of a dungeon map. */
    public static void addPoi(Screen parent, String world, int x, int y, int z) {
        PoiEditor.open(parent, world, x, y, z);
    }

    /** Registers the point editor's dialog in the screen context. */
    public static void register(ModuleContext ctx) {
        PoiEditor.register(ctx);
    }

    /** The NPCs with the village buildings, then the beacons with the points of interest (see {@link ObsCategory}). */
    public static List<ObsCategory> categories() {
        return List.of(PlaceObs.BUILDINGS, PlaceObs.MARKS);
    }

    /** Whether a world takes hand-placed points of interest. */
    public static boolean poisAllowed(String world) {
        return Pois.allowed(world);
    }

    /** The NPCs known in a world (remembered and bundled) that no live NPC stands for. */
    public static List<Npc> knownNpcsWithoutLive(String world, List<LivePlayer> live) {
        return NpcSet.withoutLive(NpcObserver.known(world), live);
    }

    /** One tick of the conquest-map beacon reading. */
    public static void tickBeacons(Minecraft mc, String world, String worldDim) {
        Beacons.tick(mc, world, worldDim);
    }

    /** Writes the village buildings of every world that changed. */
    public static void saveVillages() {
        VillageBuildings.saveAll();
    }

    private PlaceLayers() {}
}
