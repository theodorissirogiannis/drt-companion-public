package com.drtheory.companion.feature.map.obs.places;

import com.drtheory.companion.core.io.BundledJson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Which guild village building a guild NPC stands in: the bundled file {@code assets/drtcompanion/map/village-buildings.json}
 * ({@code {"version":1,"buildings":[{"name":"Weaponsmith","npcs":["Igor Smith"]}]}}), built from the village that has every building and from a recorded
 * mapping of the NPCs the debug sessions could not place (the storage NPCs, the Headquarters group). A building with {@code "multiple":true} can stand more than once in a village. The first NPC of a
 * building is its main one; a village learns a building's position from the best-ranked NPC of it seen there. DR's own names are used as they are. Pure.
 */
public final class VillageBuildingTable {

    public static final String RESOURCE = "/assets/drtcompanion/map/village-buildings.json";

    /** The building an NPC belongs to and the NPC's rank in it (0 = the main NPC). */
    public record Match(String building, int rank) {}

    private final Map<String, Match> byNpc;
    private final List<String> buildings;
    private final Set<String> multiple;

    private VillageBuildingTable(Map<String, Match> byNpc, List<String> buildings, Set<String> multiple) {
        this.byNpc = byNpc;
        this.buildings = buildings;
        this.multiple = multiple;
    }

    private static String key(String npc) {
        return npc.trim().toLowerCase(Locale.ROOT);
    }

    /** Reads the table's JSON; an NPC listed twice keeps its first building, a damaged entry is skipped. */
    public static VillageBuildingTable parse(String json) {
        Map<String, Match> m = new HashMap<>();
        List<String> names = new ArrayList<>();
        Set<String> multi = new HashSet<>();
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        if (o.has("buildings"))
            for (JsonElement e : o.getAsJsonArray("buildings")) {
                try {
                    JsonObject b = e.getAsJsonObject();
                    String name = b.get("name").getAsString().trim();
                    if (name.isEmpty()) continue;
                    names.add(name);
                    if (b.has("multiple") && b.get("multiple").getAsBoolean()) multi.add(name);
                    int rank = 0;
                    for (JsonElement n : b.getAsJsonArray("npcs"))
                        m.putIfAbsent(key(n.getAsString()), new Match(name, rank++));
                } catch (RuntimeException skip) {
                    // one broken entry does not lose the others
                }
            }
        return new VillageBuildingTable(m, names, multi);
    }

    private static volatile VillageBuildingTable bundled;

    /** The bundled table (read once; empty when the resource is missing or damaged). */
    public static VillageBuildingTable bundled() {
        VillageBuildingTable t = bundled;
        if (t == null) {
            t = BundledJson.read(
                    RESOURCE, VillageBuildingTable::parse, new VillageBuildingTable(Map.of(), List.of(), Set.of()));
            bundled = t;
        }
        return t;
    }

    /** The building of an NPC (by its plate name), or null when the NPC is no key NPC of a building. */
    public Match of(String npcName) {
        return npcName == null ? null : byNpc.get(key(npcName));
    }

    /** The building names, in file order. */
    public List<String> buildings() {
        return List.copyOf(buildings);
    }

    /** Whether a village can have several of this building (a storage yard built twice has its key NPC twice): one row per NPC spot. */
    public boolean multiple(String building) {
        return multiple.contains(building);
    }

    /** The number of NPCs the table knows. */
    public int npcCount() {
        return byNpc.size();
    }
}
