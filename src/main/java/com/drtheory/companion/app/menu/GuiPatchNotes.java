package com.drtheory.companion.app.menu;

import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.core.text.PatchNotes;
import com.drtheory.companion.platform.ModVersion;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.MainTabs;
import com.drtheory.companion.ui.MenuButtons;
import com.drtheory.companion.ui.ModText;
import com.drtheory.companion.ui.ScaledText;
import com.drtheory.companion.ui.ScrollBar;
import com.mojang.blaze3d.platform.InputConstants;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The Patch notes tab: the bundled summary of DR's patch notes ({@link PatchNotes}), scrollable, with a headline and a
 * "Full patch notes" link at the top that opens DR's page through vanilla's confirm-link screen.
 */
public class GuiPatchNotes extends Screen implements com.drtheory.companion.ui.MenuPage {

    private static final String LINK = Lang.get("drtcompanion.patchNotes.fullPatchNotes");

    private final Screen parent;
    private final PatchNotes.@Nullable Notes notes = PatchNotes.load();
    private List<String> wrapped;
    private int wrappedFor = -1, scroll;
    private final ScrollBar bar = new ScrollBar();
    private int px, py, pw, ph;

    public GuiPatchNotes(Screen parent) {
        super(Component.literal(Lang.get("drtcompanion.patchNotes.drtCompanionPatchNotes")));
        this.parent = com.drtheory.companion.ui.MenuPage.resolve(parent);
    }

    private List<String> wrapped(int wrapW) {
        if (wrapped == null || wrappedFor != wrapW) {
            wrapped = new ArrayList<>();
            for (String raw : notes == null
                    ? List.of(Lang.get("drtcompanion.patchNotes.thePatchNotesAre"))
                    : PatchNotes.lines(notes)) {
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
                Button.builder(Component.literal(Lang.get("drtcompanion.patchNotes.doneButton")), b -> onClose())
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

    private boolean overLink(double mx, double my) {
        return notes != null && mx >= px + 12 && mx <= px + 12 + font.width(LINK) && my >= py + 36 && my <= py + 46;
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
        if (overLink(e.x(), e.y())) {
            ConfirmLinkScreen.confirmLinkNow(this, URI.create(notes.source()));
            return true;
        }
        return MainTabs.click(minecraft, font, px, py, pw, e.x(), e.y(), "patchnotes");
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        bar.hide();
        g.fill(px, py, px + pw, py + ph, CoreTokens.POPUP.argb());
        g.fill(px, py, px + 2, py + ph, CoreTokens.ACCENT.argb());
        MainTabs.draw(g, font, px, py, pw, "patchnotes", mx, my);
        String ver = "§8v" + ModVersion.VERSION;
        ModText.text(g, font, ver, px + pw - 96 - font.width(ver), py + ph - 21, CoreTokens.FAINT.argb(), false);
        g.fill(px + 6, py + 22, px + pw - 6, py + ph - 32, CoreTokens.PANE.argb());
        if (notes != null) {
            ModText.text(g, font, "§l" + PatchNotes.headline(notes), px + 12, py + 26, CoreTokens.VALUE.argb(), false);
            ModText.text(
                    g,
                    font,
                    "§n" + LINK,
                    px + 12,
                    py + 36,
                    overLink(mx, my) ? CoreTokens.WHITE.argb() : CoreTokens.ACCENT.argb(),
                    false);
        }
        int top = py + 50, bottom = py + ph - 34, wrapW = (int) ((pw - 32) / ScaledText.TEXT), lineH = 9, gapH = 4;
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
                    Lang.get("drtcompanion.patchNotes.scrollForMore"),
                    px + 12,
                    py + ph - 21,
                    CoreTokens.FAINT.argb(),
                    false);
        super.extractRenderState(g, mx, my, pt);
    }
}
