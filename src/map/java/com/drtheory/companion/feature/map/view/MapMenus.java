package com.drtheory.companion.feature.map.view;

import static com.drtheory.companion.ui.CoreTokens.TEXT;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.config.MiniMapConfig;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.domain.world.MapWorld;
import com.drtheory.companion.feature.map.MapConfigSection;
import com.drtheory.companion.feature.map.MapIconKeys;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.MenuGeom;
import com.drtheory.companion.feature.map.MenuGeom.Rect;
import com.drtheory.companion.feature.map.RangeSlider;
import com.drtheory.companion.feature.map.WorldOptions;
import com.drtheory.companion.feature.map.atlas.Alignment;
import com.drtheory.companion.feature.map.atlas.RegionMode;
import com.drtheory.companion.feature.map.markers.ChestKeyFilter;
import com.drtheory.companion.feature.map.markers.LevelFilter;
import com.drtheory.companion.feature.map.markers.Marker;
import com.drtheory.companion.feature.map.markers.MarkerGroup;
import com.drtheory.companion.feature.map.markers.MarkerMenu;
import com.drtheory.companion.feature.map.markers.MarkerSet;
import com.drtheory.companion.feature.map.markers.MarkerStore;
import com.drtheory.companion.feature.map.obs.chests.api.ChestKeys;
import com.drtheory.companion.feature.map.obs.spawns.api.SpawnLevels;
import com.drtheory.companion.feature.map.waypoints.api.WaypointsPanel;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/**
 * The fullscreen map's menu row at the bottom left of the map, after the owner's webapp: MARKERS (a popover that opens upward with
 * flat rows (Hearthstones, NPCs) and a flyout to the right of a parent row: Dungeons, Chests as a tier x type grid, Mobs ... Ores), the region button (cycles Regions:
 * Off / Regions / Sub-Regions; its panel above it holds the Territories row and, in Sub-Regions mode, the tier and alignment
 * filters), MINIMAP (what the minimap overlays) and, when the advanced setting is on, the map tools
 * (Export, Rescan). Everything it draws registers its click area in the same frame, so a click is handled from what the player saw;
 * {@link #over} tells the map under it to ignore the point. What the rows mean lives in {@link MarkerMenu} / {@code MarkerFilter},
 * {@link MapAtlasState}; the other map switches are rows of Settings → Map ({@link MapLayerToggles}).
 */
public final class MapMenus {

    private enum Open {
        NONE,
        MARKERS,
        MINIMAP
    }

    private record Hit(Rect r, Runnable action) {}

    private static final int BTN_H = 14, ROW = 13, PAD = 6, BOX = 9, ICON = 11;
    private static final ColourToken BG = CoreTokens.POPUP,
            MUTED = MapTokens.MUTED_GREY,
            HOVER = MapTokens.HOVER_ROW,
            EDGE = MapTokens.LIGHT_GREY;
    private static final ColourToken MARKERS_ACCENT = CoreTokens.ACCENT,
            REGION_ACCENT = MapTokens.REGION_ACCENT,
            MINIMAP_ACCENT = MapTokens.MINIMAP_ACCENT;

    private static Open open = Open.NONE;
    private static int flyout = -1;
    private static final List<Hit> HITS = new ArrayList<>();
    private static final List<Rect> PANELS = new ArrayList<>();
    private static List<String> dungeons = List.of();
    private static MarkerSet dungeonsOf;

    private static final MarkerMenu.Persist SAVE = new MarkerMenu.Persist() {
        public void group(MarkerGroup g, boolean on) {
            CompanionConfig.setMapMarker(g.id, on);
        }

        public void leaf(String key, boolean on) {
            CompanionConfig.setMapMarker(key, on);
        }
    };

    // ------------------------------------------------------------------ input

    /** Whether the point is on a button, popover, flyout or panel of the menus (as drawn last frame). */
    public static boolean over(double mx, double my) {
        for (Rect r : PANELS) if (r.contains(mx, my)) return true;
        return WaypointsPanel.over(mx, my) || MapLayerList.panelOver(mx, my);
    }

    /**
     * A click on the map screen. A left click on a menu part acts and is used; any other click on one is used and ignored; a left click
     * elsewhere closes an open popover and is not used (the map still gets it).
     */
    public static boolean click(double mx, double my, boolean left) {
        if (over(mx, my)) {
            clickX = mx;
            if (left) {
                for (int i = HITS.size() - 1; i >= 0; i--) {
                    if (HITS.get(i).r().contains(mx, my)) {
                        HITS.get(i).action().run();
                        break;
                    }
                }
            }
            return true;
        }
        if (left && open != Open.NONE) closePopovers();
        return false;
    }

