package com.drtheory.companion.feature.map.view;

import static com.drtheory.companion.ui.Theme.ACCENT;
import static com.drtheory.companion.ui.Theme.MUTED;
import static com.drtheory.companion.ui.Theme.TEXT;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.hud.BossBars;
import com.drtheory.companion.feature.hud.HudPos;
import com.drtheory.companion.feature.map.AutoLayers;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapPerf;
import com.drtheory.companion.feature.map.MapWorld;
import com.drtheory.companion.feature.map.NameMode;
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
import com.drtheory.companion.feature.wiki.WikiData;
import com.drtheory.companion.ui.Theme;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * The corner minimap: a square, north-up map centred on you, a movable / resizable HUD element ({@link HudPos} id
 * {@value #ID}, Move HUD like the others). It draws the same ground as the fullscreen map through the shared
 * {@link MapRenderer} (capture over pack over live, close-zoom block sprites from 4 px per block), with the overlays of
 * the fullscreen map through {@link MapOverlayView} (live mobs, players, NPCs, ponds, ores and loot chests follow only the minimap's switch in {@link MiniMapConfig}, never the MARKERS menu; spawn areas and markers follow the MARKERS menu), your active waypoints as diamonds (pinned to the edge as an arrow towards them when off the
 * map, {@link MiniMapLayout#pin}), and you as an arrow in the middle. Chrome: a dark DRT frame with a sky-blue accent,
 * an N at the top, the zoom, and, in a caption strip <i>under</i> the frame (never inside the map box; part of the Move HUD bounds so moving and
 * resizing include it), the sub-region from DR's region tab ({@link BossBars#player}) and your block coordinates.
 * <p>
 * Layer: Auto (the surface outdoors; underground and always in Avalon City the 16-block band of your eyes, as on the
 * fullscreen map: {@link MiniMapLayout#layerFor}), or a fixed Surface / Caves. Where it sits by default: the top-right corner, whatever the run
 * stats panel does ({@link MiniMapLayout#anchor}); the Move HUD offset and size (50-200 %) apply on top. It is hidden with the rest of the HUD (the HUD toggle, the HUD module) and under any
 * screen that hides the HUD ({@link HudPos#hiddenByScreen}), so never together with the fullscreen map.
 * <p>
 * Cost, every frame: at most {@value MiniMapLayout#MAX_TILES} tile blits per source (a square under 512 blocks touches at
 * most four tiles), 2048 sprites at most and only from 4 px per block, one shared entity snapshot (200 ms cache in
 * {@code LiveEntities}), overlays inside one scissor; the on-disk tile lists are re-read every 4 s. The frame allocates
 * only the few tile / waypoint records.
 */
public final class MiniMap {

    public static final String ID = "minimap";

    private static final int PAD = MiniMapLayout.PAD;
    private static final int PANEL = Theme.BG, MAP_BG = 0xFF0A0D12;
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

    /** Fabric HudElement (registered in DrtCompanion). */
    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        long perfT = MapPerf.start();
        try {
            render0(g, dt);
        } finally {
            MapPerf.end(MapPerf.Sub.MINIMAP, perfT);
        }
    }

    private static void render0(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (!MiniMapLayout.wanted(Settings.MODULE_HUD.get(), MiniMapConfig.on(MiniMapConfig.Flag.ON))
                || p == null
                || mc.level == null
                || HudPos.hiddenByScreen(mc)) return;
        int s = MiniMapLayout.sizes()[MiniMapConfig.size()];
        boolean coords = MiniMapConfig.on(MiniMapConfig.Flag.COORDS);
        int w = MiniMapLayout.frameSize(s);
        MiniMapCaption.Layout cap = coords ? captionLayout(mc, mc.font, p, w) : null;
        int h = MiniMapLayout.totalHeight(s, cap == null ? 0 : cap.height());
        HudPos.El el = HudPos.get(ID);
        settleLegacyAnchor(g, el, w, h);
        int[] at = defaultSpot(g, el, w, h);
        int x = at[0], y = at[1];
        HudPos.push(g, ID);
        draw(g, mc, mc.font, p, dt, x, y, s, w, cap);
        HudPos.pop(g);
        HudPos.bounds(ID, x, y, w, h);
    }

    /**
     * The unmoved position: the fixed top-right corner ({@link MiniMapLayout#anchor}). It no longer depends on the run stats panel.
     * A config written before that is converted once ({@link #settleLegacyAnchor}).
     */
    private static int[] defaultSpot(GuiGraphicsExtractor g, HudPos.El el, int w, int h) {
        return MiniMapLayout.anchor(g.guiWidth(), g.guiHeight(), Settings.HUD_MARGIN.get(), el.scale(), w, h);
    }

    /** Frames the run stats panel may still be missing before the old spot is taken to be the corner (it was not drawn). */
    private static final int LEGACY_WAIT_FRAMES = 180;

    private static int legacyFrames;

    /**
     * The one-off step behind config version 2: a saved offset was relative to the old default spot, which sat below the run stats panel
     * when that reached into the minimap's column. Once the panel has drawn (so its rectangle is known), the offset gets the old spot's
     * distance below the corner added, in one write, so the minimap stays where it was. When the panel is not drawn within a few seconds
     * the old spot was the corner and the offset stays as it is. Either way the marker is cleared and the step never runs again.
     */
    private static void settleLegacyAnchor(GuiGraphicsExtractor g, HudPos.El el, int w, int h) {
        if (!HudPos.legacyAnchorPending()) return;
        HudPos.El stats = HudPos.get("stats");
        boolean drawn = stats != null && stats.w > 0;
        if (!drawn && ++legacyFrames < LEGACY_WAIT_FRAMES) return;
        int shift = drawn
                ? MiniMapLayout.legacyShiftY(
                        g.guiWidth(),
                        g.guiHeight(),
                        Settings.HUD_MARGIN.get(),
                        el.scale(),
                        w,
                        h,
                        stats.sx() + stats.sw(),
                        stats.sy() + stats.sh())
                : 0;
        HudPos.settleLegacyAnchor(el, shift);
    }

    private static void draw(
            GuiGraphicsExtractor g,
            Minecraft mc,
            Font font,
            LocalPlayer p,
            DeltaTracker dt,
            int x,
            int y,
            int s,
            int w,
            MiniMapCaption.Layout cap) {
        float pt = dt.getGameTimeDeltaPartialTick(true);
        // One centre for everything this frame: you at the frame's partial tick. Terrain, every overlay, the live
        // entities
        // (each at its own interpolated position) and the arrow all derive from it.
        Vec3 at = p.getPosition(pt);
        double px = at.x, pz = at.z;
        double zoom = MiniMapLayout.zooms()[MiniMapConfig.zoom()];
        int mx = x + PAD, my = y + PAD;
        // Frame: dark panel, sky-blue accent along the top, 1 px accent line round the map.
        int frameH = MiniMapLayout.frameSize(s);
        g.fill(x, y, x + w, y + frameH, PANEL);
        g.fill(x, y, x + w, y + 1, ACCENT);
        MapDraw.frame(g, mx - 1, my - 1, mx + s + 1, my + s + 1, Theme.ROW);
        g.fill(mx, my, mx + s, my + s, MAP_BG);

        String world = MapModule.drawWorld();
        TileStore store = MapModule.live();
        boolean map = world != null && store != null;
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
            g.enableScissor(mx, my, mx + s, my + s);
            RENDERER.drawTiles(g, store, VP, MiniMapLayout.MAX_TILES, false);
            if (MiniMapLayout.spritesAt(zoom)) RENDERER.drawSprites(g, VP, MiniMapLayout.MAX_SPRITES);
            overlays(g, font, VIEW);
            waypoints(g, px, pz, zoom, vcx, vcz, s);
            MapRenderer.drawPlayer(g, vcx, vcz, p.getYRot(pt), MINIMAP_ARROW);
            g.disableScissor();
        } else {
            if (MapModule.waitingForTab()) {
                g.centeredText(font, "§7Waiting for", mx + s / 2, my + s / 2 - 14, MUTED);
                g.centeredText(font, "§7DR's region tab", mx + s / 2, my + s / 2 - 4, MUTED);
            } else g.centeredText(font, "§7No map here", mx + s / 2, my + s / 2 - 4, MUTED);
            MapRenderer.drawPlayer(g, mx + s / 2.0, my + s / 2.0, p.getYRot(pt), MINIMAP_ARROW);
        }
        // N, E, S, W on the frame, zoom at the bottom right, both on a dark chip.
        if (Settings.MAP_COMPASS.get()) {
            chip(g, font, "N", mx + s / 2, my + 1, TEXT, true);
            chip(g, font, "S", mx + s / 2, my + s - 11, MUTED, true);
            chip(g, font, "W", mx + 6, my + s / 2 - 5, MUTED, true);
            chip(g, font, "E", mx + s - 6, my + s / 2 - 5, MUTED, true);
        }
        String zl = MiniMapLayout.zoomLabel(zoom);
        chip(g, font, zl, mx + s - font.width(zl) / 2 - 3, my + s - 11, MUTED, true);
        if (cap != null) caption(g, font, cap, x, y + frameH + MiniMapLayout.CAPTION_GAP, w);
    }

    /**
     * The overlays. Ponds, ores, chests, mobs, players and NPCs each follow only the minimap's own switch: the fullscreen map's MARKERS
     * switches (groups, tiers, types, "Only pending chests") do not apply to them. Spawn areas and markers have no minimap switch and
     * still follow the MARKERS menu.
     */
    private static void overlays(GuiGraphicsExtractor g, Font font, MapOverlayView v) {
        String w = v.world();
        MarkerFilter.withoutFilters(() -> {
            if (mini(w, MiniMapConfig.Flag.PONDS)) MapPondOverlay.draw(g, font, v);
            if (mini(w, MiniMapConfig.Flag.ORES)) MapOreOverlay.draw(g, font, v);
            if (mini(w, MiniMapConfig.Flag.CHESTS)) MapChestOverlay.draw(g, font, v);
            if (WorldOptions.minimapAllows(w, WorldOptions.MM_POIS))
                MapPoiOverlay.draw(g, font, v); // dungeon maps only: the points placed by hand
            if (WorldOptions.minimapAllows(w, WorldOptions.MM_BEACONS))
                MapBeaconOverlay.draw(g, font, v); // conquest maps only: the beacons
        });
        if (Settings.MAP_ROUTES_MINI.get() && w != null)
            RouteDraw.draw(g, null, v, RouteStore.get(w), -1, true); // drawn routes, thin, under the markers
        MapSpawnOverlay.draw(
                g, font, v, true,
                true); // spawn areas and the markers follow the big map's MARKERS menu (and the world's table), no
        // minimap switch
        MapMarkerOverlay.drawMini(g, v);
        MarkerFilter.withoutFilters(() -> MapLiveOverlay.drawEntities(
                g,
                font,
                v,
                mini(w, MiniMapConfig.Flag.MOBS),
                mini(w, MiniMapConfig.Flag.ELITES),
                mini(w, MiniMapConfig.Flag.PLAYERS),
                mini(w, MiniMapConfig.Flag.NPCS),
                false,
                NameMode.parse(Settings.MAP_NAMES.get())));
        MapVillageOverlay.draw(
                g, font, v); // guild village maps only: the building names, above the dots, at every zoom
    }

    /** A minimap family is drawn when its switch is on and this world's table ({@link WorldOptions}) has it. */
    private static boolean mini(String world, MiniMapConfig.Flag f) {
        return MiniMapConfig.on(f) && WorldOptions.minimapAllows(world, f.id);
    }

    /** Active waypoints: a tier-coloured diamond on the map, an arrow on the edge pointing to the place when off the map. */
    private static void waypoints(
            GuiGraphicsExtractor g, double px, double pz, double zoom, double vcx, double vcz, int s) {
        double half = s / 2.0 - 5;
        for (WikiData.Place wp : Waypoints.activeIn(MapModule.drawWorld())) {
            MiniMapLayout.Pin pin = MiniMapLayout.pin(wp.x() + 0.5 - px, wp.z() + 0.5 - pz, zoom, half);
            int rgb = wp.argb();
            int sx = (int) Math.round(vcx + pin.x()), sy = (int) Math.round(vcz + pin.y());
            if (pin.inside()) {
                if (wp.isDeath()) Waypoints.skull(g, sx, sy, 0.7F);
                else {
                    diamond(g, sx, sy, 4, 0xFF000000);
                    diamond(g, sx, sy, 3, rgb);
                }
            } else {
                MapDraw.arrow(g, sx, sy, pin.dirX(), pin.dirY(), 5.5, 0xFF000000);
                MapDraw.arrow(g, sx, sy, pin.dirX(), pin.dirY(), 4.0, rgb);
            }
        }
    }

    /** A filled diamond of radius r, as horizontal spans. */
    private static void diamond(GuiGraphicsExtractor g, int cx, int cy, int r, int argb) {
        for (int dy = -r; dy <= r; dy++) {
            int half = r - Math.abs(dy);
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, argb);
        }
    }

    /** A small label centred at cx on a dark chip. */
    private static void chip(
            GuiGraphicsExtractor g, Font font, String text, int cx, int top, int colour, boolean shadow) {
        int tw = font.width(text);
        g.fill(cx - tw / 2 - 2, top, cx + (tw + 1) / 2 + 2, top + 10, 0xA0101318);
        g.text(font, text, cx - tw / 2, top + 1, colour, shadow);
    }

    /**
     * What the caption says, laid out for the frame's width: the zone's alignment (in its colour), the region, the sub-region and the
     * block coordinates, in the webapp's names where the bundled region data knows the spot, else DR's region tab, else what was
     * painted here. Empty when there is nothing to say.
     */
    private static MiniMapCaption.Layout captionLayout(Minecraft mc, Font font, LocalPlayer p, int w) {
        BossBars.Player pl = BossBars.player();
        boolean fresh = pl != null && System.currentTimeMillis() - BossBars.renderedAt() <= REGION_FRESH_MS;
        String world = MapModule.drawWorld();
        AtlasData atlas = world == null ? null : AtlasStore.data();
        String region = null, sub = null;
        Alignment align = fresh ? Alignment.ofZoneIcon(pl.zone) : null;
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
            region = pl.area != null && !pl.area.isBlank() ? pl.area : null;
            if (sub == null && pl.region != null && !pl.region.isBlank() && !pl.region.equals(region)) sub = pl.region;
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
                TEXT & 0xFFFFFF,
                MUTED & 0xFFFFFF);
        return MiniMapCaption.layout(lines, w - 2 * PAD, font::width);
    }

    /** The caption strip under the frame (outside the map box, inside the Move HUD bounds), one text line per layout line on its own dark panel. */
    private static void caption(GuiGraphicsExtractor g, Font font, MiniMapCaption.Layout cap, int x, int top, int w) {
        g.fill(x, top, x + w, top + cap.height(), PANEL);
        g.pose().pushMatrix();
        g.pose().translate(x + PAD, top + MiniMapCaption.PAD_V);
        float sc = cap.scale();
        // a line is LINE_H tall whatever the scale: the text sits at the top of its line
        for (int i = 0; i < cap.lines().size(); i++) {
            MiniMapCaption.Line l = cap.lines().get(i);
            g.pose().pushMatrix();
            g.pose().translate(0, i * MiniMapCaption.LINE_H);
            g.pose().scale(sc, sc);
            g.text(font, l.text(), 0, 0, 0xFF000000 | l.rgb(), false);
            g.pose().popMatrix();
        }
        g.pose().popMatrix();
    }

    private MiniMap() {}
}
