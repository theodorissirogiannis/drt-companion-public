package com.drtheory.companion.feature.map.view;

import static com.drtheory.companion.ui.Theme.ACCENT;
import static com.drtheory.companion.ui.Theme.BG;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.feature.debug.DebugLogger;
import com.drtheory.companion.feature.debug.DebugStreams;
import com.drtheory.companion.feature.debug.DebugStreams.Stream;
import com.drtheory.companion.feature.hud.StatPanel;
import com.drtheory.companion.feature.map.AutoLayers;
import com.drtheory.companion.feature.map.ChunkBlockCache;
import com.drtheory.companion.feature.map.ChunkBlocks;
import com.drtheory.companion.feature.map.DungeonWorlds;
import com.drtheory.companion.feature.map.MapLayers;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapSearch;
import com.drtheory.companion.feature.map.MapSource;
import com.drtheory.companion.feature.map.MapView;
import com.drtheory.companion.feature.map.TileStore;
import com.drtheory.companion.feature.map.Waypoints;
import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.atlas.AtlasData;
import com.drtheory.companion.feature.map.atlas.AtlasItem;
import com.drtheory.companion.feature.map.atlas.AtlasLayer;
import com.drtheory.companion.feature.map.atlas.AtlasSearch;
import com.drtheory.companion.feature.map.model.BandStep;
import com.drtheory.companion.feature.map.model.ChipBar;
import com.drtheory.companion.feature.map.model.CoordsMenu;
import com.drtheory.companion.feature.map.model.InstanceMaps;
import com.drtheory.companion.feature.map.model.MapFrame;
import com.drtheory.companion.feature.map.model.MapNav;
import com.drtheory.companion.feature.map.model.MoveFade;
import com.drtheory.companion.feature.map.model.PendingStatus;
import com.drtheory.companion.feature.map.model.Popups;
import com.drtheory.companion.feature.map.model.ReadoutText;
import com.drtheory.companion.feature.map.obs.PendingCycle;
import com.drtheory.companion.feature.map.obs.Pois;
import com.drtheory.companion.feature.map.obs.RouteStore;
import com.drtheory.companion.feature.map.obs.Routes;
import com.drtheory.companion.feature.wiki.WikiData;
import com.drtheory.companion.platform.FadedGraphics;
import com.drtheory.companion.platform.MoveKeys;
import com.drtheory.companion.platform.input.KeyBindings;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.FieldFocus;
import com.drtheory.companion.ui.MainTabs;
import com.drtheory.companion.ui.MenuButtons;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * DRT window → Map tab: the fullscreen map of the viewed world and layer, from the live {@link TileStore} and the map pack
 * ({@link MapSource}: capture over pack over live, per tile, transparent pixels fall through).
 * <ul>
 * <li>Drag to pan, wheel to zoom around the cursor (1/8 ... 16 px per block, {@link MapView}), Space (no button);
 *     pan and zoom are remembered per world while the game runs.</li>
 * <li>Zoomed in to {@link MapView#SPRITE_ZOOM} px per block or more, every visible block with data in
 *     {@link ChunkBlockCache} is drawn as its real top-face sprite from the block atlas
 *     ({@code GuiGraphicsExtractor.blitSprite(pipeline, sprite, x, y, w, h, colour)}, colour = biome tint x hillshade),
 *     nearest the view centre first, at most {@value MapRenderer#MAX_SPRITES} blocks per frame; everything else keeps the tile pixel
 *     drawn underneath (water, far ground, chunks no longer cached).</li>
 * <li>Tiles are drawn only when they exist on disk or in memory, at most {@value MapRenderer#MAX_TILES} per frame (nearest the
 *     centre first); the tile textures upload under {@code TileTextures}' own per-frame budget.</li>
 * <li>Cursor readout: x, z, the surface y when the chunk is cached, and the sub-region from the nearest
 *     {@link RegionGrids} cell within {@value #REGION_RADIUS} blocks. Right-click: set waypoint / copy coordinates.</li>
 * <li>Chips for the world (Andalucia / Avalon City) and the layer mode: Auto (the surface while you are on it, your
 *     band while you are underground, see {@link MapLayers#autoLayer}), Surface, Caves; a band picker (up / down buttons,
 *     PgUp / PgDn) stepping through the bands that exist for the world, labelled with their Y range. Avalon City
 *     defaults to Auto. The readout names the layer; a grid at tile and chunk borders when zoomed in far enough; a scale
 *     bar; the player as an arrow showing where they face.</li>
 * <li>The menu row at the bottom left ({@link MapMenus}): MARKERS, the region button, LAYERS, MINIMAP and, with the advanced setting on, the
 *     map tools (Export, Rescan 5x5 chunks, Sources).</li>
 * </ul>
 * Opened from the tab bar or the "Open map" key (default M).
 */
public class GuiMap extends Screen {

    private final InstanceMaps instances = new InstanceMaps(DungeonWorlds::dungeons, System::currentTimeMillis, 2000L);
    private final MapTilesView tilesView = new MapTilesView();

    private MapFrame frame = MapFrame.of(0, 0, false);
    private final ChipBar bar = new ChipBar(s -> font.width(s));
    private final MapNav nav = new MapNav(
            new MapNavEnv(new MapNavEnv.Screen() {
                @Override
                public void fit(double minX, double minZ, double maxX, double maxZ) {
                    fitBounds(minX, minZ, maxX, maxZ);
                }

                @Override
                public void changed() {
                    refreshOnDisk();
                }
            }),
            new AutoLayers.Picker());

    private boolean dragging;
    private final Popups popups = new Popups(bar, instances, nav, s -> font.width(s));
    private final MapSearchBox search = new MapSearchBox(this::goTo);
    private final MapRegionPaint paint = new MapRegionPaint();
    private final PaintButton paintButton = new PaintButton(paint);
    private double mouseX, mouseY;
    /** The "Next pending" walk ({@link PendingCycle}), its last result and the status line's click area. */
    private final PendingCycle cycle = new PendingCycle();

    private final PendingStatus pending = new PendingStatus();
    private final CoordsMenu menu = new CoordsMenu();
    /** Whether the movement keys were passed on to the game last tick. */
    private boolean heldMoveKeys;
    /** How close (px) a right click must be to a marker another module draws to act on it. */
    private static final int EXTRA_HIT = 8;

    private static final List<String> MENU_LOG = List.of("waypoint", "waypoint-keep", "copy", "unmark", "rename");

    public GuiMap() {
        super(Component.literal("DRT Companion"));
    }

    @Override
    protected void init() {
        bar.decideRows(MapFrame.of(width, height, false).pw(), barInputs());
        frame = MapFrame.of(width, height, bar.twoRows());
        if (nav.world() == null) {
            String here = MapModule.drawWorld();
            setWorld(here != null ? here : MapNav.lastWorld());
        }
        int by = frame.py() + frame.ph() - 24;
        MenuButtons.addModule(
                this,
                frame.px(),
                frame.py(),
                frame.pw(),
                this::addRenderableWidget); // Wiki / Move HUD / Settings, top right as on the other tabs
        addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose())
                .bounds(frame.px() + frame.pw() - 8 - ChipBar.CLOSE_W, by, ChipBar.CLOSE_W, 18)
                .build());
        paintButton.create(frame, this::addRenderableWidget, menu::close);
    }

    /**
     * Each tick: the movement keys still held pass to the game ("Move with the map open") unless a text box has the focus. As soon as
     * the player moves the map screen closes and {@link MoveMap} draws the small map on the HUD, to reopen this screen once the player
     * has stood still for 2 s.
     */
    @Override
    public void tick() {
        super.tick();
        boolean pass = Settings.MAP_MOVE.get() && !typing() && !paint.on();
        boolean moving = false;
        if (pass) moving = MoveKeys.follow(minecraft);
        else if (heldMoveKeys) MoveKeys.release(minecraft);
        heldMoveKeys = pass;
        if (moving) MoveMap.park(minecraft, this);
    }

    /** Whether a text box of the map has the focus: what is typed goes into it, never to the game. */
    private boolean typing() {
        return search.active()
                || MapRoutesPanel.typing()
                || MapWaypointsPanel.typing()
                || FieldFocus.owner() != null
                || getFocused() instanceof EditBox box && box.isFocused();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ state

    private MapView view() {
        return nav.view();
    }

    private void setWorld(String w) {
        menu.close();
        popups.closeInstances();
        popups.closePresets();
        nav.setWorld(w);
    }

    private boolean outsidePreset(double sx, double sy) {
        return nav.outsidePreset(sx, sy, frame.vcx(), frame.vcz());
    }

    // ------------------------------------------------------------------ presets

    private void refreshOnDisk() {
        TileStore store = MapModule.live();
        tilesView.refresh(nav);
        if (store == null) return;
        List<String> now = MapRenderer.layersOf(store, nav.world());
        if (!nav.layers().equals(now)) nav.setLayers(now);
    }

    private void centreOnMe() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String here = MapModule.drawWorld();
        if (here != null && !here.equals(nav.world())) setWorld(here);
        view().setCx(mc.player.getX());
        view().setCz(mc.player.getZ());
    }

    // ------------------------------------------------------------------ input

    /**
     * Buttons here are the game's own numbers: since the SDL3 input backend (SDLEventHandler -> MouseHandler.onButton) they
     * are 1-based, left = {@link InputConstants#MOUSE_BUTTON_LEFT} (1), right = 3. The old GLFW values (0 / 1) are not
     * what a click carries.
     */
    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        boolean left = e.button() == InputConstants.MOUSE_BUTTON_LEFT,
                right = e.button() == InputConstants.MOUSE_BUTTON_RIGHT;
        if (menu.isOpen()) {
            int choice = menu.choice(e.x(), e.y(), menuWidth());
            menu.close();
            WikiData.Place extra = menu.extra(), kept = menu.kept();
            if (popupClick(e, left, choice, "menu", MENU_LOG, i -> {
                if (i == 0) setWaypoint(false);
                else if (i == 1) setWaypoint(true);
                else if (i == 2) copyCoords();
                else if (extra != null) Waypoints.removeExtra(extra);
                else if (kept != null && i == 3) Waypoints.setHidden(kept, true);
                else if (kept != null && i == 4) MapWaypointsPanel.startRename(kept);
            })) return true;
        }
        if (popups.presetsOpen()) {
            int i = popups.presetsChoice(e.x(), e.y(), frame.py(), frame.ph());
            popups.closePresets();
            if (popupClick(e, left, i, "preset", popups.presetRows(), nav::choosePreset)) return true;
        }
        if (popups.openKind() != null) {
            int i = popups.instanceChoice(e.x(), e.y(), frame.py(), frame.ph());
            popups.closeInstances();
            List<String> list = popups.instanceList();
            if (popupClick(e, left, i, "dungeon", list, row -> setWorld(list.get(row)))) return true;
        }
        if (MapWaypointsPanel.click(e.x(), e.y(), left, e)) {
            logClick(e, "waypoints");
            return true;
        }
        if (MapRoutesPanel.click(e.x(), e.y(), left, e)) {
            logClick(e, "routes");
            return true;
        }
        if (MapMenus.click(e.x(), e.y(), left)) {
            logClick(e, "menus");
            return true;
        } // the menu row: buttons, popovers, panels
        if (left && paintButton.clicked(e.x(), e.y())) logClick(e, "paint:button");
        if (super.mouseClicked(e, doubleClick)) {
            logClick(e, "widget");
            return true;
        }
        if (MainTabs.click(minecraft, font, frame.px(), frame.py(), frame.pw(), e.x(), e.y(), "map")) {
            logClick(e, "tab");
            return true;
        }
        ChipBar.Chip chip = left ? ChipBar.hit(chips(), e.x(), e.y(), frame.py(), frame.ph()) : null;
        if (chip != null) {
            clickChip(e, chip);
            return true;
        }
        if ((left || right) && pending.hit(e.x(), e.y())) {
            cyclePending(left); // the pending line and its button: left = next, right = back
            logClick(e, "map:pending");
            return true;
        }
        if (frame.inMap(e.x(), e.y()) && search.click(e.x(), e.y(), left)) {
            logClick(e, "map:search");
            return true;
        }
        if (!paint.on() && frame.inMap(e.x(), e.y()) && editRouteClick(e, left, right)) return true;
        if (paint.on()
                && frame.inMap(
                        e.x(), e.y())) { // paint mode: the panel, else the brush (icons are painted over, not clicked)
            MapOverlayView pv = overlayView((int) e.x(), (int) e.y());
            boolean onPanel = paint.panelClick(
                    e.x(), e.y(), true,
                    pv); // the panel takes any button; a click elsewhere only drops the filter focus
            double[] f = paint.takeFocus(); // the review picked a name: show all of it
            if (f != null) fitBounds(f[0], f[1], f[2], f[3]);
            PaintClick.Action act = PaintClick.route(
                    onPanel, e.button(), MapRegionPaint.erasing()); // left / middle pan, right paints (or erases)
            switch (act) {
                case PANEL -> logClick(e, "paint:panel");
                case PAN -> {
                    dragging = true;
                    logClick(e, "paint:pan");
                }
                case PAINT, ERASE -> {
                    paint.mapClick(pv, e.x(), e.y(), act);
                    logClick(e, "paint:map");
                }
                default -> logClick(e, "paint:none");
            }
            return true;
        }
        if (frame.inMap(e.x(), e.y())
                && outsidePreset(
                        e.x(), e.y())) { // the hidden part of the map: no icon is there to hit, only the drag and the
            // coordinates menu
            if (left) {
                dragging = true;
                logClick(e, "map:drag");
                return true;
            }
            if (right) {
                openMenu((int) e.x(), (int) e.y());
                logClick(e, "map:menu");
                return true;
            }
        }
        if (left && frame.inMap(e.x(), e.y())) {
            MapGroups.Target grp = MapGroups.click(e.x(), e.y());
            if (grp != null) { // a group of icons: centre on it and zoom in until it splits
                view().setCx(grp.x());
                view().setCz(grp.z());
                frame.zoomInTo(view(), grp.zoom());
                logClick(e, "map:group");
                return true;
            }
        }
        if (frame.inMap(e.x(), e.y())
                && (left || right)
                && MapPoiOverlay.hovered() != null) { // a point of interest: left = waypoint, right = edit / delete
            if (left) MapPoiOverlay.click(true, nav.world());
            else minecraft.gui.setScreen(new PoiScreen(this, nav.world(), MapPoiOverlay.hovered()));
            logClick(e, "map:poi");
            return true;
        }
        if (frame.inMap(e.x(), e.y()) && MapMarkerOverlay.click(e.x(), e.y(), left, view(), frame.vcx(), frame.vcz())) {
            logClick(e, "map:markers");
            return true;
        }
        if (left && frame.inMap(e.x(), e.y()) && MapChestOverlay.click(e.x(), e.y())) {
            logClick(e, "map:chest");
            return true;
        }
        if (frame.inMap(e.x(), e.y())) {
            if (left) {
                dragging = true;
                logClick(e, "map:drag");
                return true;
            }
            if (right && Pois.allowed(nav.world())) {
                addPoi((int) e.x(), (int) e.y());
                logClick(e, "map:poi-add");
                return true;
            } // dungeon maps: right-click adds a point of interest
            if (right) {
                openMenu((int) e.x(), (int) e.y());
                logClick(e, "map:menu");
                return true;
            }
        }
        logClick(e, "none");
        return false;
    }

    private void clickChip(MouseButtonEvent e, ChipBar.Chip c) {
        logClick(e, "chip:" + c.type() + (c.value().isEmpty() ? "" : ":" + c.value()));
        if (chipLocked(c)) return; // greyed while a preset is shown
        switch (c.type()) {
            case "presets" -> popups.openPresets();
            case "clearpreset" -> nav.clearPreset();
            case "mode" -> nav.setMode(c.value());
            case "world" -> {
                if (!c.value().equals(nav.world())) setWorld(c.value());
            }
            case "dungeons" -> popups.openList(WorldOptions.Kind.DUNGEON);
            case "conquest" -> popups.openList(WorldOptions.Kind.CONQUEST);
            case "villages" -> popups.openList(WorldOptions.Kind.VILLAGE);
            case "up" -> nav.stepBand(1);
            case "down" -> nav.stepBand(-1);
            default -> {}
        }
    }

    private boolean chipLocked(ChipBar.Chip c) {
        return BandStep.chipLocked(nav.preset(), c.type(), c.value());
    }

    private boolean closeMenu() {
        boolean was = menu.isOpen();
        menu.close();
        return was;
    }

    private ChipBar.Inputs barInputs() {
        return new ChipBar.Inputs(nav.world(), nav.layer(), nav.preset(), nav.presetView(), instances::of);
    }

    private List<ChipBar.Chip> chips() {
        return bar.chips(frame.px(), frame.pw(), barInputs());
    }

    /** A click while a pop-up list is open: a left click on a row picks it, any other click on the list or any left click closes it. */
    private boolean popupClick(
            MouseButtonEvent e, boolean left, int choice, String kind, List<String> names, IntConsumer pick) {
        if (left && choice >= 0) {
            logClick(e, kind + ":" + names.get(choice));
            pick.accept(choice);
            return true;
        }
        if (choice >= 0 || left) {
            logClick(e, kind + ":close");
            return true;
        }
        return false;
    }

    /** One debug/hud.jsonl row per click on the map screen while Debug capture is on. */
    private void logClick(MouseButtonEvent e, String hit) {
        if (!DebugStreams.on(Stream.EVENTS)) return;
        DebugLogger.hud(Session.baseRow("map_click")
                .put("button", e.button())
                .put("x", e.x())
                .put("y", e.y())
                .put("hit", hit)
                .put("menuOpen", menu.isOpen())
                .put("world", String.valueOf(nav.world()))
                .put("layer", String.valueOf(nav.layer())));
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT || e.button() == InputConstants.MOUSE_BUTTON_MIDDLE)
            dragging = false;
        paint.release();
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT && nav.world() != null) {
            if (MapRoutesPanel.editor()
                    .release(
                            RouteStore.get(nav.world()),
                            nav.world(),
                            RouteEditor.proj(overlayView((int) e.x(), (int) e.y())),
                            e.x(),
                            e.y())) RouteStore.changed(nav.world());
        }
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT && MapMenus.release())
            return true; // a menu slider was let go
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT && MapMenus.drag(e.x())) return true; // a menu slider handle
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT
                && MapRoutesPanel.editor().dragging()
                && nav.world() != null) { // a route point is being moved
            MapRoutesPanel.editor()
                    .drag(
                            RouteStore.get(nav.world()),
                            nav.world(),
                            RouteEditor.proj(overlayView((int) e.x(), (int) e.y())),
                            e.x(),
                            e.y());
            return true;
        }
        if (dragging
                && (e.button() == InputConstants.MOUSE_BUTTON_LEFT
                        || e.button() == InputConstants.MOUSE_BUTTON_MIDDLE)) {
            MapRoutesPanel.editor().panned(dx, dy);
            view().pan(dx, dy);
            return true;
        }
        if (paint.on() && paint.dragging()) {
            paint.mapDrag(overlayView((int) e.x(), (int) e.y()), e.x(), e.y());
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (paint.on() && paint.scrolled(mx, my, sy)) return true;
        if (MapWaypointsPanel.scrolled(mx, my, sy) || MapRoutesPanel.scrolled(mx, my, sy)) return true;
        if (frame.inMap(mx, my) && sy != 0) {
            view().zoomAt(sy > 0 ? 1 : -1, mx, my, frame.vcx(), frame.vcz());
            menu.close();
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (search.keyPressed(e)) return true;
        if (MapWaypointsPanel.key(e)) return true;
        if (nav.world() != null && MapRoutesPanel.key(e, nav.world(), RouteStore.get(nav.world()))) return true;
        if (paint.keyPressed(e, nav.world())) return true;
        if (e.key() == InputConstants.KEY_ESCAPE
                && MapRoutesPanel.editor().editing(nav.world()) >= 0
                && !menu.isOpen()
                && popups.openKind() == null
                && !popups.presetsOpen()
                && !MapMenus.closePopovers()) {
            MapRoutesPanel.editor().stop(); // Esc ends editing a route first
            return true;
        }
        if (e.key() == InputConstants.KEY_ESCAPE && MapMenus.closePopovers()) return true;
        if (e.key() == InputConstants.KEY_ESCAPE && paint.on() && !menu.isOpen()) {
            paint.leave();
            return true;
        }
        if (e.key() == InputConstants.KEY_ESCAPE && (closeMenu() || popups.closeOne())) return true;
        if (e.key() == InputConstants.KEY_SPACE) {
            centreOnMe();
            return true;
        }
        if (e.key() == InputConstants.KEY_N && !e.hasControlDown() && !e.hasAltDown()) {
            cyclePending(!e.hasShiftDown());
            return true;
        }
        if (e.key() == InputConstants.KEY_PAGEUP) {
            nav.stepBand(1);
            return true;
        }
        if (e.key() == InputConstants.KEY_PAGEDOWN) {
            nav.stepBand(-1);
            return true;
        }
        if (KeyBindings.openMap() != null && KeyBindings.openMap().matches(e)) {
            onClose();
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        if (search.charTyped(e)) return true;
        if (MapRoutesPanel.chr(e) || MapWaypointsPanel.chr(e)) return true;
        if (paint.charTyped(e)) return true;
        return super.charTyped(e);
    }

    /**
     * "Next pending" (N, Shift+N for back, or the status line's button / left and right click): centres the map on the next pending
     * ("?") chest, nearest to you first; zooms in to at least 1 px per block so the icon shows.
     */
    private void cyclePending(boolean forward) {
        if (nav.world() == null) return;
        Minecraft mc = Minecraft.getInstance();
        boolean here = mc.player != null && nav.world().equals(MapModule.drawWorld());
        double ppx = here ? mc.player.getX() : view().cx(), ppz = here ? mc.player.getZ() : view().cz();
        List<PendingCycle.Target> targets = PendingTargets.of(nav.world());
        long now = System.currentTimeMillis();
        PendingCycle.Pick pick = forward ? cycle.next(targets, ppx, ppz, now) : cycle.back(targets, ppx, ppz, now);
        pending.record(pick, now);
        if (pick == null) return;
        view().setCx(pick.target().x());
        view().setCz(pick.target().z());
        frame.zoomInTo(view(), 1);
    }

    /** Editing a route: a left press on a point grabs it, on empty map pans (and adds a point if it was a click); a right click removes a point. */
    private boolean editRouteClick(MouseButtonEvent e, boolean left, boolean right) {
        String w = nav.world();
        RouteEditor ed = MapRoutesPanel.editor();
        if (w == null || ed.editing(w) < 0) return false;
        RouteEditor.Proj p = RouteEditor.proj(overlayView((int) e.x(), (int) e.y()));
        Routes routes = RouteStore.get(w);
        if (left) {
            RouteEditor.Press pr = ed.press(routes, w, p, e.x(), e.y());
            if (pr == RouteEditor.Press.NONE) return false;
            dragging = pr == RouteEditor.Press.EMPTY;
            logClick(e, pr == RouteEditor.Press.POINT ? "route:point" : "route:pan");
            return true;
        }
        if (right && ed.remove(routes, w, p, e.x(), e.y())) {
            RouteStore.changed(w);
            logClick(e, "route:remove");
            return true;
        }
        return false;
    }

    private MapOverlayView overlayView(int mx, int my) {
        return overlayView(frame, mx, my);
    }

    private MapOverlayView overlayView(MapFrame f, int mx, int my) {
        return MapOverlayView.of(
                view(), f.vcx(), f.vcz(), nav.world(), nav.layer(), f.vx(), f.vy(), f.vw(), f.vh(), mx, my);
    }

    /** A search result was taken: centre on it, zoom in to at least 1 px per block (so single icons show) and, for a buried ore vein seen from the surface, switch to the caves layer. */
    /** Centres on the box and zooms to the largest step that shows all of it (a margin of 24 px). */
    private void fitBounds(double minX, double minZ, double maxX, double maxZ) {
        frame.fitBounds(view(), minX, minZ, maxX, maxZ);
    }

    private void goTo(MapSearch.Candidate c) {
        AtlasLayer atlasLayer = AtlasSearch.layerOf(c);
        if (atlasLayer != null) { // an atlas name: fit its shape and pulse its outline
            AtlasData d = MapAtlasState.data();
            AtlasItem it = d == null ? null : d.find(nav.world(), atlasLayer, c.name(), c.x(), c.z());
            if (it != null && it.hasShape()) {
                fitBounds(it.minX(), it.minZ(), it.maxX(), it.maxZ());
                MapAtlasState.highlight(it);
                return;
            }
        }
        view().setCx(c.x());
        view().setCz(c.z());
        frame.zoomInTo(view(), 1);
        if (c.underground() && MapLayers.SURFACE.equals(nav.layer()) && nav.preset() == null)
            nav.setMode(MapLayers.CAVE); // a preset keeps its layer
    }

    /** A waypoint row of the Waypoints panel was clicked: centre the map on it. */
    private void centreOnPlace(WikiData.Place p) {
        view().setCx(p.x() + 0.5);
        view().setCz(p.z() + 0.5);
    }

    /** "Mark map centre": the point under the middle of the map becomes a waypoint. */
    private void markCentre() {
        int bx = (int) Math.floor(view().cx()), bz = (int) Math.floor(view().cz());
        MapActions.placeWaypoint(bx, surfaceY(bx, bz), bz, false);
    }

    private void openMenu(int x, int y) {
        int bx = (int) Math.floor(view().worldX(x, frame.vcx())), bz = (int) Math.floor(view().worldZ(y, frame.vcz()));
        WikiData.Place marker = extraAt(x, y);
        WikiData.Place kept = marker == null ? keptAt(x, y) : null;
        menu.open(
                x,
                y,
                bx,
                bz,
                surfaceY(bx, bz),
                frame,
                menuWidth(marker, kept),
                marker,
                marker == null ? null : Waypoints.removeLabel(marker),
                kept);
    }

    /** The permanent waypoint drawn under the pointer, or null. */
    private WikiData.Place keptAt(int sx, int sy) {
        return Waypoints.keptNear(
                nav.world(),
                x -> Math.round(view().screenX(x + 0.5, frame.vcx())),
                z -> Math.round(view().screenZ(z + 0.5, frame.vcz())),
                sx,
                sy,
                EXTRA_HIT);
    }

    /** The marker another module draws (a marked shop) under the pointer, or null. */
    private WikiData.Place extraAt(int sx, int sy) {
        return Waypoints.extraNear(
                nav.world(),
                x -> Math.round(view().screenX(x + 0.5, frame.vcx())),
                z -> Math.round(view().screenZ(z + 0.5, frame.vcz())),
                sx,
                sy,
                EXTRA_HIT);
    }

    private int menuWidth() {
        return menuWidth(menu.extra(), menu.kept());
    }

    private int menuWidth(WikiData.Place extra, WikiData.Place kept) {
        int w = 0;
        for (String item : CoordsMenu.ITEMS) w = Math.max(w, font.width(item));
        if (extra != null) w = Math.max(w, font.width(Waypoints.removeLabel(extra)));
        else if (kept != null) for (String item : CoordsMenu.KEPT_ITEMS) w = Math.max(w, font.width(item));
        return w + 12;
    }

    /** Right-click on a dungeon map: the dialog for a new point of interest at that spot (the floor height shown there, else the player's). */
    private void addPoi(int sx, int sy) {
        int bx = (int) Math.floor(view().worldX(sx, frame.vcx())),
                bz = (int) Math.floor(view().worldZ(sy, frame.vcz()));
        MapActions.addPoi(minecraft, this, nav.world(), bx, surfaceY(bx, bz), bz);
    }

    private void setWaypoint(boolean keep) {
        MapActions.placeWaypoint(menu.bx(), menu.floorY(), menu.bz(), keep);
    }

    private void copyCoords() {
        MapActions.copy(minecraft, menu.coordsText());
    }

    // ------------------------------------------------------------------ data lookups

    /** Height of a block column's shown floor (surface, cave floor, band floor) from the cached chunks, or null. */
    private Integer surfaceY(int bx, int bz) {
        ChunkBlocks b = ChunkBlockCache.get(nav.world(), nav.layer(), bx >> 4, bz >> 4);
        if (b == null) return null;
        short y = b.y[(bz & 15) * 16 + (bx & 15)];
        return y == ChunkBlocks.NO_HEIGHT ? null : (int) y;
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        mouseX = mx;
        mouseY = my;
        long now = System.currentTimeMillis();
        if (tilesView.due(now)) refreshOnDisk();
        nav.updateLayer();
        g.fill(frame.px(), frame.py(), frame.px() + frame.pw(), frame.py() + frame.ph(), BG);
        g.fill(frame.px(), frame.py(), frame.px() + 2, frame.py() + frame.ph(), ACCENT);
        MainTabs.draw(g, font, frame.px(), frame.py(), frame.pw(), "map", mx, my);
        g.fill(frame.vx() - 1, frame.vy() - 1, frame.vx() + frame.vw() + 1, frame.vy() + frame.vh() + 1, 0xFF2A3342);
        g.fill(frame.vx(), frame.vy(), frame.vx() + frame.vw(), frame.vy() + frame.vh(), MapTilesView.MAP_BG);
        TileStore store = MapModule.live();
        if (store == null) {
            StatPanel.text(
                    g,
                    font,
                    "§7The map module is not running.",
                    frame.vx() + 8,
                    frame.vy() + 8,
                    StatPanel.MUTED,
                    false);
        } else {
            g.enableScissor(frame.vx(), frame.vy(), frame.vx() + frame.vw(), frame.vy() + frame.vh());
            int tiles = tilesView.draw(g, store, nav, frame);
            MapChromeView.drawGrid(g, view(), frame);
            MapRegionSync.apply(paint, nav.world());
            MapOverlaysView.draw(
                    g,
                    font,
                    frame,
                    nav,
                    new MapOverlaysView.Hooks(
                            search,
                            PaintButton.waypointsTop(),
                            () -> tilesView.drawMask(g, nav, frame),
                            this::centreOnPlace,
                            this::markCentre,
                            false),
                    mouseX,
                    mouseY,
                    pt);
            RouteDraw.draw(
                    g,
                    font,
                    overlayView(mx, my),
                    RouteStore.get(nav.world()),
                    MapRoutesPanel.editor().editing(nav.world()),
                    false);
            MapRoutesPanel.draw(g, font, frame.vx(), frame.vy(), frame.vw(), mx, my, nav.world());
            MapPoiOverlay.draw(g, font, overlayView(mx, my));
            MapBeaconOverlay.draw(g, font, overlayView(mx, my));
            if (paint.on()) paint.drawMap(g, overlayView(mx, my));
            g.disableScissor();
            if (paint.on()) paint.drawPanel(g, font, overlayView(mx, my), mx, my);
            if (tiles == 0) {
                g.centeredText(
                        font,
                        "§7No map data for " + worldName(nav.world()) + " / " + MapLayers.label(nav.layer())
                                + " here yet — explore it with the HUD module on.",
                        frame.vx() + frame.vw() / 2,
                        frame.vy() + frame.vh() / 2 - 4,
                        StatPanel.MUTED);
            }
            MapChromeView.drawScaleBar(g, font, view(), frame);
            if (Settings.MAP_COMPASS.get()) MapChromeView.drawCompass(g, font, frame);
            if (Settings.MAP_PACK_WARNING.get() && MapModule.packBanner() != null)
                MapChromeView.drawPackBanner(g, font, frame, MapModule.packBanner(), MapModule.packBannerTip(), mx, my);
            MapPendingView.draw(g, font, frame, pending, nav.world(), search.active(), now, mouseX, mouseY);
            if (MapTools.showSources()) MapChromeView.drawLegend(g, font, frame);
        }
        MapReadoutView.Ctx rc =
                new MapReadoutView.Ctx(frame, view(), nav.world(), nav.layer(), layerText(), menu.isOpen());
        MapReadoutView.draw(g, font, rc, lookups, paint, paint.on() ? overlayView(mx, my) : null, mx, my);
        MapReadoutView.drawDevTooltip(g, font, rc, paint, mx, my);
        MapPopupsView.drawChips(
                g,
                font,
                chips(),
                frame.py(),
                frame.ph(),
                mx,
                my,
                c -> MapPopupsView.chipSelected(c, nav, popups),
                this::chipLocked);
        paintButton.sync(frame);
        super.extractRenderState(g, mx, my, pt);
        if (menu.isOpen()) MapPopupsView.drawMenu(g, font, menu, menuWidth(), menu.choice(mx, my, menuWidth()));
        if (popups.openKind() != null) MapPopupsView.drawInstances(g, font, nav, popups, bar, frame, mx, my);
        if (popups.presetsOpen()) MapPopupsView.drawPresets(g, font, nav, popups, bar, frame, mx, my);
    }

    /**
     * The map as {@link MoveMap} draws it on the HUD while the player moves: only the map, {@value MapFrame#COMPACT_PERCENT} % of its
     * size in the bottom right corner, every draw of it at {@value MoveFade#FADED_PERCENT} % opacity (a {@link FadedGraphics}); no tabs,
     * buttons, panels, readouts or tooltips. The view follows the player when it shows the player's own world.
     */
    void drawHud(GuiGraphicsExtractor real, float pt) {
        long now = System.currentTimeMillis();
        if (tilesView.due(now)) refreshOnDisk();
        nav.updateLayer();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && nav.world() != null && nav.world().equals(MapModule.drawWorld())) {
            view().setCx(mc.player.getX());
            view().setCz(mc.player.getZ());
        }
        TileStore store = MapModule.live();
        if (store == null) return;
        MapFrame f = MapFrame.compact(real.guiWidth(), real.guiHeight(), frame);
        GuiGraphicsExtractor g = FadedGraphics.of(real, -10000, -10000, MoveFade.FADED_ALPHA);
        g.fill(f.vx() - 1, f.vy() - 1, f.vx() + f.vw() + 1, f.vy() + f.vh() + 1, 0xFF2A3342);
        g.fill(f.vx(), f.vy(), f.vx() + f.vw(), f.vy() + f.vh(), MapTilesView.MAP_BG);
        g.enableScissor(f.vx(), f.vy(), f.vx() + f.vw(), f.vy() + f.vh());
        tilesView.draw(g, store, nav, f);
        MapChromeView.drawGrid(g, view(), f);
        MapOverlaysView.draw(
                g,
                font,
                f,
                nav,
                new MapOverlaysView.Hooks(
                        search,
                        PaintButton.waypointsTop(),
                        () -> tilesView.drawMask(g, nav, f),
                        p -> {},
                        () -> {},
                        true),
                -10000,
                -10000,
                pt);
        MapOverlayView ov = overlayView(f, -10000, -10000);
        RouteDraw.draw(g, font, ov, RouteStore.get(nav.world()), -1, false);
        MapPoiOverlay.draw(g, font, ov);
        MapBeaconOverlay.draw(g, font, ov);
        g.disableScissor();
        MapChromeView.drawScaleBar(g, font, view(), f);
        if (Settings.MAP_COMPASS.get()) MapChromeView.drawCompass(g, font, f);
    }

    private String layerText() {
        return ReadoutText.layerText(nav.layer(), nav.mode(), nav.presetView());
    }

    private final MapReadoutView.Lookups lookups = new MapReadoutView.Lookups() {
        @Override
        public Integer surfaceY(int bx, int bz) {
            return GuiMap.this.surfaceY(bx, bz);
        }

        @Override
        public MapSource sourceAt(int bx, int bz) {
            return tilesView.sourceAt(nav, bx, bz);
        }
    };

    private static String worldName(String id) {
        return DungeonWorlds.label(id);
    }

    @Override
    public void removed() {
        if (heldMoveKeys) MoveKeys.release(minecraft); // the game sets the keys that are still held again
        heldMoveKeys = false;
        dragging = false;
        MapWaypointsPanel.clearAreas();
        MapRoutesPanel.clearAreas();
        search.close();
        paint.leave();
    }

    /** Back and Escape close the menu. */
    @Override
    public void onClose() {
        minecraft.gui.setScreen(null);
    }
}