    /** The x of the click being handled (a slider's press reads it). */
    private static double clickX;
    /**
     * The slider being dragged (-1 none) and its handle; each slider's track as drawn last frame. The Chests flyout has {@link #SL_COUNT} and
     * {@link #SL_CHANCE}, the Mobs and Elites flyouts a Level slider each ({@link #SL_MOBS}, {@link #SL_ELITES}).
     */
    private static final int SL_COUNT = 0, SL_CHANCE = 1, SL_MOBS = 2, SL_ELITES = 3;

    private static int dragSlider = -1, dragHandle;
    private static final double[] TRACK_X0 = new double[4], TRACK_W = new double[4];

    /** A left-button drag: moves the grabbed slider handle. Returns whether one is being dragged (the map must not pan). */
    public static boolean drag(double mx) {
        if (dragSlider < 0) return false;
        applyDrag(mx);
        return true;
    }

    /** The left button went up: a dragged slider is saved. */
    public static boolean release() {
        if (dragSlider < 0) return false;
        boolean levels = dragSlider >= SL_MOBS;
        dragSlider = -1;
        if (levels) MapConfigSection.saveLevels();
        else MapConfigSection.saveChestKeys();
        return true;
    }

    private static MarkerGroup levelGroup(int id) {
        return id == SL_MOBS ? MarkerGroup.MOBS : MarkerGroup.ELITES;
    }

    private static int sliderN(int id) {
        if (id >= SL_MOBS) return SpawnLevels.MAX_LEVEL - SpawnLevels.MIN_LEVEL + 1;
        return id == SL_COUNT ? ChestKeys.MAX_COUNT - ChestKeys.MIN_COUNT + 1 : ChestKeyFilter.CHANCE_N;
    }

    private static int sliderLo(int id) {
        if (id >= SL_MOBS) return LevelFilter.lo(levelGroup(id)) - SpawnLevels.MIN_LEVEL;
        return id == SL_COUNT ? ChestKeyFilter.countLo() - ChestKeys.MIN_COUNT : ChestKeyFilter.chanceLo();
    }

    private static int sliderHi(int id) {
        if (id >= SL_MOBS) return LevelFilter.hi(levelGroup(id)) - SpawnLevels.MIN_LEVEL;
        return id == SL_COUNT ? ChestKeyFilter.countHi() - ChestKeys.MIN_COUNT : ChestKeyFilter.chanceHi();
    }

    private static void applyDrag(double x) {
        int id = dragSlider, n = sliderN(id);
        int[] r = RangeSlider.drag(TRACK_X0[id], TRACK_W[id], n, sliderLo(id), sliderHi(id), dragHandle, x);
        if (id >= SL_MOBS) LevelFilter.set(levelGroup(id), r[0] + SpawnLevels.MIN_LEVEL, r[1] + SpawnLevels.MIN_LEVEL);
        else if (id == SL_COUNT) ChestKeyFilter.setCount(r[0] + ChestKeys.MIN_COUNT, r[1] + ChestKeys.MIN_COUNT);
        else ChestKeyFilter.setChance(r[0], r[1]);
    }

    private static void press(int id) {
        dragSlider = id;
        dragHandle = RangeSlider.grab(TRACK_X0[id], TRACK_W[id], sliderN(id), sliderLo(id), sliderHi(id), clickX);
        applyDrag(clickX);
    }

    /** Closes the open popover (Escape); returns whether there was one. */
    public static boolean closePopovers() {
        boolean was = open != Open.NONE;
        open = Open.NONE;
        flyout = -1;
        return was;
    }

    private static void toggle(Open o) {
        open = open == o ? Open.NONE : o;
        flyout = -1;
    }

    // ------------------------------------------------------------------ drawing

