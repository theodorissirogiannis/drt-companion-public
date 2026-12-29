package com.drtheory.companion.feature.maptools.view;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.config.AdvancedMapSettings;
import com.drtheory.companion.feature.map.atlas.Alignment;
import com.drtheory.companion.feature.map.model.FilterBox;
import com.drtheory.companion.feature.map.model.MapFrame;
import com.drtheory.companion.feature.map.obs.ClickConfirm;
import com.drtheory.companion.feature.map.region.RegionAttr;
import com.drtheory.companion.feature.map.region.RegionDev;
import com.drtheory.companion.feature.map.region.RegionDevStore;
import com.drtheory.companion.feature.map.region.RegionFill;
import com.drtheory.companion.feature.map.region.RegionGrid;
import com.drtheory.companion.feature.map.region.RegionGrids;
import com.drtheory.companion.feature.map.region.RegionMerge;
import com.drtheory.companion.feature.map.region.RegionNames;
import com.drtheory.companion.feature.map.region.RegionPaint;
import com.drtheory.companion.feature.map.region.RegionPaintStore;
import com.drtheory.companion.feature.map.region.RegionRangeFeed;
import com.drtheory.companion.feature.map.region.RegionReview;
import com.drtheory.companion.feature.map.region.api.RegionLayer;
import com.drtheory.companion.feature.map.region.api.RegionRanges;
import com.drtheory.companion.feature.map.view.MapOverlayView;
import com.drtheory.companion.feature.map.view.MapScreenTools;
import com.drtheory.companion.feature.maptools.model.PaintBrush;
import com.drtheory.companion.feature.maptools.model.PaintDevOps;
import com.drtheory.companion.feature.maptools.model.PaintHistory;
import com.drtheory.companion.feature.maptools.model.PaintPanel;
import com.drtheory.companion.feature.maptools.model.PaintReadout;
import com.drtheory.companion.feature.maptools.model.PaintState;
import com.drtheory.companion.feature.maptools.model.PaintTool;
import com.drtheory.companion.feature.maptools.model.RegionDevOps;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

/**
 * The "Paint regions" tool of the fullscreen map ({@link GuiMap} owns one and forwards input and drawing). In paint mode a
 * side panel lists the areas and sub-regions of the viewed world (the wiki's names for the world, Andalucia's areas or Avalon City's districts, merged with every name seen in the
 * world's region samples and paintings, {@link RegionNames}), with a filter box; pick one, then
 * <ul>
 * <li>left-drag paints whole 16 x 16 chunks (brush 1 / 3 / 5 chunks), right-drag erases painted chunks;</li>
 * <li>Fill flood-fills the unpainted, unsampled chunks around the click when something encloses them (capped at
 *     {@value RegionFill#CAP} chunks, a leaky outline is refused);</li>
 * <li>Pick (eyedropper) takes the region under the cursor; Ctrl+Z / Ctrl+Y undo / redo ({@value PaintHistory#LIMIT} steps);</li>
 * <li>middle-drag or Space + left-drag pans; Esc leaves the mode. Keys (not while typing in the filter): P toggles, B / F / E
 *     the tools, 1 / 3 / 5 the brush.</li>
 * </ul>
 * On a height band "this band only" stores the painted chunk for that band alone. A painted chunk never replaces what the
 * region tab said while you walked ({@link RegionMerge}); where they disagree {@code MapRegionOverlay} marks a conflict and
 * the panel counts them. Edits save in the background ({@link RegionPaintStore}).
 */
public final class MapRegionPaint implements MapScreenTools {

    private final PaintButton button = new PaintButton(this);

    // remembered while the game runs
    private static final PaintState S = new PaintState();

    private static volatile boolean seeding;

    private static final ClickConfirm CLEAR = new ClickConfirm();

    /** Whether the observed (DR region tab) regions are drawn in paint mode and the Dev view. Off by default: the dev view starts blank. */
    public static boolean showObserved() {
        return S.showObserved();
    }

    /** Whether only the selected region / sub-region / landmark is drawn. */
    public static boolean selectedOnly() {
        return S.selectedOnly();
    }

    /** Whether the Dev view's "Show missing" check is on. */
    public static boolean checkOn() {
        return S.checkOn() && S.devTarget && enabled();
    }

