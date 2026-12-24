package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.api.v0.ui.CanvasDraw;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiInput;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiScreenModel;
import com.drtheory.companion.core.diag.ChannelRow;
import com.drtheory.companion.core.diag.Channels;
import com.drtheory.companion.core.domain.world.MapLayers;
import com.drtheory.companion.core.domain.world.MapView;
import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.map.AutoLayers;
import com.drtheory.companion.feature.map.ChunkBlockCache;
import com.drtheory.companion.feature.map.ChunkBlocks;
import com.drtheory.companion.feature.map.DungeonWorlds;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapSearch;
import com.drtheory.companion.feature.map.MapSettings;
import com.drtheory.companion.feature.map.MapSource;
import com.drtheory.companion.feature.map.MapTokens;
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
import com.drtheory.companion.platform.MoveKeys;
import com.drtheory.companion.platform.input.KeyBindings;
import com.drtheory.companion.platform.session.Session;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.FieldFocus;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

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
 * <p>
 * A full-window SCREEN contribution ({@link #ID}) of the UI host: the model is one {@link UiNode.Canvas} that fills the body, so the
 * map and everything on it (chips, menus, panels, popovers) is drawn through the {@link Painter} in canvas-local coordinates; the host
 * draws the frame, the main tabs, the Wiki / Move HUD / Settings buttons and the Close button. One object lives for the session, so
 * the view, the layer and the panels survive closing and reopening ({@link MoveMap} reopens it).
 */
public final class GuiMap implements UiInput {

    /** The contribution id. */
    public static final Id ID = Id.of("map", "screen");

    /** The key of the canvas and of the menu tab. */
    private static final String KEY = "map";

    private static ModuleContext.@Nullable Ui ui;
    private static @Nullable GuiMap running;

    private final ToIntFunction<String> textWidth;
    /** The tick (of {@link #tick}) in which the host last rebuilt the model: the screen is open while it keeps doing so. */
    private long builtAt = -10;

    private long ticks;

    private final InstanceMaps instances = new InstanceMaps(DungeonWorlds::dungeons, System::currentTimeMillis, 2000L);
    private final MapTilesView tilesView = new MapTilesView();

    private MapFrame frame = MapFrame.of(0, 0, false);
    private final ChipBar bar;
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
    private final Popups popups;
    private final MapSearchBox search = new MapSearchBox(this::goTo);
    private final MapScreenTools paint = MapToolsHook.newScreen();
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

    /** The map screen; {@code textWidth} measures a string in the game's font (the chip bar and the menus size themselves by it). */
    GuiMap(ToIntFunction<String> textWidth) {
        this.textWidth = textWidth;
        this.bar = new ChipBar(textWidth::applyAsInt);
        this.popups = new Popups(bar, instances, nav, textWidth::applyAsInt);
    }

    /** Registers the screen's contribution and the small map of {@link MoveMap}. */
    public static void register(ModuleContext ctx) {
        ui = ctx.ui();
        GuiMap m = new GuiMap(s -> Minecraft.getInstance().font.width(s));
        running = m;
        ctx.ui().contribute(m.contribution());
        ctx.ui().contribute(MoveMap.contribution());
    }

    /** The map screen of this session, or null before {@link #register}. */
    static @Nullable GuiMap running() {
        return running;
    }

    /** The menu tab's screen: the map over {@code from} (null when no host is bound). */
    public static @Nullable Screen screenFor(Screen from) {
        return ui == null ? null : ui.screen(ID, from);
    }

    /** Opens the map over the current screen (the key, {@link MoveMap}'s reopening). */
    public static void open() {
        if (ui != null) ui.openScreen(ID, null);
    }

    UiContribution contribution() {
        return UiContribution.screen(ID, 0, this::model, this).asFullWindow();
    }

    /** The model: one canvas that fills the body. The host rebuilds it every tick while the screen is open. */
    UiScreenModel model() {
        builtAt = ticks;
        return new UiScreenModel(
                Component.literal("DRT Companion"),
                List.of(),
                null,
                KEY,
                new UiNode.Canvas(KEY, UiNode.Canvas.FILL, UiNode.Canvas.FILL, CanvasDraw.hover(this::draw)),
                List.of(new UiNode.Button(UiScreenModel.CLOSE, Component.literal("Close"))));
    }

    /** Whether the host has rebuilt the model within the last two ticks: the map screen is up. */
    boolean isOpen() {
        return builtAt >= ticks - 2;
    }

    MapNav nav() {
        return nav;
    }

    /** Whether the coordinates menu (right click) is open. */
    boolean menuOpen() {
        return menu.isOpen();
    }

    /** The frame of the last draw: the size {@link MoveMap}'s small map takes after. */
    MapFrame frame() {
        return frame;
    }

    /**
     * The module's tick: while the screen is open the movement keys still held pass to the game ("Move with the map open") unless a text
     * box has the focus. As soon as the player moves the map screen closes and {@link MoveMap} draws the small map on the HUD, to
     * reopen this screen once the player has stood still for 2 s.
     */
    void tick(Minecraft mc) {
        advance();
        if (!isOpen()) return;
        boolean pass = MapSettings.MAP_MOVE.get() && !typing() && !paint.on();
        boolean moving = false;
        if (pass) moving = MoveKeys.follow(mc);
        else if (heldMoveKeys) MoveKeys.release(mc);
        heldMoveKeys = pass;
        if (moving) MoveMap.park(mc, this);
    }

    /** One client tick passed (what {@link #isOpen} counts). */
    void advance() {
        ticks++;
    }

    /** Whether a text box of the map has the focus: what is typed goes into it, never to the game. */
    boolean typing() {
        return search.active() || MapRoutesPanel.typing() || MapWaypointsPanel.typing() || FieldFocus.owner() != null;
    }

    /** Sizes the frame to the canvas, once per draw (and again when the chip bar changes its rows). */
    private void layout(int w, int h) {
        bar.decideRows(w, barInputs());
        frame = MapFrame.ofCanvas(w, h, bar.twoRows());
        if (nav.world() == null) {
            String here = MapModule.drawWorld();
            setWorld(here != null ? here : MapNav.lastWorld());
        }
    }

    // ------------------------------------------------------------------ state

    private MapView view() {
        return nav.view();
    }

    /** The screen the map sits on (the parent of the dialogs it opens). */
    private static @Nullable Screen screen() {
        return Minecraft.getInstance().gui.screen();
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

    private static MouseButtonEvent event(double x, double y, int button) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0));
    }

    @Override
    public boolean click(String key, double x, double y, int button) {
        return mouseClicked(event(x, y, button));
    }

    @Override
    public boolean drag(String key, double x, double y, int button, double dx, double dy) {
        return mouseDragged(event(x, y, button), dx, dy);
    }

    @Override
    public boolean release(String key, double x, double y, int button) {
        return mouseReleased(event(x, y, button));
    }

    @Override
    public boolean scroll(String key, double x, double y, double amount) {
        return mouseScrolled(x, y, amount);
    }

    @Override
    public boolean key(String key, int keyCode, int modifiers) {
        return keyPressed(new KeyEvent(keyCode, 0, modifiers));
    }

    @Override
    public boolean typed(String key, int codePoint) {
        return charTyped(new CharacterEvent(codePoint));
    }

    /**
     * Buttons here are the game's own numbers: since the SDL3 input backend (SDLEventHandler -> MouseHandler.onButton) they
     * are 1-based, left = {@link InputConstants#MOUSE_BUTTON_LEFT} (1), right = 3. The old GLFW values (0 / 1) are not
     * what a click carries.
     */
    private boolean mouseClicked(MouseButtonEvent e) {
        boolean left = e.button() == InputConstants.MOUSE_BUTTON_LEFT,
                right = e.button() == InputConstants.MOUSE_BUTTON_RIGHT;
        if (menu.isOpen()) {
            int choice = menu.choice(e.x(), e.y(), menuWidth());
            menu.close();
            WorldCatalog.Place extra = menu.extra(), kept = menu.kept();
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
        if (left && paint.buttonClicked(e.x(), e.y())) {
            menu.close();
            logClick(e, "paint:button");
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
            MapScreenTools.Click tc = paint.click(overlayView((int) e.x(), (int) e.y()), e.x(), e.y(), e.button());
            if (tc.focus() != null) fitBounds(tc.focus()[0], tc.focus()[1], tc.focus()[2], tc.focus()[3]);
            if (tc.pan()) dragging = true;
            logClick(e, tc.tag());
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
            else PoiEditor.open(screen(), nav.world(), MapPoiOverlay.hovered());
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
        if (!Channels.EVENTS.on()) return;
        Channels.EVENTS.write(new ChannelRow.Hud(Session.baseRow("map_click")
                .put("button", e.button())
                .put("x", e.x())
                .put("y", e.y())
                .put("hit", hit)
                .put("menuOpen", menu.isOpen())
                .put("world", String.valueOf(nav.world()))
                .put("layer", String.valueOf(nav.layer()))));
    }

    private boolean mouseReleased(MouseButtonEvent e) {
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
        return e.button() == InputConstants.MOUSE_BUTTON_LEFT && MapMenus.release(); // a menu slider was let go
    }

    private boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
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
        return false;
    }

    private boolean mouseScrolled(double mx, double my, double sy) {
        if (paint.on() && paint.scrolled(mx, my, sy)) return true;
        if (MapWaypointsPanel.scrolled(mx, my, sy) || MapRoutesPanel.scrolled(mx, my, sy)) return true;
        if (frame.inMap(mx, my) && sy != 0) {
            view().zoomAt(sy > 0 ? 1 : -1, mx, my, frame.vcx(), frame.vcz());
            menu.close();
            return true;
        }
        return false;
    }

    private boolean keyPressed(KeyEvent e) {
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
            close();
            return true;
        }
        return false; // Escape then closes the screen (the host)
    }

    private boolean charTyped(CharacterEvent e) {
        if (search.charTyped(e)) return true;
        if (MapRoutesPanel.chr(e) || MapWaypointsPanel.chr(e)) return true;
        return paint.charTyped(e);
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
    private void centreOnPlace(WorldCatalog.Place p) {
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
        WorldCatalog.Place marker = extraAt(x, y);
        WorldCatalog.Place kept = marker == null ? keptAt(x, y) : null;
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
    private WorldCatalog.Place keptAt(int sx, int sy) {
        return Waypoints.keptNear(
                nav.world(),
                x -> Math.round(view().screenX(x + 0.5, frame.vcx())),
                z -> Math.round(view().screenZ(z + 0.5, frame.vcz())),
                sx,
                sy,
                EXTRA_HIT);
    }

    /** The marker another module draws (a marked shop) under the pointer, or null. */
    private WorldCatalog.Place extraAt(int sx, int sy) {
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

    private int menuWidth(WorldCatalog.Place extra, WorldCatalog.Place kept) {
        int w = 0;
        for (String item : CoordsMenu.ITEMS) w = Math.max(w, textWidth.applyAsInt(item));
        if (extra != null) w = Math.max(w, textWidth.applyAsInt(Waypoints.removeLabel(extra)));
        else if (kept != null) for (String item : CoordsMenu.KEPT_ITEMS) w = Math.max(w, textWidth.applyAsInt(item));
        return w + 12;
    }

    /** Right-click on a dungeon map: the dialog for a new point of interest at that spot (the floor height shown there, else the player's). */
    private void addPoi(int sx, int sy) {
        int bx = (int) Math.floor(view().worldX(sx, frame.vcx())),
                bz = (int) Math.floor(view().worldZ(sy, frame.vcz()));
        MapActions.addPoi(Minecraft.getInstance(), screen(), nav.world(), bx, surfaceY(bx, bz), bz);
    }

    private void setWaypoint(boolean keep) {
        MapActions.placeWaypoint(menu.bx(), menu.floorY(), menu.bz(), keep);
    }

    private void copyCoords() {
        MapActions.copy(Minecraft.getInstance(), menu.coordsText());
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

    /** The mouse value of a pointer outside the canvas: far from every area. */
    private static final int FAR = -10000;

    private void draw(Painter g, int w, int h, float pt, int mxIn, int myIn) {
        int mx = mxIn == CanvasDraw.OUTSIDE ? FAR : mxIn, my = myIn == CanvasDraw.OUTSIDE ? FAR : myIn;
        layout(w, h);
        mouseX = mx;
        mouseY = my;
        tilesView.lazyBlocks(true);
        long now = System.currentTimeMillis();
        if (tilesView.due(now)) refreshOnDisk();
        nav.updateLayer();
        g.fill(frame.vx() - 1, frame.vy() - 1, frame.vw() + 2, frame.vh() + 2, MapTokens.RULE);
        g.fill(frame.vx(), frame.vy(), frame.vw(), frame.vh(), MapTilesView.MAP_BG);
        TileStore store = MapModule.live();
        if (store == null) {
            g.text(
                    Component.literal("§7The map module is not running."),
                    frame.vx() + 8,
                    frame.vy() + 8,
                    CoreTokens.FAINT);
        } else {
            g.pushClip(frame.vx(), frame.vy(), frame.vw(), frame.vh());
            int tiles = tilesView.draw(g, store, nav, frame);
            MapChromeView.drawGrid(g, view(), frame);
            MapRegionSync.apply(paint, nav.world());
            MapOverlaysView.draw(
                    g,
                    frame,
                    nav,
                    new MapOverlaysView.Hooks(
                            search,
                            MapToolsHook.waypointsTop(),
                            () -> tilesView.drawMask(g, nav, frame),
                            this::centreOnPlace,
                            this::markCentre,
                            false),
                    mouseX,
                    mouseY,
                    pt);
            RouteDraw.draw(
                    g,
                    overlayView(mx, my),
                    RouteStore.get(nav.world()),
                    MapRoutesPanel.editor().editing(nav.world()),
                    false);
            MapRoutesPanel.draw(g, frame.vx(), frame.vy(), frame.vw(), mx, my, nav.world());
            MapPoiOverlay.draw(g, overlayView(mx, my));
            MapBeaconOverlay.draw(g, overlayView(mx, my));
            if (paint.on()) paint.drawMap(g, overlayView(mx, my));
            g.popClip();
            if (paint.on()) paint.drawPanel(g, overlayView(mx, my), mx, my);
            if (tiles == 0) {
                Component none = Component.literal("§7No map data for " + worldName(nav.world()) + " / "
                        + MapLayers.label(nav.layer()) + " here yet — explore it with the HUD module on.");
                g.text(
                        none,
                        frame.vx() + (frame.vw() - g.width(none)) / 2,
                        frame.vy() + frame.vh() / 2 - 4,
                        CoreTokens.FAINT);
            }
            MapChromeView.drawScaleBar(g, view(), frame);
            if (MapSettings.MAP_COMPASS.get()) MapChromeView.drawCompass(g, frame);
            if (MapSettings.MAP_PACK_WARNING.get() && MapModule.packBanner() != null)
                MapChromeView.drawPackBanner(g, frame, MapModule.packBanner(), MapModule.packBannerTip(), mx, my);
            MapPendingView.draw(g, frame, pending, nav.world(), search.active(), now, mouseX, mouseY);
            if (MapToolsHook.showSources()) MapChromeView.drawLegend(g, frame);
        }
        MapReadoutView.Ctx rc =
                new MapReadoutView.Ctx(frame, view(), nav.world(), nav.layer(), layerText(), menu.isOpen());
        MapReadoutView.draw(g, rc, lookups, paint, paint.on() ? overlayView(mx, my) : null, mx, my);
        MapReadoutView.drawDevTooltip(g, rc, paint, mx, my);
        MapPopupsView.drawChips(
                g,
                chips(),
                frame.py(),
                frame.ph(),
                mx,
                my,
                c -> MapPopupsView.chipSelected(c, nav, popups),
                this::chipLocked);
        paint.sync(frame);
        paint.drawButton(g, mx, my);
        if (menu.isOpen()) MapPopupsView.drawMenu(g, menu, menuWidth(), menu.choice(mx, my, menuWidth()));
        if (popups.openKind() != null) MapPopupsView.drawInstances(g, nav, popups, bar, frame, mx, my);
        if (popups.presetsOpen()) MapPopupsView.drawPresets(g, nav, popups, bar, frame, mx, my);
    }

    /**
     * The map as {@link MoveMap} draws it on the HUD while the player moves: only the map, {@value MapFrame#COMPACT_PERCENT} % of its
     * size, filling the {@code w x h} canvas, every draw of it at {@value MoveFade#FADED_PERCENT} % opacity; no tabs, buttons, panels,
     * readouts or tooltips. The view follows the player when it shows the player's own world.
     */
    void drawHud(Painter g, int w, int h, float pt) {
        long now = System.currentTimeMillis();
        tilesView.lazyBlocks(false);
        if (tilesView.due(now)) refreshOnDisk();
        nav.updateLayer();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && nav.world() != null && nav.world().equals(MapModule.drawWorld())) {
            view().setCx(mc.player.getX());
            view().setCz(mc.player.getZ());
        }
        TileStore store = MapModule.live();
        if (store == null) return;
        MapFrame f = MapFrame.sized(w, h);
        g.pushAlpha(MoveFade.FADED_ALPHA);
        try {
            g.fill(f.vx() - 1, f.vy() - 1, f.vw() + 2, f.vh() + 2, MapTokens.RULE);
            g.fill(f.vx(), f.vy(), f.vw(), f.vh(), MapTilesView.MAP_BG);
            g.pushClip(f.vx(), f.vy(), f.vw(), f.vh());
            tilesView.draw(g, store, nav, f);
            MapChromeView.drawGrid(g, view(), f);
            MapOverlaysView.draw(
                    g,
                    f,
                    nav,
                    new MapOverlaysView.Hooks(
                            search,
                            MapToolsHook.waypointsTop(),
                            () -> tilesView.drawMask(g, nav, f),
                            p -> {},
                            () -> {},
                            true),
                    FAR,
                    FAR,
                    pt);
            MapOverlayView ov = overlayView(f, FAR, FAR);
            RouteDraw.draw(g, ov, RouteStore.get(nav.world()), -1, false);
            MapPoiOverlay.draw(g, ov);
            MapBeaconOverlay.draw(g, ov);
            g.popClip();
            MapChromeView.drawScaleBar(g, view(), f);
            if (MapSettings.MAP_COMPASS.get()) MapChromeView.drawCompass(g, f);
        } finally {
            g.popAlpha();
        }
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

    /** Closes the map screen at once (the map key). */
    private void close() {
        closed();
        Minecraft.getInstance().gui.setScreen(null);
    }

    /** The screen closed (Escape, the Close button, the map key) or {@link MoveMap} parked it: let go of the keys and the open boxes. */
    @Override
    public void closed() {
        if (heldMoveKeys) MoveKeys.release(Minecraft.getInstance()); // the game sets the keys that are still held again
        heldMoveKeys = false;
        dragging = false;
        MapWaypointsPanel.clearAreas();
        MapRoutesPanel.clearAreas();
        search.close();
        paint.leave();
        builtAt = -10;
    }
}
