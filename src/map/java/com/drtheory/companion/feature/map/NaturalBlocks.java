package com.drtheory.companion.feature.map;

import java.util.Set;

/**
 * Which blocks count as natural terrain, by registry id. Pure (no Minecraft types), so the rule is testable and lives in
 * one place: {@link ColumnAnalysis} uses it to tell a cave roof from a building's (a thin plank / brick / glass roof over
 * a room is a house, not a cave; plan rev 9). The set is a short list on purpose, only vanilla blocks that worldgen
 * places; anything else (planks, bricks, concrete, glass, wool, cobblestone, coloured terracotta, ...) is "built".
 * <ul>
 * <li>stone family: stone, andesite, diorite, granite, deepslate, tuff, calcite, basalt, blackstone, dripstone, plus
 *     {@code infested_*} variants and bedrock; netherrack and end stone;</li>
 * <li>soil: dirt, coarse dirt, rooted dirt, grass block, podzol, mycelium, mud, gravel, sand, red sand, sandstone,
 *     red sandstone, clay, moss block;</li>
 * <li>plain terracotta (not the coloured, glazed or patterned kinds), snow block, ice, packed ice, blue ice;</li>
 * <li>every ore ({@code *_ore}) and ancient debris.</li>
 * </ul>
 * Cobblestone is left out: houses are built of it far more often than it generates. A wrong "built" costs a cave that is
 * not drawn under a thin roof; a wrong "natural" shows a house interior, which is what this rule is here to stop.
 */
public final class NaturalBlocks {

    private static final Set<String> IDS = Set.of(
            "stone",
            "andesite",
            "diorite",
            "granite",
            "deepslate",
            "tuff",
            "calcite",
            "basalt",
            "smooth_basalt",
            "blackstone",
            "dripstone_block",
            "bedrock",
            "netherrack",
            "end_stone",
            "dirt",
            "coarse_dirt",
            "rooted_dirt",
            "grass_block",
            "podzol",
            "mycelium",
            "mud",
            "gravel",
            "sand",
            "red_sand",
            "sandstone",
            "red_sandstone",
            "clay",
            "moss_block",
            "terracotta",
            "snow_block",
            "ice",
            "packed_ice",
            "blue_ice",
            "ancient_debris");

    /** Whether the block with this registry id ("minecraft:stone" or just "stone") is natural terrain. */
    public static boolean isNatural(String id) {
        if (id == null) return false;
        int colon = id.indexOf(':');
        if (colon >= 0) {
            if (!id.startsWith("minecraft:")) return false;
            id = id.substring(colon + 1);
        }
        return IDS.contains(id) || id.endsWith("_ore") || id.startsWith("infested_");
    }

    private NaturalBlocks() {}
}