    /** Whether the Dev view's review list is on. */
    public static boolean reviewOn() {
        return S.reviewOn() && S.devTarget && enabled();
    }

    public static String selectedArea() {
        return S.selArea();
    }

    public static String selectedSub() {
        return S.selSub();
    }

    private static final Map<String, PaintHistory> HISTORY = new HashMap<>();

    private final FilterBox filter = new FilterBox();
    private boolean filterFocus;
    private String status = "";
    private long statusUntil;
    private int stroke; // 0 none, 1 painting, 2 erasing
    private String strokeWorld;
    private int lastCx, lastCz;
    /** A box (block coordinates: minX, minZ, maxX, maxZ) the map should fit, set when the review picks a name. */
    private double[] focus;

    private final PaintPanel panel = new PaintPanel();

    @Override
    public boolean on() {
        return S.on && enabled();
    }

    /** Whether the tool is allowed at all (Settings → Map → Advanced map settings); off hides its button and ignores the P key. */
    public static boolean enabled() {
        return AdvancedMapSettings.PAINT_TOOL.on();
    }

    public void toggle() {
        if (!enabled()) {
            leave();
            return;
        }
        S.on = !S.on;
        if (!S.on) endStroke();
        setFilterFocus(false);
    }

    /** Leaves paint mode (Esc, closing the map). */
    @Override
    public void leave() {
        endStroke();
        S.on = false;
        setFilterFocus(false);
        RegionLayer.setForced(false);
    }

    // ------------------------------------------------------------------ state helpers

    private void say(String s) {
        status = s;
        statusUntil = System.currentTimeMillis() + 4000L;
    }

    private PaintHistory history(String world) {
        return HISTORY.computeIfAbsent(S.devTarget ? world + "#dev" : world, w -> new PaintHistory());
    }

    /** Whether edits go to the development view. */
    public static boolean devTarget() {
        return S.devTarget && enabled();
    }

    /** The painting the tool edits: the development view's or the painted regions. */
    private static RegionPaint store(String world) {
        return S.devTarget ? RegionDevStore.get(world).paint() : RegionPaintStore.get(world);
    }

    private static void changed(String world) {
        if (S.devTarget) RegionDevStore.changed(world);
        else RegionPaintStore.changed(world);
    }

    private static long chunkAt(MapOverlayView v, double sx, double sy) {
        return RegionPaint.pack((int) Math.floor(v.worldX(sx) / 16.0), (int) Math.floor(v.worldZ(sy) / 16.0));
    }

    // ------------------------------------------------------------------ input

    /**
     * Focuses or unfocuses the filter / new name box. With 26.3's SDL3 input backend the game only delivers typed characters while text
     * input is started ({@code TextInputManager.startTextInput}), as {@link MapSearchBox} found: without it the box got key presses but
     * never a letter, so nothing could be typed.
     */
    private void setFilterFocus(boolean focus) {
        if (filterFocus == focus) return;
        filterFocus = focus;
        try {
            var tim = Minecraft.getInstance().textInputManager();
            if (focus) tim.startTextInput(this);
            else tim.stopTextInput(this);
        } catch (RuntimeException | LinkageError ignored) {
            // no game (tests): nothing to start
        }
    }

    /** Whether the Erase toggle is on (the routing of a right click, {@link PaintClick}). */
    public static boolean erasing() {
        return S.eraseOn;
    }

    @Override
    public boolean onPanel(double mx, double my) {
        return S.on && panel.contains(mx, my);
    }