    /** Draws the row and whatever is open; called once a frame, after the map's overlays. */
    public static void draw(Painter g, MapOverlayView v) {
        HITS.clear();
        PANELS.clear();
        int vx = v.left(), vy = v.top(), vw = v.width(), vh = v.height(), mx = v.mouseX(), my = v.mouseY();
        Rect bounds = new Rect(vx, vy, vw, vh);
        int by = vy + vh - 4 - BTN_H, x = vx + 4;
        // the row
        String world = v.world();
        int markersX = x,
                markersW =
                        button(
                                g,
                                x,
                                by,
                                "MARKERS",
                                open == Open.MARKERS,
                                MARKERS_ACCENT.argb(),
                                mx,
                                my,
                                () -> toggle(Open.MARKERS));
        x += markersW + 3;
        RegionMode mode = MapAtlasState.mode();
        int regionX = x;
        boolean regions = WorldOptions.regionsButton(world); // dungeon and conquest maps have no Regions button
        if (regions)
            x += button(
                            g,
                            x,
                            by,
                            mode.label,
                            mode != RegionMode.OFF,
                            REGION_ACCENT.argb(),
                            mx,
                            my,
                            () -> MapAtlasState.cycleMode())
                    + 3;
        int miniX = x,
                miniW =
                        button(
                                g,
                                x,
                                by,
                                "MINIMAP",
                                open == Open.MINIMAP,
                                MINIMAP_ACCENT.argb(),
                                mx,
                                my,
                                () -> toggle(Open.MINIMAP));
        x += miniW + 3;
        for (MapToolsHook.MenuButton tb :
                MapToolsHook.menuButtons()) { // the maintainer tools (maptools module), if present
            x += button(
                            g,
                            x,
                            by,
                            tb.label().get(),
                            tb.active().getAsBoolean(),
                            MapTokens.GOLD.argb(),
                            mx,
                            my,
                            tb.action())
                    + 3;
        }
        // the region panel
        if (regions) drawRegionPanel(g, regionX, by, mode, bounds, mx, my);
        // popovers
        switch (open) {
            case MARKERS -> drawMarkers(g, world, markersX, by, bounds, mx, my);
            case MINIMAP ->
                drawSwitches(g, miniX, by, bounds, MINIMAP_ACCENT.argb(), "ON THE MINIMAP", minimapRows(world), mx, my);
            default -> {}
        }
    }

    private static int button(
            Painter g, int x, int y, String label, boolean active, int accent, int mx, int my, Runnable action) {
        int w = MapDraw.width(g, label) + 12;
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + BTN_H;
        MapDraw.rect(
                g, x, y, x + w, y + BTN_H, active ? CoreTokens.SLATE_SELECTED : hov ? HOVER : MapTokens.BUTTON_IDLE);
        MapDraw.rect(g, x, y, x + w, y + 1, MapTokens.data(accent));
        MapDraw.text(g, label, x + 6, y + 3, TEXT, false);
        Rect r = new Rect(x, y, w, BTN_H);
        PANELS.add(r);
        HITS.add(new Hit(r, action));
        return w;
    }

    private static void box(Painter g, int x, int y, MarkerMenu.Tri state, int rgb) {
        MapDraw.rect(g, x, y, x + BOX, y + BOX, MapTokens.data(0xFF000000 | rgb));
        MapDraw.rect(g, x + 1, y + 1, x + BOX - 1, y + BOX - 1, CoreTokens.FIELD);
        if (state == MarkerMenu.Tri.ON)
            MapDraw.rect(g, x + 2, y + 2, x + BOX - 2, y + BOX - 2, MapTokens.data(0xFF000000 | rgb));
        else if (state == MarkerMenu.Tri.PARTIAL)
            MapDraw.rect(g, x + 2, y + BOX / 2 - 1, x + BOX - 2, y + BOX / 2 + 1, MapTokens.data(0xFF000000 | rgb));
    }

    private static MarkerMenu.Tri tri(boolean on) {
        return on ? MarkerMenu.Tri.ON : MarkerMenu.Tri.OFF;
    }

    private static Rect panel(Painter g, Rect r, int accent) {
        MapDraw.rect(g, r.x(), r.y(), r.right(), r.bottom(), BG);
        MapDraw.rect(g, r.x(), r.y(), r.x() + 1, r.bottom(), MapTokens.data(accent));
        PANELS.add(r);
        return r;
    }

    private static void rowHover(Painter g, Rect row, int mx, int my) {
        if (row.contains(mx, my)) MapDraw.rect(g, row.x() + 1, row.y(), row.right(), row.bottom(), HOVER);
    }

    // ------------------------------------------------------------------ the MINIMAP popover

    private record Sw(String label, boolean on, Runnable toggle) {}

    /** The switches of the world's minimap: the flags {@link WorldOptions#minimapAllows} lets that kind of map have (size, zoom and the like are not here). */
    static List<Sw> minimapRows(String world) {
        List<Sw> out = new ArrayList<>();
        for (MiniMapConfig.Flag f : MiniMapConfig.Flag.values()) {
            if (f == MiniMapConfig.Flag.ON
                    || f == MiniMapConfig.Flag.COORDS
                    || !WorldOptions.minimapAllows(world, f.id)) continue;
            out.add(new Sw(f.label, MiniMapConfig.on(f), () -> MiniMapConfig.set(f, !MiniMapConfig.on(f))));
        }
        return out;
    }

