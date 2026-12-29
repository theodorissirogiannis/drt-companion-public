package com.drtheory.companion.feature.map.view;

import static com.drtheory.companion.ui.CoreTokens.ACCENT;
import static com.drtheory.companion.ui.CoreTokens.TEXT;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.domain.world.MapView;
import com.drtheory.companion.feature.map.MapModule;
import com.drtheory.companion.feature.map.MapSearch;
import com.drtheory.companion.feature.map.MapSearch.Candidate;
import com.drtheory.companion.feature.map.MapTokens;
import com.drtheory.companion.feature.map.atlas.AtlasSearch;
import com.drtheory.companion.feature.map.markers.MarkerStore;
import com.drtheory.companion.feature.map.obs.ores.api.OreLayer;
import com.drtheory.companion.feature.map.obs.ponds.api.PondLayer;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.FitText;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

/**
 * The map screen's search box (top left of the map area; {@link GuiMap} makes one per screen and forwards drawing,
 * clicks and keys). {@code /} or a click on the box starts typing; the result list under it shows up to
 * {@value MapSearch#MAX_RESULTS} matches ({@link MapSearch}: markers, named elites, fish ponds by species, ore veins by
 * type of the viewed world), Up / Down pick, Enter or a click takes the result: the screen centres on it
 * ({@code onPick}) and a ring pulses around the spot for {@value #HIGHLIGHT_MS} ms. Esc closes the search only (the
 * map stays); while it has focus it swallows every key so typing {@code m} or Space does not close or move the map.
 * <p>
 * 26.3 input: {@link GuiMap#keyPressed(KeyEvent)} gets {@link KeyEvent#key()} (GLFW codes in {@link InputConstants}) and
 * {@link GuiMap#charTyped(CharacterEvent)} the typed code point, which is layout independent, so {@code /} is
 * recognised by its character, not its key.
 */
public final class MapSearchBox {

    /** Height of the box; the screen's capture status lines start below it. */
    public static final int HEIGHT = 14;

    private static final int W = 132, ROW = 12, MAX_CHARS = 40, HIGHLIGHT_MS = 3000;
    private static final long REBUILD_MS = 1500L;
    private static final ColourToken MUTED = MapTokens.MUTED_GREY;

    private final Consumer<Candidate> onPick;
    private final StringBuilder text = new StringBuilder();
    private boolean focused, dirty = true;
    private List<Candidate> results = List.of();
    private int selected;
    private long builtAt, slashAt;
    private static final long SLASH_ECHO_MS = 250L;
    private String world;
    private double refX, refZ;
    private int boxX, boxY;
    private double hlX, hlZ;
    private long hlUntil;

    public MapSearchBox(Consumer<Candidate> onPick) {
        this.onPick = onPick;
    }

    /** What was typed. */
    String text() {
        return text.toString();
    }

    /** Whether the box has focus (typing goes to it). */
    public boolean active() {
        return focused;
    }

    public void close() {
        setFocus(false);
    }

    /**
     * Focuses or unfocuses the box. With 26.3's SDL3 input backend the game only receives typed characters while text input is
     * started ({@code TextInputManager.startTextInput}; a vanilla EditBox does it when it gains focus), so without this the
     * box would get key presses but never a character: the cause of "search does not work".
     */
    private void setFocus(boolean on) {
        if (focused == on) return;
        focused = on;
        try {
            var tim = Minecraft.getInstance().textInputManager();
            if (on) tim.startTextInput(this);
            else tim.stopTextInput(this);
        } catch (RuntimeException | LinkageError ignored) {
            // no game (tests): nothing to start
        }
    }

    // ------------------------------------------------------------------ drawing

    /** The end of {@code s} that fits {@code maxPx}: what a box shows while the caret is at the end. */
    private static String tail(Painter g, String s, int maxPx) {
        int from = 0;
        while (from < s.length() && MapDraw.width(g, s.substring(from)) > maxPx) from++;
        return s.substring(from);
    }

