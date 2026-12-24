package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.DataPalettes;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.config.MiniMapCaption;
import com.drtheory.companion.core.config.MiniMapConfig;
import com.drtheory.companion.core.config.MiniMapLayout;
import com.drtheory.companion.core.config.NameMode;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.diag.Perf;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.map.AutoLayers;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapPerfKeys;
import com.drtheory.companion.feature.map.MapSettings;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.TileStore;
import com.drtheory.companion.feature.map.Waypoints;
import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.atlas.Alignment;
import com.drtheory.companion.feature.map.atlas.AtlasData;
import com.drtheory.companion.feature.map.atlas.AtlasItem;
import com.drtheory.companion.feature.map.atlas.AtlasStore;
import com.drtheory.companion.feature.map.markers.MarkerFilter;
import com.drtheory.companion.feature.map.obs.RegionLookup;
import com.drtheory.companion.feature.map.obs.RouteStore;
import com.drtheory.companion.platform.session.SessionLocation;
import com.drtheory.companion.ui.CoreTokens;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/**
 * The corner minimap: a square, north-up map centred on you, a movable / resizable HUD element (Move HUD id
 * {@value #KEY}, Move HUD like the others). It draws the same ground as the fullscreen map through the shared
 * {@link MapRenderer} (capture over pack over live, close-zoom block sprites from 4 px per block), with the overlays of
 * the fullscreen map through {@link MapOverlayView} (live mobs, players, NPCs, ponds, ores and loot chests follow only the minimap's switch in {@link MiniMapConfig}, never the MARKERS menu; spawn areas and markers follow the MARKERS menu), your active waypoints as diamonds (pinned to the edge as an arrow towards them when off the
 * map, {@link MiniMapLayout#pin}), and you as an arrow in the middle. Chrome: a dark DRT frame with a sky-blue accent,
 * an N at the top, the zoom, and, in a caption strip <i>under</i> the frame (never inside the map box; part of the Move HUD bounds so moving and
 * resizing include it), the sub-region from DR's region tab ({@link SessionLocation#playerBar}) and your block coordinates.
 * <p>
 * Layer: Auto (the surface outdoors; underground and always in Avalon City the 16-block band of your eyes, as on the
 * fullscreen map: {@link MiniMapLayout#layerFor}), or a fixed Surface / Caves. Where it sits by default: the top-right corner, whatever the run
 * stats panel does ({@link MiniMapLayout#anchor}); the Move HUD offset and size (50-200 %) apply on top. It is hidden with the rest of the HUD (the HUD toggle, the HUD module) and under any
 * screen that hides the HUD ((the host hides overlay contributions then)), so never together with the fullscreen map.
 * <p>
 * Cost, every frame: at most {@value MiniMapLayout#MAX_TILES} tile blits per source (a square under 512 blocks touches at
 * most four tiles), 2048 sprites at most and only from 4 px per block, one shared entity snapshot (200 ms cache in
 * {@code LiveEntities}), overlays inside one scissor; the on-disk tile lists are re-read every 4 s. The frame allocates
 * only the few tile / waypoint records.
 */
public final class MiniMap {

    /** The contribution id; the Move HUD key is {@link #KEY} (the legacy element's). */
    public static final Id ID = Id.of("hud", "minimap");

    /** The Move HUD key. */
    public static final String KEY = "minimap";

    private static final int PAD = MiniMapLayout.PAD;
    private static final long LAYERS_MS = 4000L, REGION_FRESH_MS = 3000L;
    /** The player arrow's scale on the minimap (the fullscreen map draws it at 1). */
    private static final double MINIMAP_ARROW = 0.7;

    private static final MapRenderer RENDERER = new MapRenderer(LAYERS_MS);
    private static final MapRenderer.Viewport VP = new MapRenderer.Viewport();
    private static final View VIEW = new View();
    private static final AutoLayers.Picker AUTO_LAYERS = new AutoLayers.Picker();
    private static List<String> layers = List.of("surface");
    private static String layersWorld;
    private static long layersAt;