    private static void drawSwitches(
            Painter g, int btnX, int btnY, Rect bounds, int accent, String title, List<Sw> rows, int mx, int my) {
        int w = MapDraw.width(g, title);
        for (Sw s : rows) w = Math.max(w, MapDraw.width(g, s.label()) + BOX + 8);
        int head = title.isEmpty() ? 0 : ROW;
        int h = PAD + head + rows.size() * ROW + 4;
        Rect r = panel(
                g,
                MenuGeom.above(btnX, btnY, w + 2 * PAD + 2, h, bounds.x(), bounds.y(), bounds.right(), bounds.bottom()),
                accent);
        int y = r.y() + PAD;
        if (!title.isEmpty()) {
            MapDraw.text(g, title, r.x() + PAD + 1, y + 2, MUTED, false);
            y += ROW;
        }
        for (Sw s : rows) {
            Rect row = new Rect(r.x(), y, r.w(), ROW);
            rowHover(g, row, mx, my);
            box(g, r.x() + PAD, y + 2, tri(s.on()), accent & 0xFFFFFF);
            MapDraw.text(g, s.label(), r.x() + PAD + BOX + 5, y + 2, TEXT, false);
            HITS.add(new Hit(row, s.toggle()));
            y += ROW;
        }
    }

    // ------------------------------------------------------------------ the region button's panel

    private static void drawRegionPanel(Painter g, int x, int btnY, RegionMode mode, Rect bounds, int mx, int my) {
        if (mode != RegionMode.SUB_REGIONS) return;
        // tiers and alignments, side by side above the button
        int y;
        int tierW = MapDraw.width(g, "T5") + BOX + 2 * PAD + 14;
        int panelH = PAD + 5 * ROW + 2;
        int top = btnY - 2;
        Rect tiers = panel(g, new Rect(x, top - panelH, tierW, panelH), REGION_ACCENT.argb());
        y = tiers.y() + PAD - 2;
        for (int t = 1; t <= 5; t++) {
            int tier = t;
            Rect tr = new Rect(tiers.x(), y, tiers.w(), ROW);
            rowHover(g, tr, mx, my);
            box(g, tiers.x() + PAD, y + 2, tri(MapAtlasState.filter().tierOn(t)), Theme.tierSwatch(Tier.of(t)));
            MapDraw.rect(
                    g,
                    tiers.x() + PAD + BOX + 4,
                    y + 3,
                    tiers.x() + PAD + BOX + 11,
                    y + 10,
                    MapTokens.data(0xFF000000 | Theme.tierSwatch(Tier.of(t))));
            MapDraw.text(g, "T" + t, tiers.x() + PAD + BOX + 15, y + 2, TEXT, false);
            HITS.add(new Hit(
                    tr,
                    () -> MapAtlasState.setTier(tier, !MapAtlasState.filter().tierOn(tier))));
            y += ROW;
        }
        int alignW = 0;
        for (Alignment a : Alignment.values())
            alignW = Math.max(alignW, MapDraw.width(g, a.label.toUpperCase(Locale.ROOT)));
        alignW += BOX + 2 * PAD + 14;
        int alignH = PAD + Alignment.values().length * ROW + 2;
        Rect aligns = panel(g, new Rect(x + tierW + 2, top - alignH, alignW, alignH), REGION_ACCENT.argb());
        y = aligns.y() + PAD - 2;
        for (Alignment a : Alignment.values()) {
            Rect ar = new Rect(aligns.x(), y, aligns.w(), ROW);
            rowHover(g, ar, mx, my);
            box(g, aligns.x() + PAD, y + 2, tri(MapAtlasState.filter().alignOn(a)), a.rgb);
            MapDraw.rect(
                    g,
                    aligns.x() + PAD + BOX + 4,
                    y + 3,
                    aligns.x() + PAD + BOX + 11,
                    y + 10,
                    MapTokens.data(0xFF000000 | a.rgb));
            MapDraw.text(g, a.label.toUpperCase(Locale.ROOT), aligns.x() + PAD + BOX + 15, y + 2, TEXT, false);
            HITS.add(new Hit(
                    ar, () -> MapAtlasState.setAlign(a, !MapAtlasState.filter().alignOn(a))));
            y += ROW;
        }
    }

    // ------------------------------------------------------------------ the MARKERS popover

