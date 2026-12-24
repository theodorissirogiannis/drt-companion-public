package com.drtheory.companion.feature.map;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.core.id.Id;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The map module's colour tokens ({@code drtcompanion:map/<name>}): the UI colours its screens share. */
public final class MapTokens {

    private static final Id OWNER = Id.parse("drtcompanion:map");

    /** Paint panel fill. */
    public static final ColourToken PAINT_PANEL = ColourToken.of(OWNER, "paint_panel", 0xF0141923, ThemeRole.PANE);

    /** Paint panel scroll track. */
    public static final ColourToken SCROLL_TRACK = ColourToken.of(OWNER, "scroll_track", 0xFF3B4658, ThemeRole.EDGE);

    /** Paint panel error and warning text. */
    public static final ColourToken ERROR = ColourToken.of(OWNER, "error", 0xFFFF6B6B, ThemeRole.DANGER);

    /** The paint overlay's erase mode colour. */
    public static final ColourToken ERASE = ColourToken.of(OWNER, "erase", 0xFFFF5555, ThemeRole.DANGER);

    /** The search result footer. */
    public static final ColourToken SEARCH_FOOTER = ColourToken.of(OWNER, "search_footer", 0xF0090C11, ThemeRole.BG);

    /** The icon group chip fill. */
    public static final ColourToken GROUP_CHIP = ColourToken.of(OWNER, "group_chip", 0xE01F2937, ThemeRole.PANE);

    /** The pending-badge chip fill. */
    public static final ColourToken PENDING_CHIP = ColourToken.fixed(OWNER, "pending_chip", 0xE0101318);

    /** The player marker's gold. */
    public static final ColourToken PLAYER_GOLD = ColourToken.fixed(OWNER, "player_gold", 0xFFFFAA00);

    /** The height-below marker tint. */
    public static final ColourToken HEIGHT_BELOW = ColourToken.fixed(OWNER, "height_below", 0xFFFCA5A5);

    /** The waypoint panel's accent green. */
    public static final ColourToken WAYPOINT_ACCENT =
            ColourToken.of(OWNER, "waypoint_accent", 0xFF34D399, ThemeRole.SUCCESS);

    /** The waypoint panel's pinned-on gold. */
    public static final ColourToken WAYPOINT_PIN = ColourToken.of(OWNER, "waypoint_pin", 0xFFE8B84A, ThemeRole.WARNING);

    /** The village marker's edge. */
    public static final ColourToken VILLAGE_EDGE = ColourToken.fixed(OWNER, "village_edge", 0xFFB45309);

    /** The village marker's chip fill. */
    public static final ColourToken VILLAGE_CHIP = ColourToken.fixed(OWNER, "village_chip", 0xD00D1017);

    /** The inactive beacon's tint. */
    public static final ColourToken BEACON_INACTIVE_TINT = ColourToken.fixed(OWNER, "beacon_inactive_tint", 0x99909090);

    /** The inactive beacon's plate. */
    public static final ColourToken BEACON_INACTIVE_PLATE =
            ColourToken.fixed(OWNER, "beacon_inactive_plate", 0x900D1017);

    /** A mined ore's plate. */
    public static final ColourToken ORE_MINED_PLATE = ColourToken.fixed(OWNER, "ore_mined_plate", 0xC0404040);

    /** A mined ore's wash. */
    public static final ColourToken ORE_MINED_WASH = ColourToken.fixed(OWNER, "ore_mined_wash", 0xA0202020);

    /** The pond layer's fill (a data colour). */
    public static final ColourToken POND_FILL = ColourToken.fixed(OWNER, "pond_fill", 0x283B82F6);

    /** The pond layer's edge (a data colour). */
    public static final ColourToken POND_EDGE = ColourToken.fixed(OWNER, "pond_edge", 0x8860A5FA);

    /** The region menu's accent. */
    public static final ColourToken REGION_ACCENT = ColourToken.fixed(OWNER, "region_accent", 0xFFE0BC74);

    /** The minimap menu's accent. */
    public static final ColourToken MINIMAP_ACCENT = ColourToken.fixed(OWNER, "minimap_accent", 0xFFA78BFA);

    /** Count badge background. */
    public static final ColourToken BADGE_BG = ColourToken.of(OWNER, "badge_bg", 0xFF1F2937, ThemeRole.PANE);

    /** Idle button fill. */
    public static final ColourToken BUTTON_IDLE = ColourToken.of(OWNER, "button_idle", 0xE0141923, ThemeRole.PANE);

    /** Faint chunk grid line. */
    public static final ColourToken CHUNK_GRID = ColourToken.of(OWNER, "chunk_grid", 0x2238BDF8, ThemeRole.ACCENT);

    /** Gold: titles, pins and highlights. */
    public static final ColourToken GOLD = ColourToken.of(OWNER, "gold", 0xFFFBBF24, ThemeRole.WARNING);

    /** Hovered list row fill. */
    public static final ColourToken HOVER_ROW = ColourToken.of(OWNER, "hover_row", 0xF0273244, ThemeRole.ROW);

