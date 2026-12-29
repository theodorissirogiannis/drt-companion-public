package com.drtheory.companion.feature.map.obs.places;

import com.drtheory.companion.core.io.Gsons;
import com.drtheory.companion.core.io.JsonStore;
import com.drtheory.companion.core.io.Schema;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * The buildings of one guild village: {@code map/observations/village-<slug>/buildings.json}, {@code {"version":1,"buildings":[{name, npc, x, y, z}]}}.
 * One row per building name (per spot for a building that can stand more than once): its position is where its best-ranked key NPC ({@link VillageBuildingTable}) was seen, {@code npc} that NPC. A village's
 * layout differs per guild, so a row only ever comes from NPCs seen in that village. Pure of Minecraft types; a file that cannot be parsed is kept as
 * {@code .bad-<epoch>} and loads as empty.
 */
public final class VillageBuildingStore {

    public static final int VERSION = 1;

    public static final Schema SCHEMA = Schema.of(VERSION);

    /** A building learned in a village: DR's name, the NPC it was placed by and that NPC's position. */
    public record Building(String name, String npc, double x, double y, double z) {}

    /** Sightings of one NPC name closer than this many blocks to a row of a {@link VillageBuildingTable#multiple} building are the same building. */
    static final double SAME_SPOT = 12;

    /** A sighting that moves a known building by less than this many blocks changes nothing (an NPC idles on the spot). */
    static final double MOVE_EPS = 0.5;

    /**
     * Records an NPC sighting in the list: a key NPC of a building places it, or moves it when it is the same NPC (or a better-ranked one than the
     * one that placed it). Returns whether the list changed.
     */
    public static boolean apply(
            List<Building> list, VillageBuildingTable table, String npcName, double x, double y, double z) {
        VillageBuildingTable.Match m = table.of(npcName);
        if (m == null) return false;
        boolean multiple = table.multiple(m.building());
        for (int i = 0; i < list.size(); i++) {
            Building b = list.get(i);
            if (!b.name().equals(m.building())) continue;
            // a building that can stand twice: a row is this NPC's own spot; the same name farther away is another
            // building
            if (multiple && !(b.npc().equalsIgnoreCase(npcName.trim()) && Math.hypot(b.x() - x, b.z() - z) < SAME_SPOT))
                continue;
            VillageBuildingTable.Match old = table.of(b.npc());
            int oldRank = old == null || !old.building().equals(b.name()) ? Integer.MAX_VALUE : old.rank();
            boolean same = b.npc().equalsIgnoreCase(npcName.trim());
            if (m.rank() > oldRank || (m.rank() == oldRank && !same)) return false;
            if (same && Math.hypot(b.x() - x, b.z() - z) < MOVE_EPS && Math.abs(b.y() - y) < MOVE_EPS) return false;
            list.set(i, new Building(m.building(), npcName.trim(), x, y, z));
            return true;
        }
        list.add(new Building(m.building(), npcName.trim(), x, y, z));
        return true;
    }

    /** A building row is only judged against NPCs within this many blocks of the player (all of them are tracked at that range). */
    public static final double CHECK_RANGE = 32;

    /** A live NPC as {@link #vanished} sees it: its plate name and position. */
    public record Seen(String name, double x, double z) {}

    /**
     * The rows that look gone: the player stands within {@link #CHECK_RANGE} blocks of the row, and none of the NPCs in view that bears the
     * row's NPC name is within {@link #SAME_SPOT} blocks of it. A tier upgrade rebuilds the village, so a building's NPC leaves its old spot
     * (and a building that stands twice cannot tell the old spot from the new one by name). The caller drops a row only after several
     * polls in a row ({@code VillageBuildings}).
     */
    public static List<Building> vanished(List<Building> list, List<Seen> npcs, double px, double pz) {
        List<Building> out = new ArrayList<>();
        for (Building b : list) {
            if (Math.hypot(b.x() - px, b.z() - pz) > CHECK_RANGE) continue;
            boolean there = false;
            for (Seen n : npcs)
                if (n.name().trim().equalsIgnoreCase(b.npc().trim())
                        && Math.hypot(b.x() - n.x(), b.z() - n.z()) < SAME_SPOT) {
                    there = true;
                    break;
                }
            if (!there) out.add(b);
        }
        return out;
    }

    public static String toJson(List<Building> buildings) {
        JsonObject root = SCHEMA.header();
        JsonArray a = new JsonArray();
        for (Building b : buildings) {
            JsonObject o = new JsonObject();
            o.addProperty("name", b.name());
            o.addProperty("npc", b.npc());
            o.addProperty("x", b.x());
            o.addProperty("y", b.y());
            o.addProperty("z", b.z());
            a.add(o);
        }
        root.add("buildings", a);
        return Gsons.PRETTY.toJson(root) + "\n";
    }

    /** Parses the text; throws {@link RuntimeException} when it is not a buildings file. Rows without a name or position are skipped. */
    public static List<Building> parse(String text) {
        List<Building> out = new ArrayList<>();
        for (JsonElement e : JsonParser.parseString(text).getAsJsonObject().getAsJsonArray("buildings")) {
            try {
                JsonObject o = e.getAsJsonObject();
                if (!o.has("name") || !o.has("x") || !o.has("z")) continue;
                out.add(new Building(
                        o.get("name").getAsString(),
                        o.has("npc") ? o.get("npc").getAsString() : "",
                        o.get("x").getAsDouble(),
                        o.has("y") ? o.get("y").getAsDouble() : 0,
                        o.get("z").getAsDouble()));
            } catch (RuntimeException skip) {
                // one broken row does not lose the others
            }
        }
        return out;
    }

    private static final JsonStore<List<Building>> STORE = JsonStore.of(
                    VillageBuildingStore::parse, VillageBuildingStore::toJson, ArrayList::new)
            .versioned(SCHEMA);

    /** The buildings in the file; empty when it is missing or damaged (a damaged one is kept as {@code .bad-<epoch>}). */
    public static List<Building> load(File f) {
        return STORE.load(f);
    }

    public static void save(File f, List<Building> buildings) {
        STORE.save(f, buildings); // a failed write is retried by the next change
    }

    private VillageBuildingStore() {}
}
