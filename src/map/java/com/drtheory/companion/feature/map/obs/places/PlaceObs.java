package com.drtheory.companion.feature.map.obs.places;

import com.drtheory.companion.api.v0.TickGate;
import com.drtheory.companion.core.io.Schema;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.obs.api.ObsCategory;
import java.util.List;
import java.util.Map;

/** The places' parts of the map's observation lifecycle: the NPCs with the village buildings, and the beacons with the points of interest. */
public final class PlaceObs {

    private static final int NPC_ORDER = 180;

    /** The key NPCs and the village buildings they place: the save tick, the saves and the NPC pack file. */
    public static final ObsCategory BUILDINGS = new ObsCategory() {
        @Override
        public Map<String, Schema> packFiles() {
            return Map.of("npcs.json", NpcStore.SCHEMA);
        }

        @Override
        public List<Tick> ticks() {
            return List.of(new Tick(
                    "npc-observer", NPC_ORDER, TickGate.SAMPLING, MapPerfKeys.OBS_SAVE.id(), NpcObserver::tick));
        }

        @Override
        public void saveNow(String world) {
            NpcObserver.saveNow(world);
            VillageBuildings.saveNow(world);
        }
    };

    /** The conquest beacons and the dungeon points of interest: loaded and written before an export, and their pack files. */
    public static final ObsCategory MARKS = new ObsCategory() {
        @Override
        public Map<String, Schema> packFiles() {
            return Map.of("pois.json", PoiStore.SCHEMA, "beacons.json", BeaconStore.SCHEMA);
        }

        @Override
        public void saveNow(String world) {
            Beacons.sync(world); // loaded, and the changed ones written before the export copies the file
            Pois.sync(world); // merges the pack's, saved before the export copies the file
        }
    };

    private PlaceObs() {}
}
