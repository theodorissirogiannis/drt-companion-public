package com.drtheory.companion.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/** The parts every module panel beside DR's screens draws the same way (Augment, Orbing, Protection, Shopping): the collapsed handle and the collapse button. */
public final class SidePanel {

    /** Whether the pointer is over the collapsed handle at (x, y). */
    public static boolean overHandle(int mx, int my, int x, int y) {
        return mx >= x && mx < x + PanelLayout.HANDLE_W && my >= y && my < y + PanelLayout.HANDLE_H;
    }

    /** The collapsed handle: background (lit on hover), an {@code accent} bar, the arrow text and the module's icon. */
    public static void handle(
            GuiGraphicsExtractor g, Font font, int x, int y, boolean hover, int accent, String arrow, ItemStack icon) {
        g.fill(x, y, x + PanelLayout.HANDLE_W, y + PanelLayout.HANDLE_H, hover ? Theme.ROW : Theme.BG);
        g.fill(x, y, x + 2, y + PanelLayout.HANDLE_H, accent);
        PanelDraw.small(g, font, arrow, x + 9, y + 3, 0.9F);
        g.item(icon, x + 3, y + 15);
    }

    /** The "«" button in the panel header's right corner, and its "collapse" hit area. */
    public static void collapseButton(
            GuiGraphicsExtractor g, Font font, int x, int y, int mx, int my, PanelDraw.Hits hits) {
        PanelDraw.button(g, font, x + PanelDraw.W - PanelDraw.PAD - 12, y + 3, 12, "«", mx, my);
        hits.add(x + PanelDraw.W - PanelDraw.PAD - 12, y + 3, 12, 11, "collapse");
    }

    private SidePanel() {}
}