    private static List<String> dungeonNames() {
        MarkerSet set = MarkerStore.get();
        if (set != dungeonsOf) {
            TreeSet<String> names = new TreeSet<>();
            for (String w : new String[] {MapWorld.ANDALUCIA, MapWorld.AVALON})
                for (Marker m : set.of(w)) if (m.group() == MarkerGroup.DUNGEONS) names.add(m.name());
            dungeons = List.copyOf(names);
            dungeonsOf = set;
        }
        return dungeons;
    }

    private static void drawMarkers(Painter g, String world, int btnX, int btnY, Rect bounds, int mx, int my) {
        List<MarkerMenu.Row> rows = MarkerMenu.rows(world, dungeonNames());
        int w = 0;
        for (MarkerMenu.Row r : rows) w = Math.max(w, MapDraw.width(g, r.label()));
        w += PAD + BOX + 5 + ICON + 5 + 16 + PAD;
        int h = PAD + rows.size() * ROW + 4;
        Rect pop = panel(
                g,
                MenuGeom.above(btnX, btnY, w, h, bounds.x(), bounds.y(), bounds.right(), bounds.bottom()),
                MARKERS_ACCENT.argb());
        int y = pop.y() + PAD;
        int hovered = -1;
        int[] rowY = new int[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            MarkerMenu.Row r = rows.get(i);
            rowY[i] = y;
            Rect row = new Rect(pop.x(), y, pop.w(), ROW);
            boolean parent = !r.flat() && !r.leaves().isEmpty();
            if (row.contains(mx, my)) hovered = i;
            if (row.contains(mx, my) || flyout == i) MapDraw.rect(g, pop.x() + 1, y, pop.right(), y + ROW, HOVER);
            MarkerMenu.Tri st = MarkerMenu.state(r);
            box(g, pop.x() + PAD, y + 2, st, MARKERS_ACCENT.argb() & 0xFFFFFF);
            icon(
                    g,
                    r.group(),
                    r.group() == MarkerGroup.PONDS ? 1 : 0,
                    "",
                    pop.x() + PAD + BOX + 5 + ICON / 2,
                    y + ROW / 2);
            MapDraw.text(g, r.label(), pop.x() + PAD + BOX + 5 + ICON + 5, y + 2, TEXT, false);
            if (parent) MapDraw.text(g, "›", pop.right() - 11, y + 2, MUTED, false);
            final int idx = i;
            Rect boxRect = new Rect(pop.x(), y, PAD + BOX + 4, ROW);
            HITS.add(new Hit(boxRect, () -> MarkerMenu.toggleParent(r, SAVE)));
            HITS.add(new Hit(
                    new Rect(boxRect.right(), y, pop.w() - boxRect.w(), ROW),
                    parent ? () -> flyout = idx : () -> MarkerMenu.toggleParent(r, SAVE)));
            y += ROW;
        }
        if (hovered >= 0 && dragSlider < 0)
            flyout = !rows.get(hovered).flat() && !rows.get(hovered).leaves().isEmpty()
                    ? hovered
                    : -1; // a flat row closes the flyout
        if (flyout < 0 || flyout >= rows.size()) return;
        MarkerMenu.Row r = rows.get(flyout);
        Rect fly = r.layout() == MarkerMenu.Layout.GRID
                ? drawChests(g, world, pop, rowY[flyout], bounds, r, mx, my)
                : drawList(g, world, pop, rowY[flyout], bounds, r, mx, my);
        if (fly != null && dragSlider < 0 && !pop.contains(mx, my) && !fly.contains(mx, my)) flyout = -1;
    }

