package com.drtheory.companion.app.menu;

import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.Changelog;
import com.drtheory.companion.platform.ModVersion;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.MainTabs;
import com.drtheory.companion.ui.MenuButtons;
import com.drtheory.companion.ui.ModText;
import com.drtheory.companion.ui.ScaledText;
import com.drtheory.companion.ui.ScrollBar;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The Changelog tab: the release notes ({@link Changelog}) grouped by version, newest first, scrollable. */
public class GuiChangelog extends Screen implements com.drtheory.companion.ui.MenuPage {

    private final Screen parent;
    private final List<String> lines = Changelog.lines(Changelog.load());
    private List<String> wrapped;
    private int wrappedFor = -1, scroll;
    private final ScrollBar bar = new ScrollBar();
    private int px, py, pw, ph;

    public GuiChangelog(Screen parent) {
        super(Component.literal(Lang.get("drtcompanion.changelog.drtCompanionChangelog")));
        this.parent = com.drtheory.companion.ui.MenuPage.resolve(parent);
    }

    private List<String> wrapped(int wrapW) {
        if (wrapped == null || wrappedFor != wrapW) {
            wrapped = new ArrayList<>();
            for (String raw : lines) {
                if (raw.isEmpty()) {
                    wrapped.add("");
                    continue;
                }
                List<String> parts = ScaledText.wrap(font, raw, raw.startsWith("- ") ? wrapW - 8 : wrapW);
                for (int i = 0; i < parts.size(); i++)
                    wrapped.add((raw.startsWith("- ") && i > 0 ? "  " : "") + parts.get(i));
            }
            wrappedFor = wrapW;
        }
        return wrapped;
    }

    @Override
    protected void init() {
        pw = Math.min(width - 20, 600);
        ph = Math.min(height - 20, 340);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        MenuButtons.add(this, px, py, pw, this::addRenderableWidget);
        addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.changelog.doneButton")), b -> onClose())
                        .bounds(px + pw - 88, py + ph - 26, 80, 18)
                        .build());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public Screen origin() {
        return parent;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        int v = bar.drag(e.y());
        if (v >= 0) {
            scroll = v;
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        bar.release();
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.max(0, scroll + (sy > 0 ? -18 : 18));
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int v = bar.press(e.x(), e.y());
            if (v >= 0) {
                scroll = v;
                return true;
            }
        }
        if (super.mouseClicked(e, doubleClick)) return true;
        return MainTabs.click(minecraft, font, px, py, pw, e.x(), e.y(), "changelog");
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        bar.hide();
        g.fill(px, py, px + pw, py + ph, CoreTokens.POPUP.argb());
        g.fill(px, py, px + 2, py + ph, CoreTokens.ACCENT.argb());
        MainTabs.draw(g, font, px, py, pw, "changelog", mx, my);
        String ver = "§8v" + ModVersion.VERSION;
        ModText.text(g, font, ver, px + pw - 96 - font.width(ver), py + ph - 21, CoreTokens.FAINT.argb(), false);
        g.fill(px + 6, py + 22, px + pw - 6, py + ph - 32, CoreTokens.PANE.argb());
        int top = py + 25, bottom = py + ph - 34, wrapW = (int) ((pw - 32) / ScaledText.TEXT), lineH = 9, gapH = 4;
        List<String> rows = wrapped(wrapW);
        int total = 0;
        for (String l : rows) total += l.isEmpty() ? gapH : lineH;
        int viewH = bottom - top - 2;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, total + 6 - viewH)));
        g.enableScissor(px + 6, top, px + pw - 6, bottom);
        int y = top + 3 - scroll;
        for (String l : rows) {
            if (l.isEmpty()) {
                y += gapH;
                continue;
            }
            if (y + lineH >= top && y <= bottom)
                ScaledText.text(g, font, l, px + 12, y, CoreTokens.VALUE.argb(), false);
            y += lineH;
        }
        g.disableScissor();
        bar.update(px + pw - 6 - ScrollBar.W - 1, top + 1, viewH, total + 6, viewH, scroll);
        bar.draw(g, mx, my);
        if (bar.shown())
            ScaledText.text(
                    g,
                    font,
                    Lang.get("drtcompanion.changelog.scrollForMore"),
                    px + 12,
                    py + ph - 21,
                    CoreTokens.FAINT.argb(),
                    false);
        super.extractRenderState(g, mx, my, pt);
    }
}
