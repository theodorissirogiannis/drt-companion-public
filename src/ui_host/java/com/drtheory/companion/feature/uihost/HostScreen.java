package com.drtheory.companion.feature.uihost;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiFrame;
import com.drtheory.companion.ui.GuiPainter;
import com.drtheory.companion.ui.MainTabs;
import com.drtheory.companion.ui.MenuButtons;
import com.drtheory.companion.ui.PanelFrame;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.jspecify.annotations.Nullable;

/**
 * The game screen of an open SCREEN contribution: a thin adapter that forwards its events to the {@link ScreenSession}.
 * It adds the chrome that is core UI and knows no module: the main tab strip (the model's {@code menuTab} marked) and the
 * module navigation buttons ({@code MenuButtons.add}). Escape and {@code onClose} close the session and return to
 * the parent screen.
 */
final class HostScreen extends Screen implements com.drtheory.companion.ui.MenuPage {

    private final ScreenSession session;
    private final @Nullable Screen parent;
    private int mouseX, mouseY;

    HostScreen(ScreenSession session, @Nullable Screen parent) {
        super(session.title());
        this.session = session;
        this.parent = com.drtheory.companion.ui.MenuPage.resolve(parent);
    }

    /** The frame of one call: the shared painter over the graphics and the screen's numbers. */
    private record ScreenFrame(Painter painter, int width, int height, int mouseX, int mouseY, float partialTick)
            implements UiFrame {
        @Override
        public @Nullable Screen screen() {
            return null;
        }

        @Override
        public int containerX() {
            return 0;
        }

        @Override
        public int containerY() {
            return 0;
        }

        @Override
        public int containerWidth() {
            return 0;
        }

        @Override
        public int containerHeight() {
            return 0;
        }
    }

    @Override
    protected void init() {
        PanelFrame f = session.layout(width, height);
        MenuButtons.add(this, f.px(), f.py(), f.pw(), this::addRenderableWidget);
    }

    /** A host screen never pauses the game (DRT is a multiplayer mod; a map must not freeze a singleplayer world). */
    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        session.tick();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        mouseX = mx;
        mouseY = my;
        session.draw(new ScreenFrame(new GuiPainter(g, font), width, height, mx, my, pt));
        PanelFrame w = session.window();
        String tab = session.menuTab();
        if (tab != null) MainTabs.draw(g, font, w.px(), w.py(), w.pw(), tab, mx, my);
        super.extractRenderState(g, mx, my, pt);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (super.mouseClicked(e, doubleClick)) return true;
        boolean used = clickedInSession(e);
        if (session.closeRequested()) onClose();
        return used;
    }

    private boolean clickedInSession(MouseButtonEvent e) {
        PanelFrame w = session.window();
        String tab = session.menuTab();
        if (tab != null && MainTabs.click(minecraft, font, w.px(), w.py(), w.pw(), e.x(), e.y(), tab)) return true;
        return session.click(e.x(), e.y(), e.button());
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        return session.drag(e.x(), e.y(), e.button(), dx, dy) || super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        return session.release(e.x(), e.y(), e.button()) || super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        PanelFrame w = session.window();
        String tab = session.menuTab();
        if (tab != null && MainTabs.scroll(font, w.px(), w.py(), w.pw(), tab, mx, my, sy)) return true;
        return session.scroll(mx, my, sy) || super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        return session.key(e.key(), e.modifiers()) || super.keyPressed(e);
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        return session.typed(e.codepoint()) || super.charTyped(e);
    }

    @Override
    public @Nullable Screen origin() {
        return parent;
    }

    @Override
    public void onClose() {
        session.close();
        minecraft.gui.setScreen(parent);
    }
}