    /** A click on the panel (left only). Returns whether it was used. */
    public boolean panelClick(double mx, double my, boolean left, MapOverlayView v) {
        if (!onPanel(mx, my)) {
            setFilterFocus(false);
            return false;
        }
        if (!left) return true;
        setFilterFocus(panel.onFilter(my));
        PaintPanel.Hit h = panel.hit(mx, my, S.devTarget, S.reviewOn());
        String world = v.world();
        int i = h.index();
        switch (h.zone()) {
            case TOOL -> {
                if (i >= 0 && i < 3) S.setTool(PaintTool.values()[i]);
            }
            case BRUSH -> {
                if (i >= 0 && i < 3) S.brush = new int[] {1, 3, 5}[i];
            }
            case UNDO -> {
                if (i == 0) undo(world);
                else redo(world);
            }
            case BAND -> S.bandOnly = !S.bandOnly;
            case TOGGLE -> {
                if (i == 0) S.eraseOn = !S.eraseOn;
                else if (i == 1) S.setObserved(!S.showObserved());
                else S.setSelectedOnly(!S.selectedOnly());
            }
            case NEW -> {
                if (i == 0) clearDev(world);
                else if (i == 1) addNew(world);
                else S.cycleNewKind();
            }
            case TARGET -> setTarget(i == 1);
            case CHECK -> {
                S.toggleListMode(i);
                panel.setScroll(0);
                panel.setRowsAt(0);
            }
            case REVIEW -> {
                if (i == 2) nextReview();
                else verdict(world, i == 0);
            }
            case DEV_ROW -> {
                if (i == 0) seed(world);
                else fillGeneral(world);
            }
            case ATTR -> PaintDevOps.cycleKind(LivePaintStores.INSTANCE, world, S.selArea(), S.selSub());
            case LAYER -> PaintDevOps.cycleLayer(LivePaintStores.INSTANCE, world, S.selArea(), S.selSub());
            case ALIGN ->
                PaintDevOps.toggleAlignment(
                        LivePaintStores.INSTANCE, world, S.selArea(), S.selSub(), Alignment.values()[i]);
            case RANGE ->
                PaintDevOps.toggleRange(
                        LivePaintStores.INSTANCE, world, S.selArea(), S.selSub(), panel.rangeTiers.get(i));
            case LIST -> pickRow(i);
            default -> {}
        }
        return true;
    }

    /** The Painted / Dev view switch: ends a stroke and starts with nothing selected. */
    private void setTarget(boolean dev) {
        if (dev == S.devTarget) return;
        endStroke();
        S.devTarget = dev;
        S.setSelArea(null);
        S.setSelSub(null);
        panel.setScroll(0);
        panel.setRowsAt(0);
        say(dev ? "Editing the development view" : "Editing the painted regions");
    }

    private void pickRow(int i) {
        if (i < 0 || i >= panel.shown.size()) return;
        S.setSelArea(panel.shown.get(i).area());
        S.setSelSub(panel.shown.get(i).sub());
        if (S.tool() == PaintTool.PICK) S.setTool(PaintTool.BRUSH);
        if (S.reviewOn() && S.devTarget) focusOn(panel.reviewByKey().get(RegionRanges.key(S.selArea(), S.selSub())));
    }

    /**
     * The wheel over the panel: over the list it scrolls the list, and the panel once the list is at its end in that direction; anywhere
     * else on the panel it scrolls the whole panel (the controls and the list as one column).
     */
    @Override
    public boolean scrolled(double mx, double my, double sy) {
        if (!onPanel(mx, my)) return false;
        panel.wheel(my, (int) Math.signum(sy));
        return true;
    }

    /** A click on the map itself (not a pan gesture, not the panel). */
    public void mapClick(MapOverlayView v, double mx, double my, PaintClick.Action action) {
        String world = v.world();
        boolean paintIt = action == PaintClick.Action.PAINT, eraseIt = action == PaintClick.Action.ERASE;
        if (world == null || (!paintIt && !eraseIt)) return;
        RegionPaint paint = store(world);
        long c = chunkAt(v, mx, my);
        if (S.tool() == PaintTool.PICK) { // right-click is the S.tool()'s click now; left pans
            pick(v, c);
            return;
        }
        if (S.tool() == PaintTool.FILL) {
            if (eraseIt) say("Fill paints: turn Erase off");
            else fill(v, paint, c);
            return;
        }
        if (paintIt && S.selArea() == null) {
            say("Pick a region in the list first");
            return;
        }
        stroke = paintIt ? 1 : 2;
        strokeWorld = world;
        history(world).begin();
        lastCx = RegionPaint.cx(c);
        lastCz = RegionPaint.cz(c);
        apply(v, paint, RegionFill.brush(lastCx, lastCz, S.brush));
    }

    @Override
    public Click click(MapOverlayView pv, double mx, double my, int mouseButton) {
        boolean onPanel = panelClick(
                mx, my, true, pv); // the panel takes any button; a click elsewhere only drops the filter focus
        double[] f = takeFocus(); // the review picked a name: show all of it
        PaintClick.Action act =
                PaintClick.route(onPanel, mouseButton, erasing()); // left / middle pan, right paints (or erases)
        switch (act) {
            case PANEL -> {
                return new Click("paint:panel", false, f);
            }
            case PAN -> {
                return new Click("paint:pan", true, f);
            }
            case PAINT, ERASE -> {
                mapClick(pv, mx, my, act);
                return new Click("paint:map", false, f);
            }
            default -> {
                return new Click("paint:none", false, f);
            }
        }
    }