    /** A list flyout: the leaves in columns; Mobs and Elites (where the level data applies) end with their Level range slider. */
    private static Rect drawList(
            Painter g, String world, Rect pop, int rowY, Rect bounds, MarkerMenu.Row r, int mx, int my) {
        List<MarkerMenu.Leaf> leaves = r.leaves();
        int colW = MapDraw.width(g, r.label());
        for (MarkerMenu.Leaf l : leaves) colW = Math.max(colW, MapDraw.width(g, l.label()));
        colW += PAD + BOX + 5 + ICON + 5 + PAD;
        int maxRows = Math.max(3, (bounds.h() - 40) / ROW - 2);
        int cols = MenuGeom.columns(leaves.size(), maxRows), per = MenuGeom.rowsPerColumn(leaves.size(), cols);
        int w = cols * colW + 2, h = PAD + ROW + per * ROW + 4;
        // the level slider: a header with its Reset, then two rows (name and range above, track below); one row when
        // the flyout would not fit the screen
        boolean level = LevelFilter.has(r.group()) && SpawnLevels.appliesTo(world), compact = false;
        int slider = r.group() == MarkerGroup.MOBS ? SL_MOBS : SL_ELITES;
        if (level) {
            compact = h + ROW + 2 * ROW + 2 > bounds.h() - 4;
            h += ROW + (compact ? 1 : 2) * ROW + 2;
            String widest = LevelFilter.text(SpawnLevels.MIN_LEVEL, SpawnLevels.MAX_LEVEL);
            w = Math.max(
                    w,
                    compact
                            ? PAD + MapDraw.width(g, "Level") + 4 + 50 + 4 + MapDraw.width(g, widest) + PAD
                            : PAD + Math.max(110, MapDraw.width(g, "Level") + 8 + MapDraw.width(g, widest)) + PAD);
        }
        Rect fly = panel(
                g,
                MenuGeom.flyout(pop, rowY, w, h, bounds.x(), bounds.y(), bounds.right(), bounds.bottom()),
                MARKERS_ACCENT.argb());
        MapDraw.text(g, r.label().toUpperCase(Locale.ROOT), fly.x() + PAD + 1, fly.y() + PAD, MUTED, false);
        for (int i = 0; i < leaves.size(); i++) {
            MarkerMenu.Leaf l = leaves.get(i);
            int cx = fly.x() + (i / per) * colW, cy = fly.y() + PAD + ROW + (i % per) * ROW;
            Rect row = new Rect(cx, cy, colW, ROW);
            rowHover(g, row, mx, my);
            int rgb = l.tier() > 0 ? Theme.tierGlow(Tier.of(l.tier())) : MARKERS_ACCENT.argb() & 0xFFFFFF;
            box(g, cx + PAD, cy + 2, tri(MarkerMenu.leafOn(r, l)), rgb);
            icon(g, r.group(), l.tier(), l.icon(), cx + PAD + BOX + 5 + ICON / 2, cy + ROW / 2);
            MapDraw.text(
                    g,
                    l.label(),
                    cx + PAD + BOX + 5 + ICON + 5,
                    cy + 2,
                    l.tier() > 0 && r.group() != MarkerGroup.ORES ? MapTokens.data(0xFF000000 | rgb) : TEXT,
                    false);
            HITS.add(new Hit(row, () -> MarkerMenu.toggleLeaf(r, l, SAVE)));
        }
        if (level) {
            MarkerGroup grp = r.group();
            int y = fly.y() + PAD + ROW + per * ROW + 4;
            y = header(g, fly, y, "LEVEL", LevelFilter.narrowed(grp), mx, my, () -> {
                LevelFilter.reset(grp);
                MapConfigSection.saveLevels();
            });
            slider(
                    g,
                    slider,
                    "Level",
                    LevelFilter.text(LevelFilter.lo(grp), LevelFilter.hi(grp)),
                    LevelFilter.text(SpawnLevels.MIN_LEVEL, SpawnLevels.MAX_LEVEL),
                    fly,
                    fly.x() + PAD + 4,
                    fly.w() - 2 * PAD - 8,
                    y,
                    compact,
                    mx,
                    my);
        }
        return fly;
    }

    /** A section header of a flyout at {@code y}: a rule, the title and a Reset link (dim while nothing is narrowed). Returns the y of the row after it. */
    private static int header(
            Painter g, Rect fly, int y, String title, boolean narrowed, int mx, int my, Runnable reset) {
        MapDraw.rect(g, fly.x() + PAD, y - 3, fly.right() - PAD, y - 2, MapTokens.RULE);
        MapDraw.text(g, title, fly.x() + PAD + 1, y + 1, MUTED, false);
        int rw = MapDraw.width(g, "Reset") + 8;
        Rect rr = new Rect(fly.right() - PAD - rw, y - 1, rw, ROW - 1);
        if (rr.contains(mx, my)) MapDraw.rect(g, rr.x(), rr.y(), rr.right(), rr.bottom(), HOVER);
        MapDraw.text(g, "Reset", rr.x() + 4, y + 1, narrowed ? TEXT : MUTED, false);
        HITS.add(new Hit(rr, reset));
        return y + ROW;
    }

