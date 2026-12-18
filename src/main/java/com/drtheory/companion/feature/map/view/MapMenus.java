package com.drtheory.companion.feature.map.view;

import static com.drtheory.companion.ui.Theme.TEXT;

import com.drtheory.companion.core.config.CompanionConfig;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.feature.map.AdvancedMapSettings;
import com.drtheory.companion.feature.map.Captures;
import com.drtheory.companion.feature.map.MapConfigSection;
import com.drtheory.companion.feature.map.MapIconKeys;
import com.drtheory.companion.feature.map.MapWorld;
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
import com.drtheory.companion.feature.map.obs.ChestKeys;
import com.drtheory.companion.feature.map.obs.SpawnLevels;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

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
    private static final int BG = Theme.POPUP, MUTED = 0xFF6B7280, HOVER = 0xF0273244, EDGE = 0xFF9CA3AF;
    private static final int MARKERS_ACCENT = Theme.ACCENT, REGION_ACCENT = 0xFFE0BC74, MINIMAP_ACCENT = 0xFFA78BFA;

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
        return MapWaypointsPanel.over(mx, my) || MapRoutesPanel.over(mx, my);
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
    public static void draw(GuiGraphicsExtractor g, Font font, MapOverlayView v) {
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
                                font,
                                x,
                                by,
                                "MARKERS",
                                open == Open.MARKERS,
                                MARKERS_ACCENT,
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
                            font,
                            x,
                            by,
                            mode.label,
                            mode != RegionMode.OFF,
                            REGION_ACCENT,
                            mx,
                            my,
                            () -> MapAtlasState.cycleMode())
                    + 3;
        int miniX = x,
                miniW =
                        button(
                                g,
                                font,
                                x,
                                by,
                                "MINIMAP",
                                open == Open.MINIMAP,
                                MINIMAP_ACCENT,
                                mx,
                                my,
                                () -> toggle(Open.MINIMAP));
        x += miniW + 3;
        if (AdvancedMapSettings.MAP_TOOLS.on()) {
            var p = Captures.export();
            String exportLabel = p != null ? "Exporting " + p.done + "/" + p.total : "EXPORT";
            x += button(g, font, x, by, exportLabel, p != null, 0xFFFBBF24, mx, my, MapTools::export) + 3;
            x += button(g, font, x, by, "RESCAN 5x5", false, 0xFFFBBF24, mx, my, MapTools::rescan) + 3;
            button(
                    g,
                    font,
                    x,
                    by,
                    "SOURCES",
                    MapTools.showSources(),
                    0xFFFBBF24,
                    mx,
                    my,
                    () -> MapTools.toggleShowSources());
        }
        // the region panel
        if (regions) drawRegionPanel(g, font, regionX, by, mode, bounds, mx, my);
        // popovers
        switch (open) {
            case MARKERS -> drawMarkers(g, font, world, markersX, by, bounds, mx, my);
            case MINIMAP ->
                drawSwitches(g, font, miniX, by, bounds, MINIMAP_ACCENT, "ON THE MINIMAP", minimapRows(world), mx, my);
            default -> {}
        }
    }

    private static int button(
            GuiGraphicsExtractor g,
            Font font,
            int x,
            int y,
            String label,
            boolean active,
            int accent,
            int mx,
            int my,
            Runnable action) {
        int w = font.width(label) + 12;
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + BTN_H;
        g.fill(x, y, x + w, y + BTN_H, active ? 0xFF1E3A5F : hov ? HOVER : 0xE0141923);
        g.fill(x, y, x + w, y + 1, accent);
        g.text(font, label, x + 6, y + 3, TEXT, false);
        Rect r = new Rect(x, y, w, BTN_H);
        PANELS.add(r);
        HITS.add(new Hit(r, action));
        return w;
    }

    private static void box(GuiGraphicsExtractor g, int x, int y, MarkerMenu.Tri state, int rgb) {
        g.fill(x, y, x + BOX, y + BOX, 0xFF000000 | rgb);
        g.fill(x + 1, y + 1, x + BOX - 1, y + BOX - 1, Theme.FIELD);
        if (state == MarkerMenu.Tri.ON) g.fill(x + 2, y + 2, x + BOX - 2, y + BOX - 2, 0xFF000000 | rgb);
        else if (state == MarkerMenu.Tri.PARTIAL)
            g.fill(x + 2, y + BOX / 2 - 1, x + BOX - 2, y + BOX / 2 + 1, 0xFF000000 | rgb);
    }

    private static MarkerMenu.Tri tri(boolean on) {
        return on ? MarkerMenu.Tri.ON : MarkerMenu.Tri.OFF;
    }

    private static Rect panel(GuiGraphicsExtractor g, Rect r, int accent) {
        g.fill(r.x(), r.y(), r.right(), r.bottom(), BG);
        g.fill(r.x(), r.y(), r.x() + 1, r.bottom(), accent);
        PANELS.add(r);
        return r;
    }

    private static void rowHover(GuiGraphicsExtractor g, Rect row, int mx, int my) {
        if (row.contains(mx, my)) g.fill(row.x() + 1, row.y(), row.right(), row.bottom(), HOVER);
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
            GuiGraphicsExtractor g,
            Font font,
            int btnX,
            int btnY,
            Rect bounds,
            int accent,
            String title,
            List<Sw> rows,
            int mx,
            int my) {
        int w = font.width(title);
        for (Sw s : rows) w = Math.max(w, font.width(s.label()) + BOX + 8);
        int head = title.isEmpty() ? 0 : ROW;
        int h = PAD + head + rows.size() * ROW + 4;
        Rect r = panel(
                g,
                MenuGeom.above(btnX, btnY, w + 2 * PAD + 2, h, bounds.x(), bounds.y(), bounds.right(), bounds.bottom()),
                accent);
        int y = r.y() + PAD;
        if (!title.isEmpty()) {
            g.text(font, title, r.x() + PAD + 1, y + 2, MUTED, false);
            y += ROW;
        }
        for (Sw s : rows) {
            Rect row = new Rect(r.x(), y, r.w(), ROW);
            rowHover(g, row, mx, my);
            box(g, r.x() + PAD, y + 2, tri(s.on()), accent & 0xFFFFFF);
            g.text(font, s.label(), r.x() + PAD + BOX + 5, y + 2, TEXT, false);
            HITS.add(new Hit(row, s.toggle()));
            y += ROW;
        }
    }

    // ------------------------------------------------------------------ the region button's panel

    private static void drawRegionPanel(
            GuiGraphicsExtractor g, Font font, int x, int btnY, RegionMode mode, Rect bounds, int mx, int my) {
        if (mode != RegionMode.SUB_REGIONS) return;
        // tiers and alignments, side by side above the button
        int y;
        int tierW = font.width("T5") + BOX + 2 * PAD + 14;
        int panelH = PAD + 5 * ROW + 2;
        int top = btnY - 2;
        Rect tiers = panel(g, new Rect(x, top - panelH, tierW, panelH), REGION_ACCENT);
        y = tiers.y() + PAD - 2;
        for (int t = 1; t <= 5; t++) {
            int tier = t;
            Rect tr = new Rect(tiers.x(), y, tiers.w(), ROW);
            rowHover(g, tr, mx, my);
            box(g, tiers.x() + PAD, y + 2, tri(MapAtlasState.filter().tierOn(t)), Theme.tierSwatch(Tier.of(t)));
            g.fill(
                    tiers.x() + PAD + BOX + 4,
                    y + 3,
                    tiers.x() + PAD + BOX + 11,
                    y + 10,
                    0xFF000000 | Theme.tierSwatch(Tier.of(t)));
            g.text(font, "T" + t, tiers.x() + PAD + BOX + 15, y + 2, TEXT, false);
            HITS.add(new Hit(
                    tr,
                    () -> MapAtlasState.setTier(tier, !MapAtlasState.filter().tierOn(tier))));
            y += ROW;
        }
        int alignW = 0;
        for (Alignment a : Alignment.values()) alignW = Math.max(alignW, font.width(a.label.toUpperCase(Locale.ROOT)));
        alignW += BOX + 2 * PAD + 14;
        int alignH = PAD + Alignment.values().length * ROW + 2;
        Rect aligns = panel(g, new Rect(x + tierW + 2, top - alignH, alignW, alignH), REGION_ACCENT);
        y = aligns.y() + PAD - 2;
        for (Alignment a : Alignment.values()) {
            Rect ar = new Rect(aligns.x(), y, aligns.w(), ROW);
            rowHover(g, ar, mx, my);
            box(g, aligns.x() + PAD, y + 2, tri(MapAtlasState.filter().alignOn(a)), a.rgb);
            g.fill(aligns.x() + PAD + BOX + 4, y + 3, aligns.x() + PAD + BOX + 11, y + 10, 0xFF000000 | a.rgb);
            g.text(font, a.label.toUpperCase(Locale.ROOT), aligns.x() + PAD + BOX + 15, y + 2, TEXT, false);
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

    private static void drawMarkers(
            GuiGraphicsExtractor g, Font font, String world, int btnX, int btnY, Rect bounds, int mx, int my) {
        List<MarkerMenu.Row> rows = MarkerMenu.rows(world, dungeonNames());
        int w = 0;
        for (MarkerMenu.Row r : rows) w = Math.max(w, font.width(r.label()));
        w += PAD + BOX + 5 + ICON + 5 + 16 + PAD;
        int h = PAD + rows.size() * ROW + 4;
        Rect pop = panel(
                g,
                MenuGeom.above(btnX, btnY, w, h, bounds.x(), bounds.y(), bounds.right(), bounds.bottom()),
                MARKERS_ACCENT);
        int y = pop.y() + PAD;
        int hovered = -1;
        int[] rowY = new int[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            MarkerMenu.Row r = rows.get(i);
            rowY[i] = y;
            Rect row = new Rect(pop.x(), y, pop.w(), ROW);
            boolean parent = !r.flat() && !r.leaves().isEmpty();
            if (row.contains(mx, my)) hovered = i;
            if (row.contains(mx, my) || flyout == i) g.fill(pop.x() + 1, y, pop.right(), y + ROW, HOVER);
            MarkerMenu.Tri st = MarkerMenu.state(r);
            box(g, pop.x() + PAD, y + 2, st, MARKERS_ACCENT & 0xFFFFFF);
            icon(
                    g,
                    r.group(),
                    r.group() == MarkerGroup.PONDS ? 1 : 0,
                    "",
                    pop.x() + PAD + BOX + 5 + ICON / 2,
                    y + ROW / 2);
            g.text(font, r.label(), pop.x() + PAD + BOX + 5 + ICON + 5, y + 2, TEXT, false);
            if (parent) g.text(font, "›", pop.right() - 11, y + 2, MUTED, false);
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
                ? drawChests(g, font, world, pop, rowY[flyout], bounds, r, mx, my)
                : drawList(g, font, world, pop, rowY[flyout], bounds, r, mx, my);
        if (fly != null && dragSlider < 0 && !pop.contains(mx, my) && !fly.contains(mx, my)) flyout = -1;
    }

    /** A list flyout: the leaves in columns; Mobs and Elites (where the level data applies) end with their Level range slider. */
    private static Rect drawList(
            GuiGraphicsExtractor g,
            Font font,
            String world,
            Rect pop,
            int rowY,
            Rect bounds,
            MarkerMenu.Row r,
            int mx,
            int my) {
        List<MarkerMenu.Leaf> leaves = r.leaves();
        int colW = font.width(r.label());
        for (MarkerMenu.Leaf l : leaves) colW = Math.max(colW, font.width(l.label()));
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
                            ? PAD + font.width("Level") + 4 + 50 + 4 + font.width(widest) + PAD
                            : PAD + Math.max(110, font.width("Level") + 8 + font.width(widest)) + PAD);
        }
        Rect fly = panel(
                g,
                MenuGeom.flyout(pop, rowY, w, h, bounds.x(), bounds.y(), bounds.right(), bounds.bottom()),
                MARKERS_ACCENT);
        g.text(font, r.label().toUpperCase(Locale.ROOT), fly.x() + PAD + 1, fly.y() + PAD, MUTED, false);
        for (int i = 0; i < leaves.size(); i++) {
            MarkerMenu.Leaf l = leaves.get(i);
            int cx = fly.x() + (i / per) * colW, cy = fly.y() + PAD + ROW + (i % per) * ROW;
            Rect row = new Rect(cx, cy, colW, ROW);
            rowHover(g, row, mx, my);
            int rgb = l.tier() > 0 ? Theme.tierGlow(Tier.of(l.tier())) : MARKERS_ACCENT & 0xFFFFFF;
            box(g, cx + PAD, cy + 2, tri(MarkerMenu.leafOn(r, l)), rgb);
            icon(g, r.group(), l.tier(), l.icon(), cx + PAD + BOX + 5 + ICON / 2, cy + ROW / 2);
            g.text(
                    font,
                    l.label(),
                    cx + PAD + BOX + 5 + ICON + 5,
                    cy + 2,
                    l.tier() > 0 && r.group() != MarkerGroup.ORES ? 0xFF000000 | rgb : TEXT,
                    false);
            HITS.add(new Hit(row, () -> MarkerMenu.toggleLeaf(r, l, SAVE)));
        }
        if (level) {
            MarkerGroup grp = r.group();
            int y = fly.y() + PAD + ROW + per * ROW + 4;
            y = header(g, font, fly, y, "LEVEL", LevelFilter.narrowed(grp), mx, my, () -> {
                LevelFilter.reset(grp);
                MapConfigSection.saveLevels();
            });
            slider(
                    g,
                    font,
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
            GuiGraphicsExtractor g,
            Font font,
            Rect fly,
            int y,
            String title,
            boolean narrowed,
            int mx,
            int my,
            Runnable reset) {
        g.fill(fly.x() + PAD, y - 3, fly.right() - PAD, y - 2, 0xFF2A3342);
        g.text(font, title, fly.x() + PAD + 1, y + 1, MUTED, false);
        int rw = font.width("Reset") + 8;
        Rect rr = new Rect(fly.right() - PAD - rw, y - 1, rw, ROW - 1);
        if (rr.contains(mx, my)) g.fill(rr.x(), rr.y(), rr.right(), rr.bottom(), HOVER);
        g.text(font, "Reset", rr.x() + 4, y + 1, narrowed ? TEXT : MUTED, false);
        HITS.add(new Hit(rr, reset));
        return y + ROW;
    }

    /** The Chests flyout: a row per tier with Food / Normal / Elite boxes in the webapp's green / white / purple, one plain Miscellaneous row (no tier), then the key mob-count and key-chance range sliders. ("Pending chests" are a setting.) */
    private static Rect drawChests(
            GuiGraphicsExtractor g,
            Font font,
            String world,
            Rect pop,
            int rowY,
            Rect bounds,
            MarkerMenu.Row r,
            int mx,
            int my) {
        String[] types = {"Food", "Normal", "Elite"};
        int cw = font.width("Normal") + BOX + 10, labelW = font.width("T5") + 8;
        String misc = "Miscellaneous";
        int w = Math.max(PAD + labelW + 3 * cw + PAD, PAD + BOX + 5 + ICON + 5 + font.width(misc) + PAD);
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
                            ? PAD + font.width("Chance") + 4 + 50 + 4 + font.width(widest) + PAD
                            : PAD + Math.max(110, font.width("Key chance") + 8 + font.width(widest)) + PAD);
        Rect fly = panel(
                g,
                MenuGeom.flyout(pop, rowY, w, h, bounds.x(), bounds.y(), bounds.right(), bounds.bottom()),
                MARKERS_ACCENT);
        int gx = fly.x() + PAD + labelW, y = fly.y() + PAD;
        for (int i = 0; i < 3; i++)
            g.text(font, types[i], gx + i * cw + BOX + 4, y + 2, 0xFF000000 | MarkerMenu.chestColours()[i], false);
        y += ROW;
        for (int t = 1; t <= 5; t++) {
            int tier = t;
            g.text(font, "T" + t, fly.x() + PAD + 1, y + 2, 0xFF000000 | Theme.tierGlow(Tier.of(t)), false);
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
        g.text(font, misc, fly.x() + PAD + BOX + 5 + ICON + 5, y + 2, 0xFF000000 | MarkerMenu.CHEST_MISC_COLOUR, false);
        HITS.add(new Hit(row, () -> MarkerMenu.toggleLeaf(r, m, SAVE)));
        y += ROW + 4;
        if (!keys) return fly;
        y = header(g, font, fly, y, "KEY DROP", ChestKeyFilter.narrowed(), mx, my, () -> {
            ChestKeyFilter.reset();
            MapConfigSection.saveChestKeys();
        });
        int sx = fly.x() + PAD + 4, sw = fly.w() - 2 * PAD - 8;
        y += slider(
                g,
                font,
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
                font,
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
            GuiGraphicsExtractor g,
            Font font,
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
            int nameW = font.width(name) + 4, valW = font.width(widest) + 4;
            g.text(font, name, fly.x() + PAD + 1, y + 2, TEXT, false);
            g.text(font, value, fly.right() - PAD - font.width(value), y + 2, TEXT, false);
            x0 = fly.x() + PAD + 1 + nameW + 3;
            w = Math.max(20, fly.right() - PAD - valW - 3 - x0 - 3);
            ty = y + ROW / 2;
        } else {
            g.text(font, name, fly.x() + PAD + 1, y + 2, TEXT, false);
            g.text(font, value, fly.right() - PAD - font.width(value), y + 2, MARKERS_ACCENT | 0xFF000000, false);
            x0 = sx;
            w = sw;
            ty = y + ROW + ROW / 2;
        }
        TRACK_X0[id] = x0;
        TRACK_W[id] = w;
        int ax = (int) Math.round(x0), bx = (int) Math.round(x0 + w);
        g.fill(ax, ty - 1, bx, ty + 1, 0xFF2A3342);
        int lx = (int) Math.round(RangeSlider.stepX(x0, w, n, lo)),
                hx = (int) Math.round(RangeSlider.stepX(x0, w, n, hi));
        g.fill(lx, ty - 1, hx, ty + 1, MARKERS_ACCENT | 0xFF000000);
        for (int hnd = 0; hnd < 2; hnd++) {
            int cx = hnd == 0 ? lx : hx;
            boolean active = dragSlider == id && dragHandle == hnd;
            g.fill(cx - 2, ty - 4, cx + 3, ty + 5, 0xFF000000);
            g.fill(cx - 1, ty - 3, cx + 2, ty + 4, active ? 0xFFFFFFFF : EDGE);
        }
        Rect hit = new Rect(fly.x() + PAD - 2, y, fly.w() - 2 * PAD + 4, h);
        if (hit.contains(mx, my) && dragSlider < 0) g.fill(hit.x(), hit.y(), hit.right(), hit.bottom(), 0x20FFFFFF);
        HITS.add(new Hit(hit, () -> press(id)));
        return h;
    }

    /** The picture of a group (or of one child: an ore's block, a pond's fish for its tier), the same the map draws. */
    private static void icon(GuiGraphicsExtractor g, MarkerGroup group, int tier, String hint, int cx, int cy) {
        switch (group) {
            case ORES -> MapIcons.ore(g, hint.isEmpty() ? "coal_ore" : hint, cx, cy, ICON + 1, false);
            case CHESTS -> MapIcons.tex(g, MapIconKeys.CHEST, cx, cy, ICON);
            case PONDS -> MapIcons.fish(g, tier, cx, cy, ICON);
            case NPCS -> { // an NPC's face frame in the live map's amber
                g.fill(cx - 4, cy - 4, cx + 4, cy + 4, 0xFFFBBF24);
                g.fill(cx - 3, cy - 3, cx + 3, cy + 3, 0xFF2A3342);
            }
            default -> {
                MapIconKeys.Icon t = MapIconKeys.group(group);
                if (t != null) MapIcons.tex(g, t, cx, cy, ICON);
            }
        }
    }

    private MapMenus() {}
}