    /** The minimap's transform for the overlays: reused every frame; the mouse is never over it (no cursor on the HUD). */
    private static final class View implements MapOverlayView {
        double cx, cz, zoom = 1, vcx, vcz;
        float pt = 1F;
        int left, top, w, h;
        String world, layer;

        public double zoom() {
            return zoom;
        }

        public float partialTick() {
            return pt;
        }

        public double screenX(double wx) {
            return MiniMapLayout.toScreen(wx, cx, zoom, vcx);
        }

        public double screenY(double wz) {
            return MiniMapLayout.toScreen(wz, cz, zoom, vcz);
        }

        public double worldX(double sx) {
            return cx + (sx - vcx) / zoom;
        }

        public double worldZ(double sy) {
            return cz + (sy - vcz) / zoom;
        }

        public int left() {
            return left;
        }

        public int top() {
            return top;
        }

        public int width() {
            return w;
        }

        public int height() {
            return h;
        }

        public String world() {
            return world;
        }

        public String layer() {
            return layer;
        }

        public int mouseX() {
            return Integer.MIN_VALUE / 2;
        }

        public int mouseY() {
            return Integer.MIN_VALUE / 2;
        }
    }

    /**
     * The contribution: a movable canvas in the top-right corner (its Move HUD key is {@value #KEY}, so a saved offset, scale and
     * mode survive). No model while the minimap is off, the player or world is missing or a screen hides the HUD; the canvas is
     * sized to the frame plus the caption strip.
     */
    public static UiContribution contribution() {
        return UiContribution.of(ID, UiSurface.OVERLAY, UiAnchor.at(UiAnchor.Edge.TOP_RIGHT), ORDER, MiniMap::model)
                .inPhase(HudPhase.FOREGROUND);
    }

    private static UiNode model() {
        if (!MiniMapLayout.wanted(Settings.MODULE_HUD.get(), MiniMapConfig.on(MiniMapConfig.Flag.ON))) return null;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc == null ? null : mc.player;
        if (p == null || mc.level == null) return null;
        int s = MiniMapLayout.sizes()[MiniMapConfig.size()];
        boolean coords = MiniMapConfig.on(MiniMapConfig.Flag.COORDS);
        int w = MiniMapLayout.frameSize(s);
        MiniMapCaption.Layout cap = coords ? captionLayout(mc, mc.font, p, w) : null;
        int h = MiniMapLayout.totalHeight(s, cap == null ? 0 : cap.height());
        return new UiNode.Canvas("minimap", w, h, (g, cw, ch, pt) -> render(g, mc, p, pt, s, w, cap));
    }

    private static void render(
            Painter g, Minecraft mc, LocalPlayer p, float pt, int s, int w, MiniMapCaption.Layout cap) {
        long perfT = Perf.start();
        try {
            draw(g, mc.font, p, pt, s, w, cap);
        } finally {
            Perf.end(MapPerfKeys.MINIMAP, perfT);
        }
    }

    /** Draw position among the HUD contributions (the old element's order). */
    static final int ORDER = 150;