    @Override
    public void drawButton(Painter g, int mx, int my) {
        button.draw(g, mx, my);
    }

    @Override
    public boolean buttonClicked(double x, double y) {
        return button.clicked(x, y);
    }

    @Override
    public void sync(MapFrame f) {
        button.sync(f);
    }

    @Override
    public void mapDrag(MapOverlayView v, double mx, double my) {
        if (stroke == 0 || v.world() == null || !v.world().equals(strokeWorld)) return;
        long c = chunkAt(v, mx, my);
        int cx = RegionPaint.cx(c), cz = RegionPaint.cz(c);
        if (cx == lastCx && cz == lastCz) return;
        RegionPaint paint = store(v.world());
        for (long p : RegionFill.line(lastCx, lastCz, cx, cz))
            apply(v, paint, RegionFill.brush(RegionPaint.cx(p), RegionPaint.cz(p), S.brush));
        lastCx = cx;
        lastCz = cz;
    }

    @Override
    public boolean dragging() {
        return stroke != 0;
    }

    @Override
    public void release() {
        endStroke();
    }

    private void endStroke() {
        if (stroke == 0) return;
        stroke = 0;
        RegionPaint paint = store(strokeWorld);
        if (history(strokeWorld).end(paint)) changed(strokeWorld);
    }

    private void apply(MapOverlayView v, RegionPaint paint, List<Long> chunks) {
        PaintBrush.apply(
                paint,
                history(v.world()),
                chunks,
                S.editBand(v.layer()),
                stroke == 2,
                S.selArea(),
                S.selSub(),
                System.currentTimeMillis());
    }

    private void fill(MapOverlayView v, RegionPaint paint, long start) {
        if (S.selArea() == null) {
            say("Pick a region in the list first");
            return;
        }
        Integer[] b = PaintState.band(v.layer());
        Map<Long, RegionGrid.Key> sampled =
                S.devTarget ? Map.of() : RegionGrids.get(v.world()).chunkMap(b[0], b[1]);
        Map<Long, RegionPaint.Entry> painted = paint.effective(PaintState.lookupY(v.layer()));
        RegionFill.Result r =
                RegionFill.flood(start, RegionFill.CAP, p -> sampled.containsKey(p) || painted.containsKey(p));
        if (!r.ok()) {
            say("Fill: " + r.reason());
            return;
        }
        PaintHistory h = history(v.world());
        h.begin();
        stroke = 1;
        strokeWorld = v.world();
        apply(v, paint, new ArrayList<>(r.chunks()));
        say("Filled " + r.chunks().size() + " chunks");
        endStroke();
    }

    private void pick(MapOverlayView v, long c) {
        Integer[] b = PaintState.band(v.layer());
        RegionGrid.Key s = RegionGrids.get(v.world()).chunkMap(b[0], b[1]).get(c);
        RegionPaint.Entry e =
                store(v.world()).lookup(RegionPaint.cx(c), RegionPaint.cz(c), PaintState.lookupY(v.layer()));
        RegionMerge.Resolved r = RegionMerge.resolve(S.devTarget ? null : s, e);
        String label = S.pickFrom(r);
        say(label == null ? "Nothing to pick here" : "Picked " + label);
    }

    /** "Start from current borders": copies what the map resolves for every chunk (samples, painted, wiki outlines) into the development view's gaps. */
    private void seed(String world) {
        if (world == null || seeding) return;
        seeding = true;
        say("Seeding from the current borders...");
        RegionDev dev = RegionDevStore.get(world);
        Map<Long, RegionGrid.Key> samples = RegionGrids.get(world).chunkMap(null, null);
        Map<Long, RegionPaint.Entry> painted = RegionPaintStore.get(world).effective(null);
        PaintDevOps.seedAsync(LivePaintStores.INSTANCE, world, dev, samples, painted, this::say, () -> seeding = false);
    }

