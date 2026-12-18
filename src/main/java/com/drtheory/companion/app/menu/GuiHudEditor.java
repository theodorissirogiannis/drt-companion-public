package com.drtheory.companion.app.menu;

import com.drtheory.companion.core.io.Lang;
import com.drtheory.companion.feature.hud.HudHit;
import com.drtheory.companion.feature.hud.HudPos;
import com.drtheory.companion.feature.hud.HudVisibility;
import com.drtheory.companion.feature.hud.PanelsLayout;
import com.drtheory.companion.feature.hud.StatPanel;
import com.drtheory.companion.ui.FitText;
import com.drtheory.companion.ui.Theme;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * HUD settings → Move HUD. The HUD keeps drawing underneath (with sample data where an element is empty); every
 * movable element gets an outline + name. Click to select (yellow), drag to move, resize with the − / + buttons under
 * the selected element or the mouse wheel (50–200 %), right-click to reset one, "Reset all" to reset everything.
 * The "Chat" toggle next to the size controls makes an element chat-only: hidden until you open the chat (T).
 * Offsets are saved on release (config hud_offsets).
 */
public class GuiHudEditor extends Screen {

    private static final int OUTLINE = 0xC038BDF8, HOVER_FILL = 0x3038BDF8, DRAG_FILL = 0x5038BDF8;

    private final Screen parent;
    private HudPos.El dragging, selected;
    private double grabX, grabY;
    private int startDx, startDy, liveDx, liveDy;

