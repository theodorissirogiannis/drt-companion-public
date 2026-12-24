package com.drtheory.companion.feature.uihost;

import com.drtheory.companion.api.v0.ui.UiLayout;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.ScaledText;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Move HUD, the standard host's layout editor. The HUD keeps drawing underneath (with sample data where an element is empty);
 * every element the layout has bounds for gets an outline and a name. Click to select (yellow), drag to move, resize with the
 * - / + buttons under the selected element or the mouse wheel (50-200 %), right-click to reset one, "Reset all" to reset
 * everything. The visibility button next to the size controls cycles Always / Only chat / Preview. Offsets are saved on release
 * (config {@code hud_offsets}); a moved or scaled contribution is published through {@code moved} / {@code scaled}.
 */
final class LayoutEditorScreen extends Screen {

    private static final int RIGHT_BUTTON = 1;
    private static final int CTRL_W = 12, CTRL_H = 11, PCT_W = 30, CHAT_W = 62;

    private final Screen parent;
    private final UiLayout layout;
    private final LayoutEditorModel model;
    private final Consumer<String> moved;
    private final Consumer<String> scaled;
    private @Nullable String dragging, selected;
    private double grabX, grabY;
    private int startDx, startDy, liveDx, liveDy;

    LayoutEditorScreen(@Nullable Screen parent, UiLayout layout, Consumer<String> moved, Consumer<String> scaled) {
        super(Component.translatable("drtcompanion.hudEditor.drtCompanionMoveHud"));
        this.parent = parent;
        this.layout = layout;
        this.model = new LayoutEditorModel(layout);
        this.moved = moved;
        this.scaled = scaled;
    }

    @Override
    protected void init() {
        layout.setEditing(true);
        int cx = width / 2;
        addRenderableWidget(Button.builder(Component.translatable("drtcompanion.hudEditor.resetAll"), b -> {
                    model.resetAll();
                    for (String id : layout.ids()) {
                        moved.accept(id);
                        scaled.accept(id);
                    }
                })
                .bounds(cx - 104, height / 2 - 10, 100, 20)
                .build());
        addRenderableWidget(Button.builder(Component.translatable("drtcompanion.hudEditor.doneButton"), b -> onClose())
                .bounds(cx + 4, height / 2 - 10, 100, 20)
                .build());
    }

    @Override
    public void removed() {
        layout.setEditing(false);
    }