    /** Near-black ink of route outlines. */
    public static final ColourToken INK = ColourToken.fixed(OWNER, "ink", 0xFF101318);

    /** Translucent dark plate behind a small label. */
    public static final ColourToken LABEL_PLATE = ColourToken.fixed(OWNER, "label_plate", 0x90101318);

    /** Light grey text. */
    public static final ColourToken LIGHT_GREY = ColourToken.of(OWNER, "light_grey", 0xFF9CA3AF, ThemeRole.TEXT_DIM);

    /** List row text. */
    public static final ColourToken LIST_TEXT = ColourToken.of(OWNER, "list_text", 0xFFC8CEDA, ThemeRole.TEXT);

    /** Map background behind the tiles. */
    public static final ColourToken MAP_BG = ColourToken.fixed(OWNER, "map_bg", 0xFF0A0D12);

    /** Muted grey text. */
    public static final ColourToken MUTED_GREY = ColourToken.of(OWNER, "muted_grey", 0xFF6B7280, ThemeRole.TEXT_FAINT);

    /** Dark text on a gold fill. */
    public static final ColourToken ON_GOLD = ColourToken.fixed(OWNER, "on_gold", 0xFF1A1300);

    /** Dimmed panel fill. */
    public static final ColourToken PANEL_DIM = ColourToken.of(OWNER, "panel_dim", 0xC00D1017, ThemeRole.BG);

    /** Dimmer panel fill. */
    public static final ColourToken PANEL_DIMMER = ColourToken.of(OWNER, "panel_dimmer", 0x800D1017, ThemeRole.BG);

    /** Party member green. */
    public static final ColourToken PARTY_GREEN = ColourToken.of(OWNER, "party_green", 0xFF86EFAC, ThemeRole.SUCCESS);

    /** Pending-marker gold. */
    public static final ColourToken PENDING_GOLD = ColourToken.of(OWNER, "pending_gold", 0xFFFFD34D, ThemeRole.WARNING);

    /** Dark plate of an icon group. */
    public static final ColourToken PLATE_DARK = ColourToken.fixed(OWNER, "plate_dark", 0xD0101318);

    /** Darker plate behind a marker label. */
    public static final ColourToken PLATE_DARKER = ColourToken.fixed(OWNER, "plate_darker", 0xC0101318);

    /** Strong dark plate behind a label. */
    public static final ColourToken PLATE_STRONG = ColourToken.fixed(OWNER, "plate_strong", 0xB0101318);

    /** Thin rule and divider line. */
    public static final ColourToken RULE = ColourToken.of(OWNER, "rule", 0xFF2A3342, ThemeRole.EDGE);

    /** Opaque dark background of a map dialog screen. */
    public static final ColourToken SCREEN_BG = ColourToken.of(OWNER, "screen_bg", 0xFF141923, ThemeRole.BG);

    private static final Map<Integer, ColourToken> DATA = new ConcurrentHashMap<>();

    /** Most data tokens kept; past it the table starts again (a block-colour palette is a few hundred values). */
    private static final int DATA_MAX = 8192;

    /** The token of a data colour (a place's tier colour, a block's tint, an alignment): one per distinct ARGB value. */
    public static ColourToken data(int argb) {
        if (DATA.size() > DATA_MAX) DATA.clear();
        return DATA.computeIfAbsent(argb, v -> ColourToken.fixed(OWNER, "data_" + Integer.toHexString(v), v));
    }

    /** White at {@code alpha} (0..255): the hillshade lift over a block sprite, the tint of a see-through map. */
    public static ColourToken whiteAlpha(int alpha) {
        return data((Math.max(0, Math.min(255, alpha)) << 24) | 0xFFFFFF);
    }

    /** The source's "show sources" mark: its colour, full for the top source and dim for the others. */
    public static ColourToken sourceMark(int rgb, boolean top) {
        return data(((top ? 0xFF : 0x70) << 24) | (rgb & 0xFFFFFF));
    }

    /** The player arrow's dark outline. */
    public static final ColourToken ARROW_OUTLINE = ColourToken.fixed(OWNER, "arrow_outline", 0xFF10141A);

    /** The reddish plate behind the missing-map-pack banner. */
    public static final ColourToken PACK_BANNER_BG = ColourToken.fixed(OWNER, "pack_banner_bg", 0xC0402010);

    /** Text of a locked chip on the bottom bar. */
    public static final ColourToken CHIP_LOCKED_TEXT =
            ColourToken.of(OWNER, "chip_locked_text", 0xFF4B5263, ThemeRole.TEXT_FAINT);

    /** The dark chip behind a minimap label (N, E, S, W, the zoom). */
    public static final ColourToken CHIP_BG = ColourToken.fixed(OWNER, "chip_bg", 0xA0101318);

    /** Selected list row fill. */
    public static final ColourToken SELECTED_ROW =
            ColourToken.of(OWNER, "selected_row", 0xF01E3A5F, ThemeRole.SELECTED);

    private MapTokens() {}
}