    /** Clear: empties the Dev view after a second click within a few seconds; one undo step. */
    private void clearDev(String world) {
        if (world == null) return;
        long now = System.currentTimeMillis();
        if (!CLEAR.click(now)) {
            say("Click Clear again to empty the Dev view (Undo brings it back)");
            return;
        }
        int n = RegionDevOps.clear(RegionDevStore.get(world).paint(), history(world));
        RegionDevStore.changed(world);
        say(n == 0 ? "The Dev view is already empty" : "Cleared " + n + " chunks (Undo brings them back)");
    }

    /** + New: adds the name typed in the filter field (kind: Landmark by default) under the selected region, or as a new Region. */
    private void addNew(String world) {
        if (world == null) return;
        String typed = filter.text();
        RegionDevOps.NewResult r = RegionDevOps.addName(RegionDevStore.get(world), S.selArea(), typed, S.newKind());
        switch (r) {
            case EMPTY -> say("Type the new name in the box first");
            case NEEDS_REGION -> say("Select a region first (or set the kind to Region)");
            case EXISTS -> say("That name already exists");
            case ADDED -> {
                RegionDevStore.changed(world);
                if (S.newKind() == RegionAttr.Kind.REGION) {
                    S.setSelArea(typed.trim());
                    S.setSelSub(null);
                } else S.setSelSub(typed.trim());
                filter.clear();
                panel.setRowsAt(0);
                panel.setScroll(0);
                say("Added " + typed.trim() + " (" + S.newKind().label + ")");
            }
        }
    }

    /** Paints "&lt;Region&gt; (general)" on the selected region's chunks that have no sub-region and the gaps between its chunks. */
    private void fillGeneral(String world) {
        if (world == null) return;
        say(PaintDevOps.fillGeneral(
                LivePaintStores.INSTANCE, world, S.selArea(), history(world), System.currentTimeMillis()));
    }

    // ------------------------------------------------------------------ review

    /** The box the map should fit next (taken once), or null. */
    public double[] takeFocus() {
        double[] f = focus;
        focus = null;
        return f;
    }

    private void focusOn(RegionReview.Item it) {
        if (it != null)
            focus = new double[] {it.minCx() * 16.0, it.minCz() * 16.0, (it.maxCx() + 1) * 16.0, (it.maxCz() + 1) * 16.0
            };
    }

    /** Approve (or flag as an issue, with the box's text as its note) the selected name. */
    private void verdict(String world, boolean approve) {
        RegionReview.Item it =
                S.selArea() == null ? null : panel.reviewByKey().get(RegionRanges.key(S.selArea(), S.selSub()));
        if (world == null || it == null) {
            say("Pick a placed name in the list first");
            return;
        }
        String note = approve ? null : filter.text().trim();
        PaintDevOps.verdict(LivePaintStores.INSTANCE, world, it, approve, note);
        if (!approve) {
            filter.clear();
            setFilterFocus(false);
        }
        panel.setRowsAt(0);
        say((approve ? "Approved " : "Issue flagged: ") + (it.sub() == null ? it.area() : it.sub()));
        if (approve) nextReview();
    }

    /** Selects and zooms to the next name that is not approved. */
    private void nextReview() {
        List<RegionReview.Item> l = panel.reviewItems();
        if (l.isEmpty()) return;
        int n = PaintDevOps.nextToReview(l, S.selArea(), S.selSub());
        if (n < 0) {
            say("Everything is approved");
            return;
        }
        RegionReview.Item it = l.get(n);
        S.setSelArea(it.area());
        S.setSelSub(it.sub());
        focusOn(it);
        panel.setScroll(Math.max(0, n - 3));
    }

    private void undo(String world) {
        step(world, false);
    }

    private void redo(String world) {
        step(world, true);
    }

    private void step(String world, boolean redo) {
        if (world == null) return;
        PaintHistory h = history(world);
        if (redo ? h.redo(store(world)) : h.undo(store(world))) {
            changed(world);
            say(redo ? "Redone" : "Undone");
        } else say(redo ? "Nothing to redo" : "Nothing to undo");
    }

