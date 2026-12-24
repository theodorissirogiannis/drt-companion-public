package com.drtheory.companion.core.domain;

/** The kinds of dimension Dungeon Realms uses, told apart by their id prefix. Pure (no Minecraft types). */
public final class DrWorlds {

    public static final String OVERWORLD = "minecraft:overworld";

    private static final String VILLAGE_DIM = "minecraft:village_";
    private static final String CONQUEST_DIM = "minecraft:conquest_";
    private static final String DUNGEON_DIM = "minecraft:dungeon_";
    private static final String RIFT_DIM = "minecraft:rift_";

    /** A dungeon instance ({@code minecraft:dungeon_<epoch>_<n>}, new every run). */
    public static boolean isDungeonDimension(String dimension) {
        return dimension != null && dimension.startsWith(DUNGEON_DIM);
    }

    /** A rift instance ({@code minecraft:rift_<n>}); like a dungeon it has no map of its own. */
    public static boolean isRiftDimension(String dimension) {
        return dimension != null && dimension.startsWith(RIFT_DIM);
    }

    /** A conquest instance ({@code minecraft:conquest_<epoch>_<n>}, new every conquest). */
    public static boolean isConquestDimension(String dimension) {
        return dimension != null && dimension.startsWith(CONQUEST_DIM);
    }

    /** A guild village ({@code minecraft:village_<uuid>}, one dimension per guild). */
    public static boolean isVillageDimension(String dimension) {
        return dimension != null && dimension.startsWith(VILLAGE_DIM);
    }

    private DrWorlds() {}
}