    private static void draw(Painter g, Font font, LocalPlayer p, float pt, int s, int w, MiniMapCaption.Layout cap) {
        // One centre for everything this frame: you at the frame's partial tick. Terrain, every overlay, the live
        // entities (each at its own interpolated position) and the arrow all derive from it.
        Vec3 at = p.getPosition(pt);
        double px = at.x, pz = at.z;
        double zoom = MiniMapLayout.zooms()[MiniMapConfig.zoom()];
        int x = 0, y = 0;
        int mx = x + PAD, my = y + PAD;
        // Frame: dark panel, sky-blue accent along the top, 1 px accent line round the map.
        int frameH = MiniMapLayout.frameSize(s);
        g.fill(x, y, w, frameH, CoreTokens.BG);
        g.fill(x, y, w, 1, CoreTokens.ACCENT);
        frame(g, mx - 1, my - 1, s + 2, s + 2);
        g.fill(mx, my, s, s, MapTokens.MAP_BG);

        String world = MapModule.drawWorld();
        TileStore store = MapModule.live();
        boolean map = world != null && store != null;
        g.pushClip(mx, my, s, s);
        if (map) {
            long now = System.currentTimeMillis();
            if (!world.equals(layersWorld) || now - layersAt > LAYERS_MS) {
                layersWorld = world;
                layersAt = now;
                layers = MapRenderer.layersOf(store, world);
            }
            String layer = MiniMapLayout.layerFor(
                    MiniMapConfig.layer(),
                    MapModule.underground() || MapWorld.isInterior(world),
                    MapModule.playerBand(),
                    layers,
                    AUTO_LAYERS.pick(world, true, p.getX(), p.getY(), p.getZ(), layers));
            RENDERER.retarget(world, layer, now);
            double vcx = mx + s / 2.0, vcz = my + s / 2.0;
            VP.set(px, pz, zoom, vcx, vcz, mx, my, s, s).alpha = Math.round(MiniMapConfig.opacity() * 2.55F);
            VIEW.cx = px;
            VIEW.cz = pz;
            VIEW.pt = pt;
            VIEW.zoom = zoom;
            VIEW.vcx = vcx;
            VIEW.vcz = vcz;
            VIEW.left = mx;
            VIEW.top = my;
            VIEW.w = s;
            VIEW.h = s;
            VIEW.world = world;
            VIEW.layer = layer;
            RENDERER.drawTiles(g, store, VP, MiniMapLayout.MAX_TILES, false);
            if (MiniMapLayout.spritesAt(zoom)) RENDERER.drawSprites(g, VP, MiniMapLayout.MAX_SPRITES);
            overlays(g, VIEW);
            waypoints(g, px, pz, zoom, vcx, vcz, s);
            MapRenderer.drawPlayer(g, vcx, vcz, p.getYRot(pt), MINIMAP_ARROW);
        } else {
            ColourToken grey = DataPalettes.drText('7');
            if (MapModule.waitingForTab()) {
                centred(g, font, "Waiting for", mx + s / 2, my + s / 2 - 14, grey);
                centred(g, font, "DR's region tab", mx + s / 2, my + s / 2 - 4, grey);
            } else centred(g, font, "No map here", mx + s / 2, my + s / 2 - 4, grey);
            MapRenderer.drawPlayer(g, mx + s / 2.0, my + s / 2.0, p.getYRot(pt), MINIMAP_ARROW);
        }
        g.popClip();
        // N, E, S, W on the frame, zoom at the bottom right, both on a dark chip.
        if (MapSettings.MAP_COMPASS.get()) {
            chip(g, "N", mx + s / 2, my + 1, CoreTokens.TEXT);
            chip(g, "S", mx + s / 2, my + s - 11, CoreTokens.MUTED);
            chip(g, "W", mx + 6, my + s / 2 - 5, CoreTokens.MUTED);
            chip(g, "E", mx + s - 6, my + s / 2 - 5, CoreTokens.MUTED);
        }
        String zl = MiniMapLayout.zoomLabel(zoom);
        chip(g, zl, mx + s - font.width(zl) / 2 - 3, my + s - 11, CoreTokens.MUTED);
        if (cap != null) caption(g, cap, x, y + frameH + MiniMapLayout.CAPTION_GAP, w);
    }

    /** The 1 px line round the map box, left, top, width and height of its outer edge. */
    private static void frame(Painter g, int x, int y, int w, int h) {
        g.outline(x, y, w, h, CoreTokens.ROW);
    }

    /** {@code text} centred on {@code cx}. */
    private static void centred(Painter g, Font font, String text, int cx, int top, ColourToken colour) {
        Component c = Component.literal(text);
        g.text(c, cx - font.width(text) / 2, top, colour, true);
    }

