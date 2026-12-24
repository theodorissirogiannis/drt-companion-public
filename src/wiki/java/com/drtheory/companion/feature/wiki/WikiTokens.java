package com.drtheory.companion.feature.wiki;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.core.id.Id;

/** The wiki's own colours: the guild tiles (the webapp's greys and browns), the marked button and the tablet badges. */
final class WikiTokens {

    private static final Id OWNER = Id.of("wiki");

    static final ColourToken TILE_HQ = ColourToken.fixed(OWNER, "tile_hq", 0xFF6B4A2A),
            TILE_FUNCTIONAL = ColourToken.fixed(OWNER, "tile_functional", 0xFF553F26),
            TILE_ROAD = ColourToken.fixed(OWNER, "tile_road", 0xFF3A404C),
            TILE_HOUSE = ColourToken.fixed(OWNER, "tile_house", 0xFF4A5160),
            TILE_RIVER = ColourToken.fixed(OWNER, "tile_river", 0xFF1F4E6B),
            TILE_STORAGE = ColourToken.fixed(OWNER, "tile_storage", 0xFF42362A),
            TILE_OTHER = ColourToken.fixed(OWNER, "tile_other", 0xFF2B323F),
            GRID_CELL = ColourToken.of(OWNER, "grid_cell", 0x40334155, ThemeRole.EDGE),
            MARKED = ColourToken.of(OWNER, "marked", 0xFF14532D, ThemeRole.SUCCESS),
            CHIP_EDGE = ColourToken.of(OWNER, "chip_edge", 0xFFB45309, ThemeRole.WARNING),
            CHIP_FILL = ColourToken.fixed(OWNER, "chip_fill", 0xFF2A1F0A),
            CHIP_TEXT = ColourToken.of(OWNER, "chip_text", 0xFFFCD34D, ThemeRole.WARNING);

    private WikiTokens() {}

    /** The tile colour of a building kind. */
    static ColourToken tile(WikiGuild.Kind k) {
        return switch (k) {
            case HQ -> TILE_HQ;
            case FUNCTIONAL -> TILE_FUNCTIONAL;
            case ROAD -> TILE_ROAD;
            case HOUSE -> TILE_HOUSE;
            case RIVER -> TILE_RIVER;
            case STORAGE -> TILE_STORAGE;
            case OTHER -> TILE_OTHER;
        };
    }
}
