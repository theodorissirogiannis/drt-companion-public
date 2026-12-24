package com.drtheory.companion.feature.map;

import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.feature.map.markers.MarkerGroup;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * What the map offers and draws per kind of world, as one table (the owner's rules): the MARKERS rows, the MINIMAP switches and layers, and
 * the Regions button. {@code MarkerMenu}, the MINIMAP menu, the overlays, the minimap and {@code GuiMap} all ask here; the global config
 * switches stay as they are (a switch that does not apply to a world is neither offered nor drawn there, and keeps its value for the others).
 * <ul>
 * <li>Andalucia: everything except Beacons and Points of interest.</li>
 * <li>Avalon City: as Andalucia, minus Altars and Dungeons.</li>
 * <li>Weferi Island: NPCs, Mobs, Elites, Chests; minimap NPCs, Mobs, Chests; no Regions button.</li>
 * <li>Dungeon maps ({@code dungeon-*}): Points of interest, Mobs, Elites, Named Elites; minimap Points of interest and Mobs; no Regions button.</li>
 * <li>Conquest maps ({@code conquest-*}): Beacons; minimap Players and Beacons; no Regions button.</li>
 * <li>Guild village maps ({@code village-*}): MARKERS: NPCs; minimap Players and NPCs; no Regions button. The village's building names are always drawn.</li>
 * </ul>
 * Also the split of the instance maps into the three drop-down chips ("Dungeons", "Conquest", "Villages"). Pure (no Minecraft types).
 */
public final class WorldOptions {

    public enum Kind {
        ANDALUCIA,
        AVALON,
        DUNGEON,
        CONQUEST,
        WEFERI,
        VILLAGE
    }

    /** The ids of the minimap's switches ({@code MiniMapConfig.Flag#id}); tested to exist there. */
    public static final String MM_MOBS = "mobs",
            MM_ELITES = "elites",
            MM_PLAYERS = "players",
            MM_NPCS = "npcs",
            MM_ORES = "ores",
            MM_CHESTS = "chests",
            MM_PONDS = "ponds",
            MM_POIS = "pois",
            MM_BEACONS = "beacons";

    private static final Set<MarkerGroup> ANDALUCIA_GROUPS =
            EnumSet.complementOf(EnumSet.of(MarkerGroup.POIS, MarkerGroup.BEACONS));
    private static final Set<MarkerGroup> AVALON_GROUPS = EnumSet.complementOf(EnumSet.of(
            MarkerGroup.POIS, MarkerGroup.BEACONS, MarkerGroup.ALTARS, MarkerGroup.DUNGEONS, MarkerGroup.CONQUESTS));
    private static final Set<String> OVERWORLD_MINIMAP =
            Set.of(MM_MOBS, MM_ELITES, MM_PLAYERS, MM_NPCS, MM_ORES, MM_CHESTS, MM_PONDS);

    private static final Map<Kind, Set<MarkerGroup>> GROUPS = new EnumMap<>(Kind.class);
    private static final Map<Kind, Set<String>> MINIMAP = new EnumMap<>(Kind.class);

    static {
        GROUPS.put(Kind.ANDALUCIA, ANDALUCIA_GROUPS);
        GROUPS.put(Kind.AVALON, AVALON_GROUPS);
        GROUPS.put(
                Kind.DUNGEON,
                EnumSet.of(MarkerGroup.POIS, MarkerGroup.MOBS, MarkerGroup.ELITES, MarkerGroup.NAMED_ELITES));
        GROUPS.put(Kind.CONQUEST, EnumSet.of(MarkerGroup.BEACONS));
        GROUPS.put(Kind.VILLAGE, EnumSet.of(MarkerGroup.NPCS));
        GROUPS.put(Kind.WEFERI, EnumSet.of(MarkerGroup.NPCS, MarkerGroup.MOBS, MarkerGroup.ELITES, MarkerGroup.CHESTS));
        MINIMAP.put(Kind.WEFERI, Set.of(MM_NPCS, MM_MOBS, MM_ELITES, MM_PLAYERS, MM_CHESTS));
        MINIMAP.put(Kind.ANDALUCIA, OVERWORLD_MINIMAP);
        MINIMAP.put(Kind.AVALON, OVERWORLD_MINIMAP);
        MINIMAP.put(Kind.DUNGEON, Set.of(MM_POIS, MM_MOBS, MM_ELITES, MM_PLAYERS));
        MINIMAP.put(Kind.CONQUEST, Set.of(MM_PLAYERS, MM_BEACONS));
        MINIMAP.put(Kind.VILLAGE, Set.of(MM_PLAYERS, MM_NPCS));
    }

    /** The kind of a world id; null (no world) counts as Andalucia. */
    public static Kind kind(String world) {
        if (MapWorld.isDungeon(world)) return Kind.DUNGEON;
        if (MapWorld.isConquest(world)) return Kind.CONQUEST;
        if (MapWorld.isVillage(world)) return Kind.VILLAGE;
        if (MapWorld.WEFERI.equals(world)) return Kind.WEFERI;
        return MapWorld.AVALON.equals(world) ? Kind.AVALON : Kind.ANDALUCIA;
    }

    /** Whether the MARKERS menu offers the group in this world, and whether the map draws it there. */
    public static boolean allows(String world, MarkerGroup g) {
        return GROUPS.get(kind(world)).contains(g);
    }

    /** The marker groups of a world. */
    public static Set<MarkerGroup> groups(String world) {
        return Collections.unmodifiableSet(GROUPS.get(kind(world)));
    }

    /** Whether the MINIMAP menu offers the switch (by {@code MiniMapConfig.Flag#id}) in this world, and whether the minimap draws that family there. */
    public static boolean minimapAllows(String world, String flagId) {
        return MINIMAP.get(kind(world)).contains(flagId);
    }

    /** The minimap switch ids of a world. */
    public static Set<String> minimapFlags(String world) {
        return Collections.unmodifiableSet(MINIMAP.get(kind(world)));
    }

    /** Whether the Regions button (and the region outlines it switches) exists in this world: the overworld maps only. */
    public static boolean regionsButton(String world) {
        Kind k = kind(world);
        return k == Kind.ANDALUCIA || k == Kind.AVALON || k == Kind.WEFERI; // Weferi Island's regions are baked
    }

    // ------------------------------------------------------------------ the two instance chips

    /** The dungeon maps of a list of instance worlds, in order. */
    public static List<String> dungeonMaps(List<String> instances) {
        return only(instances, MapWorld::isDungeon);
    }

    /** The conquest maps of a list of instance worlds, in order. */
    public static List<String> conquestMaps(List<String> instances) {
        return only(instances, MapWorld::isConquest);
    }

    /** The guild village maps of a list of instance worlds, in order. */
    public static List<String> villageMaps(List<String> instances) {
        return only(instances, MapWorld::isVillage);
    }

    private static List<String> only(List<String> in, Predicate<String> p) {
        List<String> out = new ArrayList<>();
        for (String w : in) if (p.test(w)) out.add(w);
        return out;
    }

    /**
     * A chip's text: the drop-down's name ("Dungeons" / "Conquest") with a ▾, or the viewed map's own name when it is one of this chip's maps; null
     * when the chip has no maps (it is hidden).
     */
    public static String chipLabel(Kind chip, List<String> maps, String viewedWorld, Function<String, String> label) {
        if (maps.isEmpty()) return null;
        boolean here = kind(viewedWorld) == chip;
        return (here
                        ? label.apply(viewedWorld)
                        : chip == Kind.CONQUEST ? "Conquest" : chip == Kind.VILLAGE ? "Villages" : "Dungeons")
                + " ▾";
    }

    private WorldOptions() {}
}