    /** A small label centred at cx on a dark chip. */
    static void chip(Painter g, String text, int cx, int top, ColourToken colour) {
        Component c = Component.literal(text);
        int tw = g.width(c);
        g.fill(cx - tw / 2 - 2, top, tw / 2 + (tw + 1) / 2 + 4, 10, MapTokens.CHIP_BG);
        g.text(c, cx - tw / 2, top + 1, colour, true);
    }

    /** Active waypoints: a tier-coloured diamond on the map, an arrow on the edge pointing to the place when off the map. */
    private static void waypoints(Painter g, double px, double pz, double zoom, double vcx, double vcz, int s) {
        double half = s / 2.0 - 5;
        for (WorldCatalog.Place wp : Waypoints.activeIn(MapModule.drawWorld())) {
            MiniMapLayout.Pin pin = MiniMapLayout.pin(wp.x() + 0.5 - px, wp.z() + 0.5 - pz, zoom, half);
            int rgb = wp.argb();
            int sx = (int) Math.round(vcx + pin.x()), sy = (int) Math.round(vcz + pin.y());
            if (pin.inside()) {
                if (wp.isDeath()) Waypoints.skull(g, sx, sy, 0.7F);
                else {
                    diamond(g, sx, sy, 4, CoreTokens.BLACK);
                    diamond(g, sx, sy, 3, MapTokens.data(rgb));
                }
            } else edgeArrow(g, sx, sy, pin.dirX(), pin.dirY(), MapTokens.data(rgb));
        }
    }

    /** A filled diamond of radius r, as horizontal spans. */
    static void diamond(Painter g, int cx, int cy, int r, ColourToken colour) {
        for (int dy = -r; dy <= r; dy++) {
            int half = r - Math.abs(dy);
            g.fill(cx - half, cy + dy, 2 * half + 1, 1, colour);
        }
    }

    /**
     * What the caption says, laid out for the frame's width: the zone's alignment (in its colour), the region, the sub-region and the
     * block coordinates, in the webapp's names where the bundled region data knows the spot, else DR's region tab, else what was
     * painted here. Empty when there is nothing to say.
     */
    private static MiniMapCaption.Layout captionLayout(Minecraft mc, Font font, LocalPlayer p, int w) {
        SessionLocation.PlayerBar pl = SessionLocation.playerBar();
        boolean fresh = pl != null && System.currentTimeMillis() - SessionLocation.parsedAt() <= REGION_FRESH_MS;
        String world = MapModule.drawWorld();
        AtlasData atlas = world == null ? null : AtlasStore.data();
        String region = null, sub = null;
        Alignment align = fresh ? Alignment.ofZoneIcon(pl.zone()) : null;
        if (atlas != null) {
            region = atlas.regionAt(world, p.getX(), p.getZ());
            AtlasItem it = atlas.namedAt(world, p.getX(), p.getZ(), true);
            if (it != null) {
                if (!it.regionOnly()) sub = it.name();
                if (region == null) region = it.region();
                if (align == null) align = Alignment.of(it.alignment());
            }
        }
        if (region == null && fresh) {
            region = pl.area() != null && !pl.area().isBlank() ? pl.area() : null;
            if (sub == null
                    && pl.region() != null
                    && !pl.region().isBlank()
                    && !pl.region().equals(region)) sub = pl.region();
        }
        if (region == null && sub == null) {
            sub = RegionLookup.paintedLabel(
                    world, p.getBlockX(), p.getBlockY(), p.getBlockZ()); // what was painted here
        }
        String coord = p.getBlockX() + " " + p.getBlockY() + " " + p.getBlockZ();
        List<MiniMapCaption.Line> lines = MiniMapCaption.lines(
                align == null ? null : align.label,
                align == null ? 0 : align.rgb,
                region,
                sub,
                coord,
                CoreTokens.TEXT.argb() & 0xFFFFFF,
                CoreTokens.MUTED.argb() & 0xFFFFFF);
        return MiniMapCaption.layout(lines, w - 2 * PAD, font::width);
    }