    /** The Chests flyout: a row per tier with Food / Normal / Elite boxes in the webapp's green / white / purple, one plain Miscellaneous row (no tier), then the key mob-count and key-chance range sliders. ("Pending chests" are a setting.) */
    private static Rect drawChests(
            Painter g, String world, Rect pop, int rowY, Rect bounds, MarkerMenu.Row r, int mx, int my) {
        String[] types = {"Food", "Normal", "Elite"};
        int cw = MapDraw.width(g, "Normal") + BOX + 10, labelW = MapDraw.width(g, "T5") + 8;
        String misc = "Miscellaneous";
        int w = Math.max(PAD + labelW + 3 * cw + PAD, PAD + BOX + 5 + ICON + 5 + MapDraw.width(g, misc) + PAD);
        int gridH = PAD + ROW + 5 * ROW + ROW + 4; // the tier grid, then the Miscellaneous row (no tier)
        // the key sliders: two rows each (name and value above, track below); one row each when the flyout would not
        // fit the screen
        boolean keys = ChestKeys.active().hasData(world); // no key data for the world: no KEY DROP section
        int fullH = gridH + (keys ? ROW + 2 * 2 * ROW : 0) + 2;
        boolean compact = keys && fullH > bounds.h() - 4;
        int h = gridH + (keys ? ROW + (compact ? 2 : 4) * ROW : 0) + 2;
        String widest = ChestKeyFilter.chanceText(0, ChestKeyFilter.CHANCE_N - 1);
        if (keys)
            w = Math.max(
                    w,
                    compact
                            ? PAD + MapDraw.width(g, "Chance") + 4 + 50 + 4 + MapDraw.width(g, widest) + PAD
                            : PAD + Math.max(110, MapDraw.width(g, "Key chance") + 8 + MapDraw.width(g, widest)) + PAD);
        Rect fly = panel(
                g,
                MenuGeom.flyout(pop, rowY, w, h, bounds.x(), bounds.y(), bounds.right(), bounds.bottom()),
                MARKERS_ACCENT.argb());
        int gx = fly.x() + PAD + labelW, y = fly.y() + PAD;
        for (int i = 0; i < 3; i++)
            MapDraw.text(
                    g,
                    types[i],
                    gx + i * cw + BOX + 4,
                    y + 2,
                    MapTokens.data(0xFF000000 | MarkerMenu.chestColours()[i]),
                    false);
        y += ROW;
        for (int t = 1; t <= 5; t++) {
            int tier = t;
            MapDraw.text(
                    g,
                    "T" + t,
                    fly.x() + PAD + 1,
                    y + 2,
                    MapTokens.data(0xFF000000 | Theme.tierGlow(Tier.of(t))),
                    false);
            for (int i = 0; i < 3; i++) {
                MarkerMenu.Leaf l = r.leaves().get((tier - 1) * 3 + i); // the grid leaves come first
                Rect cell = new Rect(gx + i * cw, y, cw, ROW);
                rowHover(g, cell, mx, my);
                box(g, cell.x() + 2, y + 2, tri(MarkerMenu.leafOn(r, l)), MarkerMenu.chestColours()[i]);
                HITS.add(new Hit(cell, () -> MarkerMenu.toggleLeaf(r, l, SAVE)));
            }
            y += ROW;
        }
        MarkerMenu.Leaf m = r.leaves().get(MarkerMenu.CHEST_GRID_LEAVES);
        Rect row = new Rect(fly.x(), y, fly.w(), ROW);
        rowHover(g, row, mx, my);
        box(g, fly.x() + PAD, y + 2, tri(MarkerMenu.leafOn(r, m)), MarkerMenu.CHEST_MISC_COLOUR);
        int ix = fly.x() + PAD + BOX + 5 + ICON / 2,
                iy = y + ROW / 2,
                bs = Math.max(4, ICON * MapIcons.BADGE_NUM / MapIcons.BADGE_DEN);
        MapIcons.tex(g, MapIconKeys.CHEST, ix, iy, ICON);
        MapIcons.tex(g, MapIconKeys.chestBadge(m.icon()), ix + ICON / 2 - bs / 2, iy + ICON / 2 - bs / 2, bs);
        MapDraw.text(
                g,
                misc,
                fly.x() + PAD + BOX + 5 + ICON + 5,
                y + 2,
                MapTokens.data(0xFF000000 | MarkerMenu.CHEST_MISC_COLOUR),
                false);
        HITS.add(new Hit(row, () -> MarkerMenu.toggleLeaf(r, m, SAVE)));
        y += ROW + 4;
        if (!keys) return fly;
        y = header(g, fly, y, "KEY DROP", ChestKeyFilter.narrowed(), mx, my, () -> {
            ChestKeyFilter.reset();
            MapConfigSection.saveChestKeys();
        });
        int sx = fly.x() + PAD + 4, sw = fly.w() - 2 * PAD - 8;
        y += slider(
                g,
                SL_COUNT,
                compact ? "Mobs" : "Mob count",
                ChestKeyFilter.countText(ChestKeyFilter.countLo(), ChestKeyFilter.countHi()),
                widest,
                fly,
                sx,
                sw,
                y,
                compact,
                mx,
                my);
        slider(
                g,
                SL_CHANCE,
                compact ? "Chance" : "Key chance",
                ChestKeyFilter.chanceText(ChestKeyFilter.chanceLo(), ChestKeyFilter.chanceHi()),
                widest,
                fly,
                sx,
                sw,
                y,
                compact,
                mx,
                my);
        return fly;
    }