    public GuiHudEditor(Screen parent) {
        super(Component.literal(Lang.get("drtcompanion.hudEditor.drtCompanionMoveHud")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        HudPos.setEditing(true);
        int cx = width / 2;
        addRenderableWidget(Button.builder(Component.literal(Lang.get("drtcompanion.hudEditor.resetAll")), b -> {
                    for (HudPos.El e : HudPos.all()) {
                        HudPos.move(e, 0, 0, true);
                        HudPos.resize(e, 100);
                    }
                })
                .bounds(cx - 104, height / 2 - 10, 100, 20)
                .build());
        addRenderableWidget(
                Button.builder(Component.literal(Lang.get("drtcompanion.hudEditor.doneButton")), b -> onClose())
                        .bounds(cx + 4, height / 2 - 10, 100, 20)
                        .build());
    }

    @Override
    public void removed() {
        HudPos.setEditing(false);
    }

    @Override
    public void onClose() {
        HudPos.setEditing(false);
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** The smallest element box under the cursor (a click meant for a small panel never grabs the big one under it). */
    private HudPos.El at(double mx, double my) {
        List<HudPos.El> els = new ArrayList<>();
        List<int[]> boxes = new ArrayList<>();
        for (HudPos.El e : HudPos.all()) {
            if (e.w <= 0) continue;
            els.add(e);
            boxes.add(new int[] {e.sx(), e.sy(), e.sw(), e.sh()});
        }
        int i = HudHit.smallest(boxes, mx, my);
        return i < 0 ? null : els.get(i);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (super.mouseClicked(e, doubleClick)) return true;
        int ctrl = controlAt(e.x(), e.y());
        if (ctrl == 2) {
            HudPos.setMode(
                    selected,
                    e.button() == InputConstants.MOUSE_BUTTON_RIGHT
                            ? selected.mode().previous()
                            : selected.mode().next());
            return true;
        }
        if (ctrl != 0) {
            HudPos.resize(selected, selected.pct() + ctrl * 10);
            return true;
        }
        HudPos.El hit = at(e.x(), e.y());
        if (hit == null) {
            selected = null;
            return false;
        }
        selected = hit;
        if (e.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            HudPos.move(hit, 0, 0, true);
            HudPos.resize(hit, 100);
            return true;
        }
        dragging = hit;
        grabX = e.x();
        grabY = e.y();
        startDx = liveDx = hit.dx();
        startDy = liveDy = hit.dy();
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (dragging == null) return super.mouseDragged(e, dx, dy);
        liveDx = startDx + (int) Math.round(e.x() - grabX);
        liveDy = startDy + (int) Math.round(e.y() - grabY);
        // Keep at least a corner on screen.
        liveDx = Math.max(-dragging.x - dragging.sw() + 16, Math.min(width - dragging.x - 16, liveDx));
        liveDy = Math.max(-dragging.y - dragging.sh() + 16, Math.min(height - dragging.y - 16, liveDy));
        // the element stays whole on screen: its top / left never past 0, its bottom / right inside the screen
        liveDy = PanelsLayout.clampDy(liveDy, dragging.y, dragging.sh(), height);
        liveDx = PanelsLayout.clampDx(liveDx, dragging.x, dragging.sw(), width);
        HudPos.move(dragging, liveDx, liveDy, false);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        HudPos.El hit = at(mx, my);
        if (hit == null) return false;
        HudPos.resize(hit, hit.pct() + (sy > 0 ? 10 : -10));
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (dragging != null) {
            HudPos.move(dragging, liveDx, liveDy, true);
            dragging = null;
            return true;
        }
        return super.mouseReleased(e);
    }

    // ---- size controls under the selected element: [−] 100% [+]

    private static final int CTRL_W = 12, CTRL_H = 11, PCT_W = 30;

    /** Top-left of the selected element's size controls (below its box, or above when it sits at the bottom). */
    private int[] controls(HudPos.El e) {
        int x = e.sx(), y = e.sy() + e.sh() + 3;
        if (y + CTRL_H > height - 2) y = e.sy() - CTRL_H - 11;
        return new int[] {Math.max(2, Math.min(width - (CTRL_W * 2 + PCT_W + 3 + CHAT_W) - 2, x)), y};
    }

    private static final int CHAT_W = 62;

    /** -1 = minus, +1 = plus, 2 = visibility (Always / Only chat / Preview), 0 = none. */
    private int controlAt(double mx, double my) {
        if (selected == null || selected.w <= 0) return 0;
        int[] c = controls(selected);
        if (my < c[1] || my >= c[1] + CTRL_H) return 0;
        if (mx >= c[0] && mx < c[0] + CTRL_W) return -1;
        if (mx >= c[0] + CTRL_W + PCT_W && mx < c[0] + 2 * CTRL_W + PCT_W) return 1;
        int tx = c[0] + 2 * CTRL_W + PCT_W + 3;
        if (mx >= tx && mx < tx + CHAT_W) return 2;
        return 0;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        HudPos.El hover = at(mx, my);
        for (HudPos.El e : HudPos.all()) {
            if (e.w <= 0) continue;
            int x = e.sx(), y = e.sy(), w = e.sw(), h = e.sh();
            if (e == dragging || e == hover || e == selected)
                g.fill(x, y, x + w, y + h, e == dragging ? DRAG_FILL : HOVER_FILL);
            g.outline(x - 1, y - 1, w + 2, h + 2, e == selected ? 0xFFFACC15 : OUTLINE);
            StatPanel.text(
                    g,
                    font,
                    "§b" + e.label() + (e.pct() != 100 ? " §7" + e.pct() + "%" : "")
                            + (e.chatOnly()
                                    ? Lang.get("drtcompanion.hudEditor.chatOnly")
                                    : e.mode().sample() ? Lang.get("drtcompanion.hudEditor.preview") : ""),
                    x,
                    Math.max(0, y - 8),
                    0xFFFFFFFF,
                    true);
        }
        if (selected != null && selected.w > 0) {
            int[] c = controls(selected);
            int hv = controlAt(mx, my);
            button(g, c[0], c[1], "-", hv == -1);
            g.fill(c[0] + CTRL_W, c[1], c[0] + CTRL_W + PCT_W, c[1] + CTRL_H, 0xC0101318);
            String pct = selected.pct() + "%";
            g.text(font, pct, c[0] + CTRL_W + PCT_W / 2 - font.width(pct) / 2, c[1] + 2, 0xFFFFFFFF, false);
            button(g, c[0] + CTRL_W + PCT_W, c[1], "+", hv == 1);
            int tx = c[0] + 2 * CTRL_W + PCT_W + 3;
            HudVisibility vis = selected.mode();
            g.fill(
                    tx,
                    c[1],
                    tx + CHAT_W,
                    c[1] + CTRL_H,
                    hv == 2
                            ? Theme.ACCENT
                            : vis == HudVisibility.CHAT
                                    ? 0xE0A16207
                                    : vis == HudVisibility.PREVIEW ? 0xE07E22CE : 0xE0263040);
            String lbl = vis.label();
            g.text(font, lbl, tx + CHAT_W / 2 - font.width(lbl) / 2, c[1] + 2, 0xFFFFFFFF, false);
        }
        String help = FitText.cut(font, Lang.get("drtcompanion.hudEditor.clickToSelectDrag"), width - 20);
        g.text(font, help, width / 2 - font.width(help) / 2, height / 2 - 24, 0xFFFFFFFF, true);
        String party = FitText.cut(font, Lang.get("drtcompanion.hudEditor.thePartyFramesAre"), width - 20);
        g.text(font, party, width / 2 - font.width(party) / 2, height / 2 - 36, 0xFFB0B8C4, true);
        super.extractRenderState(g, mx, my, pt);
    }

    private void button(GuiGraphicsExtractor g, int x, int y, String s, boolean hover) {
        g.fill(x, y, x + CTRL_W, y + CTRL_H, hover ? Theme.ACCENT : 0xE0263040);
        g.text(font, s, x + CTRL_W / 2 - font.width(s) / 2, y + 2, 0xFFFFFFFF, false);
    }
}