    /** Keys; {@code world} is the viewed map world. Returns whether it was used. */
    @Override
    public boolean keyPressed(KeyEvent e, String world) {
        if (!S.on) return false;
        int k = e.key();
        if (filterFocus) {
            if (k == InputConstants.KEY_ESCAPE || k == InputConstants.KEY_RETURN || k == InputConstants.KEY_NUMPADENTER)
                setFilterFocus(false);
            else if (k == InputConstants.KEY_BACKSPACE) {
                filter.backspace();
                panel.setScroll(0);
            } else if (k == InputConstants.KEY_DELETE) {
                filter.clear();
                panel.setScroll(0);
            }
            return true; // typing never moves or closes the map
        }
        if (k == InputConstants.KEY_SPACE) return true;
        if (e.hasControlDown() && k == InputConstants.KEY_Z) {
            if (e.hasShiftDown()) redo(world);
            else undo(world);
            return true;
        }
        if (e.hasControlDown() && k == InputConstants.KEY_Y) {
            redo(world);
            return true;
        }
        return false;
    }

    /** Typed characters: P toggles the mode; in the mode they fill the filter, or pick tools / brush. Returns whether it was used. */
    @Override
    public boolean charTyped(CharacterEvent e) {
        int cp = e.codepoint();
        if (!S.on) {
            if ((cp == 'p' || cp == 'P') && enabled()) {
                toggle();
                return true;
            }
            return false;
        }
        if (filterFocus) {
            if (filter.type(cp)) panel.setScroll(0);
            return true;
        }
        switch (Character.toLowerCase(cp)) {
            case 'p' -> toggle();
            case 'b' -> S.setTool(PaintTool.BRUSH);
            case 'f' -> S.setTool(PaintTool.FILL);
            case 'e' -> S.setTool(PaintTool.PICK);
            case '1' -> S.brush = 1;
            case '3' -> S.brush = 3;
            case '5' -> S.brush = 5;
            default -> {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ readout

    /** The bottom bar's text for the chunk under the cursor (colour codes), or the key hints when the cursor is off the map. */
    @Override
    public String readout(MapOverlayView v, boolean inMap) {
        if (!inMap || v.world() == null) {
            return PaintReadout.HELP;
        }
        long c = chunkAt(v, v.mouseX(), v.mouseY());
        int cx = RegionPaint.cx(c), cz = RegionPaint.cz(c);
        Integer[] b = PaintState.band(v.layer());
        RegionGrid.Key s = RegionGrids.get(v.world()).chunkMap(b[0], b[1]).get(c);
        RegionPaint.Entry e = store(v.world()).lookup(cx, cz, PaintState.lookupY(v.layer()));
        RegionMerge.Resolved r = RegionMerge.resolve(S.devTarget ? null : s, e);
        List<RegionPaint.Entry> many =
                S.devTarget ? store(v.world()).lookupAll(cx, cz, PaintState.lookupY(v.layer())) : List.of();
        String levels = S.devTarget && e != null && many.size() <= 1
                ? RegionRanges.text(RegionRangeFeed.live(v.world()).active(e.area(), e.subregion()))
                : null;
        return PaintReadout.chunkLine(cx, cz, S.devTarget, s, e, many, r.conflict(), levels);
    }

    // ------------------------------------------------------------------ drawing (map area)

    /** The chunk grid and the brush under the cursor; call inside the map's scissor. */
    @Override
    public void drawMap(Painter g, MapOverlayView v) {
        if (!S.on) return;
        PaintMapView.draw(
                g, v, S.tool(), S.brush, stroke == 2, S.selArea(), S.selSub(), onPanel(v.mouseX(), v.mouseY()));
    }

    // ------------------------------------------------------------------ drawing (panel)

    /** The side panel, left of the map under the search box. */
    @Override
    public void drawPanel(Painter g, MapOverlayView v, int mx, int my) {
        if (!S.on || v.world() == null) return;
        panel.refreshRows(LivePaintStores.INSTANCE, v.world(), S.devTarget, System.currentTimeMillis());
        PaintHistory h = history(v.world());
        PaintPanelView.Ui ui = new PaintPanelView.Ui(
                S.tool(),
                S.brush,
                S.bandOnly,
                S.eraseOn,
                S.showObserved(),
                S.selectedOnly(),
                S.devTarget,
                S.checkOn(),
                S.reviewOn(),
                seeding,
                CLEAR.armed(System.currentTimeMillis()),
                S.newKind(),
                S.selArea(),
                S.selSub(),
                filter.text(),
                filterFocus,
                status,
                statusUntil,
                h.undoSize(),
                h.redoSize());
        PaintPanelView.draw(g, v, mx, my, panel, ui);
    }
}