    /**
     * One two-handle range slider of the key filters at {@code y}; returns its height. Normal: the name and the current range on one row, the
     * track under it. Compact: a single row, name left, range right, the track between. A press anywhere on the row grabs the nearer handle.
     */
    private static int slider(
            Painter g,
            int id,
            String name,
            String value,
            String widest,
            Rect fly,
            int sx,
            int sw,
            int y,
            boolean compact,
            int mx,
            int my) {
        int n = sliderN(id), lo = sliderLo(id), hi = sliderHi(id);
        int ty, h = compact ? ROW : 2 * ROW;
        double x0, w;
        if (compact) {
            int nameW = MapDraw.width(g, name) + 4, valW = MapDraw.width(g, widest) + 4;
            MapDraw.text(g, name, fly.x() + PAD + 1, y + 2, TEXT, false);
            MapDraw.text(g, value, fly.right() - PAD - MapDraw.width(g, value), y + 2, TEXT, false);
            x0 = fly.x() + PAD + 1 + nameW + 3;
            w = Math.max(20, fly.right() - PAD - valW - 3 - x0 - 3);
            ty = y + ROW / 2;
        } else {
            MapDraw.text(g, name, fly.x() + PAD + 1, y + 2, TEXT, false);
            MapDraw.text(
                    g,
                    value,
                    fly.right() - PAD - MapDraw.width(g, value),
                    y + 2,
                    MapTokens.data(MARKERS_ACCENT.argb() | 0xFF000000),
                    false);
            x0 = sx;
            w = sw;
            ty = y + ROW + ROW / 2;
        }
        TRACK_X0[id] = x0;
        TRACK_W[id] = w;
        int ax = (int) Math.round(x0), bx = (int) Math.round(x0 + w);
        MapDraw.rect(g, ax, ty - 1, bx, ty + 1, MapTokens.RULE);
        int lx = (int) Math.round(RangeSlider.stepX(x0, w, n, lo)),
                hx = (int) Math.round(RangeSlider.stepX(x0, w, n, hi));
        MapDraw.rect(g, lx, ty - 1, hx, ty + 1, MapTokens.data(MARKERS_ACCENT.argb() | 0xFF000000));
        for (int hnd = 0; hnd < 2; hnd++) {
            int cx = hnd == 0 ? lx : hx;
            boolean active = dragSlider == id && dragHandle == hnd;
            MapDraw.rect(g, cx - 2, ty - 4, cx + 3, ty + 5, CoreTokens.BLACK);
            MapDraw.rect(g, cx - 1, ty - 3, cx + 2, ty + 4, active ? CoreTokens.WHITE : EDGE);
        }
        Rect hit = new Rect(fly.x() + PAD - 2, y, fly.w() - 2 * PAD + 4, h);
        if (hit.contains(mx, my) && dragSlider < 0)
            MapDraw.rect(g, hit.x(), hit.y(), hit.right(), hit.bottom(), CoreTokens.HOVER.withAlphaByte(0x20));
        HITS.add(new Hit(hit, () -> press(id)));
        return h;
    }

    /** The picture of a group (or of one child: an ore's block, a pond's fish for its tier), the same the map draws. */
    private static void icon(Painter g, MarkerGroup group, int tier, String hint, int cx, int cy) {
        switch (group) {
            case ORES -> MapIcons.ore(g, hint.isEmpty() ? "coal_ore" : hint, cx, cy, ICON + 1, false);
            case CHESTS -> MapIcons.tex(g, MapIconKeys.CHEST, cx, cy, ICON);
            case PONDS -> MapIcons.fish(g, tier, cx, cy, ICON);
            case NPCS -> { // an NPC's face frame in the live map's amber
                MapDraw.rect(g, cx - 4, cy - 4, cx + 4, cy + 4, MapTokens.GOLD);
                MapDraw.rect(g, cx - 3, cy - 3, cx + 3, cy + 3, MapTokens.RULE);
            }
            default -> {
                MapIconKeys.Icon t = MapIconKeys.group(group);
                if (t != null) MapIcons.tex(g, t, cx, cy, ICON);
            }
        }
    }

    private MapMenus() {}
}