    @Override
    public void onClose() {
        layout.setEditing(false);
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private String label(String id) {
        String key = "drtcompanion.hud." + id;
        return Language.getInstance().has(key) ? I18n.get(key) : id;
    }

    private static String modeLabel(int mode) {
        return I18n.get("drtcompanion.hud.visibility."
                + (mode == UiLayout.CHAT ? "chat" : mode == UiLayout.PREVIEW ? "preview" : "always"));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (super.mouseClicked(e, doubleClick)) return true;
        int ctrl = controlAt(e.x(), e.y());
        String sel = selected;
        if (ctrl == 2 && sel != null) {
            layout.setMode(sel, LayoutEditorModel.cycle(layout.mode(sel), e.button() != RIGHT_BUTTON));
            return true;
        }
        if (ctrl != 0 && sel != null) {
            layout.resize(sel, layout.pct(sel) + ctrl * 10);
            scaled.accept(sel);
            return true;
        }
        LayoutEditorModel.Entry hit = model.at(width, height, e.x(), e.y());
        if (hit == null) {
            selected = null;
            return false;
        }
        selected = hit.id();
        if (e.button() == RIGHT_BUTTON) {
            layout.move(hit.id(), 0, 0, true);
            layout.resize(hit.id(), 100);
            moved.accept(hit.id());
            scaled.accept(hit.id());
            return true;
        }
        dragging = hit.id();
        grabX = e.x();
        grabY = e.y();
        startDx = liveDx = layout.dx(hit.id());
        startDy = liveDy = layout.dy(hit.id());
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        String id = dragging;
        if (id == null) return super.mouseDragged(e, dx, dy);
        int[] o = model.dragTo(id, startDx, startDy, e.x() - grabX, e.y() - grabY, width, height);
        liveDx = o[0];
        liveDy = o[1];
        layout.move(id, liveDx, liveDy, false);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        LayoutEditorModel.Entry hit = model.at(width, height, mx, my);
        if (hit == null) return false;
        layout.resize(hit.id(), layout.pct(hit.id()) + (sy > 0 ? 10 : -10));
        scaled.accept(hit.id());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        String id = dragging;
        if (id != null) {
            layout.move(id, liveDx, liveDy, true);
            moved.accept(id);
            dragging = null;
            return true;
        }
        return super.mouseReleased(e);
    }

    // ---- size controls under the selected element: [-] 100% [+]

    /** Top-left of the selected element's size controls (below its box, or above when it sits at the bottom). */
    private int @Nullable [] controls(@Nullable String id) {
        int[] r = id == null ? null : layout.screenRect(id, width, height);
        if (r == null) return null;
        int x = r[0], y = r[1] + r[3] + 3;
        if (y + CTRL_H > height - 2) y = r[1] - CTRL_H - 11;
        return new int[] {Math.max(2, Math.min(width - (CTRL_W * 2 + PCT_W + 3 + CHAT_W) - 2, x)), y};
    }

    /** -1 = minus, +1 = plus, 2 = visibility, 0 = none. */
    private int controlAt(double mx, double my) {
        int[] c = controls(selected);
        if (c == null) return 0;
        if (my < c[1] || my >= c[1] + CTRL_H) return 0;
        if (mx >= c[0] && mx < c[0] + CTRL_W) return -1;
        if (mx >= c[0] + CTRL_W + PCT_W && mx < c[0] + 2 * CTRL_W + PCT_W) return 1;
        int tx = c[0] + 2 * CTRL_W + PCT_W + 3;
        if (mx >= tx && mx < tx + CHAT_W) return 2;
        return 0;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        LayoutEditorModel.Entry hover = model.at(width, height, mx, my);
        for (LayoutEditorModel.Entry en : model.entries(width, height)) {
            String id = en.id();
            int x = en.rect()[0], y = en.rect()[1], w = en.rect()[2], h = en.rect()[3];
            boolean drag = id.equals(dragging);
            if (drag || (hover != null && id.equals(hover.id())) || id.equals(selected))
                g.fill(
                        x,
                        y,
                        x + w,
                        y + h,
                        CoreTokens.ACCENT.withAlphaByte(drag ? 0x50 : 0x30).argb());
            g.outline(
                    x - 1,
                    y - 1,
                    w + 2,
                    h + 2,
                    id.equals(selected)
                            ? CoreTokens.YELLOW.argb()
                            : CoreTokens.ACCENT.withAlphaByte(0xC0).argb());
            int mode = layout.mode(id);
            ScaledText.text(
                    g,
                    font,
                    "§b" + label(id) + (layout.pct(id) != 100 ? " §7" + layout.pct(id) + "%" : "")
                            + (mode == UiLayout.CHAT
                                    ? I18n.get("drtcompanion.hudEditor.chatOnly")
                                    : mode == UiLayout.PREVIEW ? I18n.get("drtcompanion.hudEditor.preview") : ""),
                    x,
                    Math.max(0, y - 8),
                    CoreTokens.WHITE.argb(),
                    true);
        }
        int[] c = controls(selected);
        String sel = selected;
        if (c != null && sel != null) {
            int hv = controlAt(mx, my);
            button(g, c[0], c[1], "-", hv == -1);
            g.fill(c[0] + CTRL_W, c[1], c[0] + CTRL_W + PCT_W, c[1] + CTRL_H, CoreTokens.HUD_PANEL_DARK.argb());
            String pct = layout.pct(sel) + "%";
            g.text(
                    font,
                    pct,
                    c[0] + CTRL_W + PCT_W / 2 - font.width(pct) / 2,
                    c[1] + 2,
                    CoreTokens.WHITE.argb(),
                    false);
            button(g, c[0] + CTRL_W + PCT_W, c[1], "+", hv == 1);
            int tx = c[0] + 2 * CTRL_W + PCT_W + 3;
            int vis = layout.mode(sel);
            g.fill(
                    tx,
                    c[1],
                    tx + CHAT_W,
                    c[1] + CTRL_H,
                    hv == 2
                            ? CoreTokens.ACCENT.argb()
                            : vis == UiLayout.CHAT
                                    ? CoreTokens.LAYOUT_CHAT_MODE.argb()
                                    : vis == UiLayout.PREVIEW
                                            ? CoreTokens.LAYOUT_PREVIEW_MODE.argb()
                                            : CoreTokens.CHIP.argb());
            String lbl = modeLabel(vis);
            g.text(font, lbl, tx + CHAT_W / 2 - font.width(lbl) / 2, c[1] + 2, CoreTokens.WHITE.argb(), false);
        }
        String help = FitText.cut(font, I18n.get("drtcompanion.hudEditor.clickToSelectDrag"), width - 20);
        g.text(font, help, width / 2 - font.width(help) / 2, height / 2 - 24, CoreTokens.WHITE.argb(), true);
        String party = FitText.cut(font, I18n.get("drtcompanion.hudEditor.thePartyFramesAre"), width - 20);
        g.text(font, party, width / 2 - font.width(party) / 2, height / 2 - 36, CoreTokens.LAYOUT_HINT.argb(), true);
        super.extractRenderState(g, mx, my, pt);
    }

    private void button(GuiGraphicsExtractor g, int x, int y, String s, boolean hover) {
        g.fill(x, y, x + CTRL_W, y + CTRL_H, hover ? CoreTokens.ACCENT.argb() : CoreTokens.CHIP.argb());
        g.text(font, s, x + CTRL_W / 2 - font.width(s) / 2, y + 2, CoreTokens.WHITE.argb(), false);
    }
}
