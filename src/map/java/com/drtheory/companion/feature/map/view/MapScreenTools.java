package com.drtheory.companion.feature.map.view;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.feature.map.model.MapFrame;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

/**
 * What the map screen asks of the maintainer map tools (the {@code maptools} module: the region paint mode and its button). One
 * instance per map screen, made by {@link MapToolsHook#newScreen()}; {@link #NONE} (no module) is never on, draws nothing and takes
 * no input, so the screen behaves as if the tools did not exist.
 */
public interface MapScreenTools {

    /** What a click of the tools took: the log tag, whether the click starts a pan of the map and a box the map should fit (or null). */
    record Click(String tag, boolean pan, double[] focus) {}

    /** The tools' mode is on (the screen then routes input to them). */
    boolean on();

    /** The pointer is over the tools' side panel. */
    boolean onPanel(double mx, double my);

    /** A click on the map area while {@link #on()}; never null (the click is taken in the mode). */
    Click click(MapOverlayView v, double mx, double my, int button);

    boolean scrolled(double mx, double my, double sy);

    void mapDrag(MapOverlayView v, double mx, double my);

    boolean dragging();

    void release();

    boolean keyPressed(KeyEvent e, String world);

    boolean charTyped(CharacterEvent e);

    /** The readout line while {@link #on()}. */
    String readout(MapOverlayView v, boolean inMap);

    void drawMap(Painter g, MapOverlayView v);

    void drawPanel(Painter g, MapOverlayView v, int mx, int my);

    /** Leaves the mode (Esc, closing the map). */
    void leave();

    /** Draws the tools' button (when the tools are enabled) at the place {@link #sync} last laid out. */
    void drawButton(Painter g, int mx, int my);

    /** A click at the point: when it landed on the tools' button, toggles the mode and returns true. */
    boolean buttonClicked(double x, double y);

    /** Follows the layout and the settings each frame. */
    void sync(MapFrame f);

    /** No tools: the map without the {@code maptools} module. */
    MapScreenTools NONE = new MapScreenTools() {
        @Override
        public boolean on() {
            return false;
        }

        @Override
        public boolean onPanel(double mx, double my) {
            return false;
        }

        @Override
        public Click click(MapOverlayView v, double mx, double my, int button) {
            return new Click("tools:none", false, null);
        }

        @Override
        public boolean scrolled(double mx, double my, double sy) {
            return false;
        }

        @Override
        public void mapDrag(MapOverlayView v, double mx, double my) {}

        @Override
        public boolean dragging() {
            return false;
        }

        @Override
        public void release() {}

        @Override
        public boolean keyPressed(KeyEvent e, String world) {
            return false;
        }

        @Override
        public boolean charTyped(CharacterEvent e) {
            return false;
        }

        @Override
        public String readout(MapOverlayView v, boolean inMap) {
            return "";
        }

        @Override
        public void drawMap(Painter g, MapOverlayView v) {}

        @Override
        public void drawPanel(Painter g, MapOverlayView v, int mx, int my) {}

        @Override
        public void leave() {}

        @Override
        public void drawButton(Painter g, int mx, int my) {}

        @Override
        public boolean buttonClicked(double x, double y) {
            return false;
        }

        @Override
        public void sync(MapFrame f) {}
    };
}
