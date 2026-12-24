package com.drtheory.companion.feature.map.markers;

import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.obs.ChestSet;
import com.drtheory.companion.feature.map.obs.OreTypes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/**
 * The rows of the fullscreen map's MARKERS menu, as the owner's webapp lays it out (markerToggleControl.js): flat rows first
 * (Hearthstones and NPCs; Teleport Books are gone from the game, so they have no row), then parent rows with a flyout of children
 * (Dungeons by name, Chests as a tier x type grid, Mobs / Elites / Outposts / Rifts / Altars / Named Elites by tier, Ponds by fish,
 * Ores by ore). A child is a leaf switch of {@link MarkerFilter}. A parent's box is tri-state ({@link #state}): all children on is
 * checked, some is indeterminate, none is unchecked; clicking it switches all children ({@link #toggleParent}); a child click goes
 * through {@link #toggleLeaf}, which also turns a switched-off group back on. Pure (no Minecraft types); persistence goes through
 * the {@link Persist} the caller passes.
 */
public final class MarkerMenu {

    public enum Layout {
        FLAT,
        LIST,
        GRID
    }

    /** One checkbox under a parent: the filter leaf key, its label, its tier (0 = none; tints it) and an icon hint ("" = the group's own). */
    public record Leaf(String key, String label, int tier, String icon) {}

    /** One row of the popover. {@code leaves} is empty for a flat row (its box is the group switch). */
    public record Row(MarkerGroup group, String label, Layout layout, List<Leaf> leaves) {
        public boolean flat() {
            return layout == Layout.FLAT;
        }
    }

    public enum Tri {
        OFF,
        PARTIAL,
        ON
    }

    /** Where a change is saved. */
    public interface Persist {
        void group(MarkerGroup g, boolean on);

        void leaf(String key, boolean on);
    }

    /** The mod's ponds: the fish the observed ponds hold, by tier. */
    private static final List<String> FISH = List.of("Sardine", "Herring", "Cod", "Tuna", "Swordfish");
    /** The ten DR ores in the menu's order (tier, plain block's name first): the type of each. */
    private static final List<String> ORE_ORDER = List.of(
            "Coal Ore",
            "Copper Ore",
            "Emerald Ore",
            "Tin Ore",
            "Amethyst Ore",
            "Iron Ore",
            "Lapis Lazuli Ore",
            "Mithril Ore",
            "Hellstar Ore",
            "Orichalcum Ore");

    private static final int[] CHEST_COLOURS = {0x22C55E, 0xE5E7EB, 0xA855F7}; // food, normal, elite (the webapp's)

    /** A copy of {@link #CHEST_COLOURS}. */
    public static int[] chestColours() {
        return CHEST_COLOURS.clone();
    }
    /** The Miscellaneous chests' amber (their badge's colour). */
    public static final int CHEST_MISC_COLOUR = 0xF59E0B;
    /** The tier x type grid's leaves (the Miscellaneous row follows them). */
    public static final int CHEST_GRID_LEAVES = 15;

    /**
     * The menu's rows in the webapp's order.
     *
     * @param dungeonNames the dungeon names of the markers (any order, duplicates fine)
     */
    public static List<Row> rows(Collection<String> dungeonNames) {
        return rows(MapWorld.ANDALUCIA, dungeonNames);
    }

    /** The rows of the world's map: {@link #allRows} cut down to the groups {@link WorldOptions#allows} lets that world have. */
    public static List<Row> rows(String world, Collection<String> dungeonNames) {
        List<Row> out = new ArrayList<>();
        for (Row r : allRows(dungeonNames)) if (WorldOptions.allows(world, r.group())) out.add(r);
        return out;
    }

