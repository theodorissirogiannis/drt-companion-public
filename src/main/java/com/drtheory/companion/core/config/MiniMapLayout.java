package com.drtheory.companion.core.config;

import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.core.domain.world.MapView;
import java.util.Collection;
import java.util.List;

/**
 * The pure part of the minimap ({@link MiniMap}), no Minecraft types: zoom steps, the sizes, the frame and caption geometry, which layer to draw, how a
 * waypoint is placed on the square (inside, or pinned to its edge in the same direction) and the compass bearing to it.
 * North is up, so world +x is screen right and world +z is screen down (the fullscreen map's convention).
 */
public final class MiniMapLayout {

    /** Zoom steps in screen pixels per block: 1/2, 1, 2, 4. */
    private static final double[] ZOOMS = {0.5, 1, 2, 4};

    /** A copy of {@link #ZOOMS}. */
    public static double[] zooms() {
        return ZOOMS.clone();
    }
    /** The zoom a new install starts on: 1 px per block. */
    public static final int DEFAULT_ZOOM = 1;
    /** Side of the map square (GUI pixels, before the Move HUD scale) for S / M / L. */
    private static final int[] SIZES = {72, 100, 140};

    /** A copy of {@link #SIZES}. */
    public static int[] sizes() {
        return SIZES.clone();
    }

    public static final List<String> SIZE_NAMES = List.of("S", "M", "L");
    public static final int DEFAULT_SIZE = 1;
    /** Most tiles the minimap ever draws: a square smaller than a tile (512 blocks) touches at most 4. */
    public static final int MAX_TILES = 4;
    /** Most block sprites per frame (a large square at 4 px per block shows about 1200 blocks). */
    public static final int MAX_SPRITES = 2048;

    /** Padding between the frame's edge and the map square (GUI pixels). */
    public static final int PAD = 3;
    /** The caption strip under the frame (region, sub-region, coordinates): gap to the frame and its height. */
    public static final int CAPTION_GAP = 2,
            CAPTION_H = 4 * MiniMapCaption.LINE_H + 2 * MiniMapCaption.PAD_V; // the strip of four unwrapped lines

    /** Side of the frame (panel) round a map square of {@code s}. */
    public static int frameSize(int s) {
        return s + 2 * PAD;
    }

    /**
     * Height of everything the minimap occupies, which is what Move HUD moves and resizes: the frame, and under it the
     * caption strip when the coordinates / region caption is on (it sits below the box, never inside the map).
     */
    public static int totalHeight(int s, boolean caption) {
        return frameSize(s) + (caption ? CAPTION_GAP + CAPTION_H : 0);
    }

    /** As {@link #totalHeight(int, boolean)} with the caption strip's real height ({@link MiniMapCaption.Layout#height}, 0 for none). */
    public static int totalHeight(int s, int captionHeight) {
        return frameSize(s) + (captionHeight > 0 ? CAPTION_GAP + captionHeight : 0);
    }

    /** The position between two ticks: {@code prev} at partial tick 0, {@code cur} at 1 (what {@code Entity.getPosition} does per axis). */
    public static double lerp(double pt, double prev, double cur) {
        return prev + pt * (cur - prev);
    }

    /**
     * Screen coordinate of world coordinate {@code w} on a map centred on world {@code centre} drawn at {@code zoom} px per
     * block with that centre at screen {@code vc}. The terrain, every overlay and the live entities all go through this
     * with the same {@code centre} (you at the frame's partial tick), so they move together.
     */
    public static double toScreen(double w, double centre, double zoom, double vc) {
        return vc + (w - centre) * zoom;
    }

    /** The layer setting values: Auto, a fixed surface, a fixed caves layer. */
    public static final String AUTO = "auto", SURFACE = "surface", CAVES = "caves";

    public static final List<String> LAYER_CHOICES = List.of(AUTO, SURFACE, CAVES);

    /** The zoom index one step in {@code dir} (+1 in, -1 out) from {@code index}, kept inside the table. */
    public static int stepZoom(int index, int dir) {
        return Math.max(0, Math.min(ZOOMS.length - 1, index + dir));
    }

    /** A stored zoom index made valid (out of range falls back to the default). */
    public static int clampZoom(int index) {
        return index < 0 || index >= ZOOMS.length ? DEFAULT_ZOOM : index;
    }

    /** A stored size index made valid. */
    public static int clampSize(int index) {
        return index < 0 || index >= SIZES.length ? DEFAULT_SIZE : index;
    }

    /** Whether close-zoom block sprites are drawn at this zoom (same threshold as the fullscreen map). */
    public static boolean spritesAt(double zoom) {
        return zoom >= MapView.SPRITE_ZOOM;
    }