    /** Draws the box, its result list and the highlight ring; call inside the map's scissor, after the overlays. */
    public void draw(Painter g, MapView view, double vcx, double vcz, String world, int vx, int vy, int mx, int my) {
        long now = System.currentTimeMillis();
        boxX = vx + 4;
        boxY = vy + 4;
        this.world = world;
        refX = view.cx();
        refZ = view.cz();
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null && world != null && world.equals(MapModule.drawWorld())) {
            refX = mc.player.getX();
            refZ = mc.player.getZ();
        }
        if (now < hlUntil) drawRing(g, view, vcx, vcz, now);
        if (focused && (dirty || now - builtAt > REBUILD_MS)) rebuild(now);
        MapDraw.rect(
                g,
                boxX,
                boxY,
                boxX + W,
                boxY + HEIGHT,
                MapTokens.data(focused ? CoreTokens.POPUP.argb() : CoreTokens.PANE.argb()));
        MapDraw.rect(g, boxX, boxY, boxX + W, boxY + 1, focused ? ACCENT : MapTokens.RULE);
        if (text.length() == 0 && !focused) {
            MapDraw.text(g, "/ Search", boxX + 4, boxY + 3, MUTED, false);
        } else {
            String shown = tail(g, text.toString(), W - 14);
            MapDraw.text(g, shown, boxX + 4, boxY + 3, TEXT, false);
            if (focused && (now / 500) % 2 == 0)
                MapDraw.rect(
                        g,
                        boxX + 4 + MapDraw.width(g, shown),
                        boxY + 2,
                        boxX + 5 + MapDraw.width(g, shown),
                        boxY + HEIGHT - 2,
                        TEXT);
        }
        if (!focused || text.toString().trim().isEmpty()) return;
        int y = boxY + HEIGHT + 1;
        if (results.isEmpty()) {
            MapDraw.rect(g, boxX, y, boxX + W, y + ROW, CoreTokens.POPUP);
            MapDraw.text(g, "No match", boxX + 4, y + 2, MUTED, false);
            return;
        }
        for (int i = 0; i < results.size(); i++) {
            Candidate c = results.get(i);
            int ry = y + i * ROW;
            boolean hov = mx >= boxX && mx < boxX + W && my >= ry && my < ry + ROW;
            MapDraw.rect(
                    g,
                    boxX,
                    ry,
                    boxX + W,
                    ry + ROW,
                    MapTokens.data(
                            i == selected
                                    ? MapTokens.SELECTED_ROW.argb()
                                    : hov ? MapTokens.HOVER_ROW.argb() : CoreTokens.POPUP.argb()));
            String name = FitText.cut(g, c.name(), W - 8, 1f);
            MapDraw.text(g, name, boxX + 4, ry + 2, TEXT, false);
        }
        Candidate sel = results.get(Math.min(selected, results.size() - 1));
        MapDraw.rect(
                g, boxX, y + results.size() * ROW, boxX + W, y + results.size() * ROW + ROW, MapTokens.SEARCH_FOOTER);
        MapDraw.text(g, FitText.cut(g, sel.detail(), W - 8, 1f), boxX + 4, y + results.size() * ROW + 2, MUTED, false);
    }

    private void drawRing(Painter g, MapView view, double vcx, double vcz, long now) {
        int sx = (int) Math.round(view.screenX(hlX, vcx)), sy = (int) Math.round(view.screenZ(hlZ, vcz));
        double phase = (now % 600) / 600.0;
        int r = 12 + (int) Math.round(phase * 6);
        int alpha = (int) (255 * (1 - phase) * Math.min(1.0, (hlUntil - now) / 600.0));
        int c = (Math.max(40, alpha) << 24) | 0xFBBF24;
        MapDraw.rect(g, sx - r, sy - r, sx + r, sy - r + 2, MapTokens.data(c));
        MapDraw.rect(g, sx - r, sy + r - 2, sx + r, sy + r, MapTokens.data(c));
        MapDraw.rect(g, sx - r, sy - r, sx - r + 2, sy + r, MapTokens.data(c));
        MapDraw.rect(g, sx + r - 2, sy - r, sx + r, sy + r, MapTokens.data(c));
    }

    private void rebuild(long now) {
        dirty = false;
        builtAt = now;
        if (world == null) {
            results = List.of();
            return;
        }
        List<Candidate> all = new ArrayList<>(
                MapSearch.candidates(MarkerStore.get().of(world), PondLayer.ponds(world), OreLayer.veins(world)));
        all.addAll(AtlasSearch.candidates(
                MapAtlasState.data(), world, l -> true)); // the names of regions, sub-regions and territories
        results = MapSearch.rank(text.toString(), all, refX, refZ, MapSearch.MAX_RESULTS);
        selected = Math.min(selected, Math.max(0, results.size() - 1));
    }

    // ------------------------------------------------------------------ input

    /** A click on the map screen's map area. Returns whether the box used it (clicking elsewhere drops the focus). */
    public boolean click(double mx, double my, boolean left) {
        boolean inBox = mx >= boxX && mx < boxX + W && my >= boxY && my < boxY + HEIGHT;
        if (inBox) {
            if (left) {
                setFocus(true);
                dirty = true;
            }
            return true;
        }
        if (focused && left && !results.isEmpty() && mx >= boxX && mx < boxX + W) {
            int i = (int) ((my - (boxY + HEIGHT + 1)) / ROW);
            if (my >= boxY + HEIGHT + 1 && i >= 0 && i < results.size()) {
                pick(results.get(i));
                return true;
            }
        }
        setFocus(false);
        return false;
    }

    /** Key presses; returns whether it was used. Not focused: nothing (the screen's keys apply). */
    public boolean keyPressed(KeyEvent e) {
        int k = e.key();
        if (!focused) {
            if (k != InputConstants.KEY_SLASH || e.hasControlDown() || e.hasAltDown()) return false;
            setFocus(true); // "/" starts the search even before any character event can arrive
            dirty = true;
            slashAt = System.currentTimeMillis();
            return true;
        }
        if (k == InputConstants.KEY_ESCAPE) setFocus(false);
        else if (k == InputConstants.KEY_RETURN || k == InputConstants.KEY_NUMPADENTER) {
            if (!results.isEmpty()) pick(results.get(Math.min(selected, results.size() - 1)));
        } else if (k == InputConstants.KEY_BACKSPACE) {
            if (text.length() > 0) text.setLength(text.length() - 1);
            selected = 0;
            dirty = true;
        } else if (k == InputConstants.KEY_DELETE) {
            text.setLength(0);
            selected = 0;
            dirty = true;
        } else if (k == InputConstants.KEY_DOWN && !results.isEmpty()) selected = (selected + 1) % results.size();
        else if (k == InputConstants.KEY_UP && !results.isEmpty())
            selected = (selected - 1 + results.size()) % results.size();
        return true; // everything else is swallowed so typing never moves or closes the map
    }

    /** Typed characters: {@code /} starts the search, then they go into the text. Returns whether it was used. */
    public boolean charTyped(CharacterEvent e) {
        int cp = e.codepoint();
        if (!focused) {
            if (cp != '/') return false;
            setFocus(true);
            dirty = true;
            return true;
        }
        if (cp == '/'
                && System.currentTimeMillis() - slashAt
                        < SLASH_ECHO_MS) { // the character of the "/" key press that just opened the box
            slashAt = 0;
            return true;
        }
        if (cp < 32 || cp == 127 || text.length() >= MAX_CHARS) return true;
        text.appendCodePoint(cp);
        selected = 0;
        dirty = true;
        return true;
    }

    private void pick(Candidate c) {
        setFocus(false);
        text.setLength(0);
        selected = 0;
        results = new ArrayList<>();
        if (AtlasSearch.layerOf(c) == null) { // an atlas shape pulses its own outline instead of the ring
            hlX = c.x();
            hlZ = c.z();
            hlUntil = System.currentTimeMillis() + HIGHLIGHT_MS;
        }
        onPick.accept(c);
    }
}