    private static List<Row> allRows(Collection<String> dungeonNames) {
        List<Row> out = new ArrayList<>();
        out.add(new Row(MarkerGroup.HEARTHSTONES, "Hearthstones", Layout.FLAT, List.of()));
        out.add(new Row(MarkerGroup.NPCS, "NPCs", Layout.FLAT, List.of()));
        out.add(new Row(
                MarkerGroup.POIS,
                "Points of interest",
                Layout.FLAT,
                List.of())); // dungeon maps: the points placed by hand
        out.add(new Row(
                MarkerGroup.BEACONS, "Beacons", Layout.FLAT, List.of())); // conquest maps: the beacons the client saw
        out.add(new Row(
                MarkerGroup.CONQUESTS, "Conquests", Layout.FLAT, List.of())); // Andalucia: the conquest entrances
        List<Leaf> dungeons = new ArrayList<>();
        for (String n : new TreeSet<>(dungeonNames)) dungeons.add(new Leaf(MarkerFilter.dungeonKey(n), n, 0, ""));
        out.add(new Row(MarkerGroup.DUNGEONS, "Dungeons", Layout.LIST, dungeons));
        List<Leaf> chests = new ArrayList<>();
        for (int t = 1; t <= 5; t++)
            for (String type : MarkerFilter.CHEST_TYPES)
                chests.add(new Leaf(MarkerFilter.chestKey(type, t), cap(type), t, type));
        chests.add(
                new Leaf(MarkerFilter.CHESTS_MISC, "Miscellaneous", 0, ChestSet.MISC)); // last, outside the tier grid
        out.add(new Row(MarkerGroup.CHESTS, "Chests", Layout.GRID, chests));
        out.add(tiers(MarkerGroup.MOBS, "Mobs"));
        out.add(tiers(MarkerGroup.ELITES, "Elites"));
        out.add(tiers(MarkerGroup.OUTPOSTS, "Outposts"));
        out.add(tiers(MarkerGroup.RIFTS, "Rifts"));
        out.add(tiers(MarkerGroup.ALTARS, "Altars"));
        out.add(tiers(MarkerGroup.NAMED_ELITES, "Named Elites"));
        List<Leaf> ponds = new ArrayList<>();
        for (int t = 1; t <= 5; t++)
            ponds.add(new Leaf(MarkerFilter.tierKey(MarkerGroup.PONDS, t), FISH.get(t - 1), t, ""));
        out.add(new Row(MarkerGroup.PONDS, "Ponds", Layout.LIST, ponds));
        List<Leaf> ores = new ArrayList<>();
        for (String name : ORE_ORDER) {
            for (OreTypes.Ore o : OreTypes.ORES)
                if (o.name().equals(name)) ores.add(new Leaf("ore." + o.type(), o.name(), o.tier(), o.type()));
        }
        out.add(new Row(MarkerGroup.ORES, "Ores", Layout.LIST, ores));
        return out;
    }

    private static Row tiers(MarkerGroup g, String label) {
        List<Leaf> l = new ArrayList<>();
        for (int t = 1; t <= 5; t++) l.add(new Leaf(MarkerFilter.tierKey(g, t), "T" + t, t, ""));
        return new Row(g, label, Layout.LIST, l);
    }

    private static String cap(String s) {
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    // ------------------------------------------------------------------ state

    /** A child's box: its group and its own switch are both on. */
    public static boolean leafOn(Row r, Leaf l) {
        return MarkerFilter.shown(r.group(), l.key());
    }

    /** A row's box: a flat row is its group switch; a parent is the tri-state of its children (no children: the group switch). */
    public static Tri state(Row r) {
        if (r.leaves().isEmpty()) return MarkerFilter.groupOn(r.group()) ? Tri.ON : Tri.OFF;
        int on = 0;
        for (Leaf l : r.leaves()) if (leafOn(r, l)) on++;
        return on == 0 ? Tri.OFF : on == r.leaves().size() ? Tri.ON : Tri.PARTIAL;
    }

    /** Click on a row's box: all children on becomes all off, anything else all on (a flat row flips its switch). */
    public static void toggleParent(Row r, Persist p) {
        if (r.leaves().isEmpty()) {
            setGroup(r.group(), !MarkerFilter.groupOn(r.group()), p);
            return;
        }
        boolean on = state(r) != Tri.ON;
        setGroup(r.group(), true, p);
        for (Leaf l : r.leaves()) setLeaf(l.key(), on, p);
    }

    /**
     * Click on a child. When the group was switched off (an old config, or the parent unchecked from an older menu) the child
     * turns it back on and only itself shows.
     */
    public static void toggleLeaf(Row r, Leaf l, Persist p) {
        if (!MarkerFilter.groupOn(r.group())) {
            setGroup(r.group(), true, p);
            for (Leaf o : r.leaves()) setLeaf(o.key(), o == l, p);
            return;
        }
        setLeaf(l.key(), !MarkerFilter.leafOn(l.key()), p);
    }

    private static void setGroup(MarkerGroup g, boolean on, Persist p) {
        MarkerFilter.setGroup(g, on);
        p.group(g, on);
    }

    private static void setLeaf(String key, boolean on, Persist p) {
        MarkerFilter.setLeaf(key, on);
        p.leaf(key, on);
    }

    private MarkerMenu() {}
}