    /** "x1/2", "x1", "x2", "x4" for the zoom label. */
    public static String zoomLabel(double zoom) {
        return zoom < 1 ? "x1/" + Math.round(1 / zoom) : "x" + Math.round(zoom);
    }

    /** "1/2 px", "1 px", "2 px", "4 px per block" without the tail: the settings page's value. */
    public static String pxLabel(double zoom) {
        return (zoom < 1 ? "1/" + Math.round(1 / zoom) : Long.toString(Math.round(zoom))) + " px";
    }

    /**
     * The layer the minimap draws.
     *
     * @param setting    {@link #AUTO}, {@link #SURFACE} or {@link #CAVES} (anything else counts as Auto)
     * @param deep       whether the player counts as underground or is in Avalon City (which is always the band view)
     * @param playerBand band of the player's eyes
     * @param available  layers that exist for the world
     */
    public static String layerFor(
            String setting, boolean deep, int playerBand, Collection<String> available, String autoDefault) {
        if (AUTO.equals(setting) && autoDefault != null)
            return autoDefault; // the world's own Auto default ({@code map/AutoLayers}); Surface / Caves still win
        return layerFor(setting, deep, playerBand, available);
    }

    public static String layerFor(String setting, boolean deep, int playerBand, Collection<String> available) {
        if (SURFACE.equals(setting)) return MapLayers.SURFACE;
        if (CAVES.equals(setting)) return MapLayers.CAVE;
        return MapLayers.autoLayer(deep, playerBand, available);
    }

    /**
     * Where a waypoint goes on the map square: {@code x}, {@code y} the offset in pixels from the square's centre (right,
     * down), {@code inside} whether it is on the map or was pinned to the edge, and (dirX, dirY) the unit vector from the
     * centre towards it (the way to go when pinned).
     */
    public record Pin(double x, double y, boolean inside, double dirX, double dirY) {}

    /**
     * Places a place {@code (dx, dz)} blocks from the player on a map of {@code zoom} px per block, whose square reaches
     * {@code half} px from the centre to each side. Inside the square it keeps its spot; outside it is moved along the
     * line to the centre until it touches the square's edge, so the direction is kept.
     */
    public static Pin pin(double dx, double dz, double zoom, double half) {
        double ox = dx * zoom, oy = dz * zoom;
        double len = Math.hypot(ox, oy);
        double dirX = len == 0 ? 0 : ox / len, dirY = len == 0 ? -1 : oy / len;
        double reach = Math.max(Math.abs(ox), Math.abs(oy));
        if (reach <= half) return new Pin(ox, oy, true, dirX, dirY);
        double k = half / reach;
        return new Pin(ox * k, oy * k, false, dirX, dirY);
    }

    /** Gap that the old default left between the run stats panel and the minimap under it. */
    public static final int STATS_GAP = 4;

    /**
     * Where the minimap sits before the Move HUD offset: the top-right corner, {@code margin} in from the edges, kept on screen. {@code scale}
     * is the element's Move HUD scale, so a bigger minimap still ends at the corner.
     *
     * @return x and y in GUI pixels
     */
    public static int[] anchor(int guiW, int guiH, int margin, float scale, int w, int h) {
        int sw = Math.round(w * scale), sh = Math.round(h * scale);
        int x = guiW - margin - sw;
        return new int[] {Math.max(0, x), Math.max(0, Math.min(margin, guiH - sh - margin))};
    }

    /**
     * How far below {@link #anchor} the minimap used to sit by default (up to 3.0.0 it was pushed under the run stats panel when that panel
     * reached into its column), in GUI pixels, 0 or more. The saved Move HUD offset is relative to that old spot, so the one-off config step
     * adds this to it. {@code statsRight} / {@code statsBottom} are the panel's last screen rectangle, or {@code statsRight <= 0} when it has
     * not been drawn.
     */
    public static int legacyShiftY(
            int guiW, int guiH, int margin, float scale, int w, int h, int statsRight, int statsBottom) {
        int[] now = anchor(guiW, guiH, margin, scale, w, h);
        if (statsRight <= 0 || statsRight <= now[0]) return 0;
        int sh = Math.round(h * scale);
        int oldY = Math.max(0, Math.min(Math.max(margin, statsBottom + STATS_GAP), guiH - sh - margin));
        return Math.max(0, oldY - now[1]);
    }

    private MiniMapLayout() {}

    /**
     * Whether the minimap is wanted at all: the HUD module is on and the minimap's own switch is on. The stats panel's Numpad 6 toggle
     * ({@code Session.hudEnabled()}) is deliberately not a condition: it hides only the run stats panel.
     */
    public static boolean wanted(boolean moduleHud, boolean minimapOn) {
        return moduleHud && minimapOn;
    }
}