    /** The caption strip under the frame (outside the map box, inside the Move HUD bounds), one text line per layout line on its own dark panel. */
    private static void caption(Painter g, MiniMapCaption.Layout cap, int x, int top, int w) {
        g.fill(x, top, w, cap.height(), CoreTokens.BG);
        g.pushPose();
        g.translate(x + PAD, top + MiniMapCaption.PAD_V);
        float sc = cap.scale();
        // a line is LINE_H tall whatever the scale: the text sits at the top of its line
        for (int i = 0; i < cap.lines().size(); i++) {
            MiniMapCaption.Line l = cap.lines().get(i);
            g.pushPose();
            g.translate(0, i * MiniMapCaption.LINE_H);
            g.scale(sc, sc);
            g.text(Component.literal(l.text()), 0, 0, MapTokens.data(0xFF000000 | l.rgb()), false);
            g.popPose();
        }
        g.popPose();
    }

    private MiniMap() {}

    /**
     * The overlays. Ponds, ores, chests, mobs, players and NPCs each follow only the minimap's own switch: the fullscreen map's MARKERS
     * switches (groups, tiers, types, "Only pending chests") do not apply to them. Spawn areas and markers have no minimap switch and
     * still follow the MARKERS menu.
     */
    static void overlays(Painter g, MapOverlayView v) {
        String w = v.world();
        MarkerFilter.withoutFilters(() -> {
            if (mini(w, MiniMapConfig.Flag.PONDS)) MapPondOverlay.draw(g, v);
            if (mini(w, MiniMapConfig.Flag.ORES)) MapOreOverlay.draw(g, v);
            if (mini(w, MiniMapConfig.Flag.CHESTS)) MapChestOverlay.draw(g, v);
            if (WorldOptions.minimapAllows(w, WorldOptions.MM_POIS))
                MapPoiOverlay.draw(g, v); // dungeon maps only: the points placed by hand
            if (WorldOptions.minimapAllows(w, WorldOptions.MM_BEACONS))
                MapBeaconOverlay.draw(g, v); // conquest maps only: the beacons
        });
        if (MapSettings.MAP_ROUTES_MINI.get() && w != null)
            RouteDraw.draw(g, v, RouteStore.get(w), -1, true); // drawn routes, thin, under the markers
        // spawn areas and the markers follow the big map's MARKERS menu (and the world's table), no minimap switch
        MapSpawnOverlay.draw(g, v, true, true);
        MapMarkerOverlay.drawMini(g, v);
        MarkerFilter.withoutFilters(() -> MapLiveOverlay.drawEntities(
                g,
                v,
                mini(w, MiniMapConfig.Flag.MOBS),
                mini(w, MiniMapConfig.Flag.ELITES),
                mini(w, MiniMapConfig.Flag.PLAYERS),
                mini(w, MiniMapConfig.Flag.NPCS),
                false,
                NameMode.parse(MapSettings.MAP_NAMES.get())));
        MapVillageOverlay.draw(g, v); // guild village maps only: the building names, above the dots, at every zoom
    }

    /** A minimap family is drawn when its switch is on and this world's table ({@link WorldOptions}) has it. */
    private static boolean mini(String world, MiniMapConfig.Flag f) {
        return MiniMapConfig.on(f) && WorldOptions.minimapAllows(world, f.id);
    }

    /** A waypoint pinned to the map's edge: an arrow with a dark rim, pointing at the place. */
    private static void edgeArrow(Painter g, int sx, int sy, double dirX, double dirY, ColourToken colour) {
        MapDraw.arrow(g, sx, sy, dirX, dirY, 5.5, CoreTokens.BLACK);
        MapDraw.arrow(g, sx, sy, dirX, dirY, 4.0, colour);
    }
}
