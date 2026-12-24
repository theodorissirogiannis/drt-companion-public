package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.core.domain.DrContainerLayout;
import com.drtheory.companion.core.domain.InventoryLayout;
import com.drtheory.companion.platform.ContainerLook;
import com.drtheory.companion.platform.Screens;
import com.drtheory.companion.ui.ContainerTokens;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.GuiPainter;
import com.drtheory.companion.ui.ModText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.Slot;

/**
 * The look of every container with a vanilla background: the mod's panel and edge in place of the vanilla texture, a well under
 * each slot and a line between the container and the player's rows (DR's own frame and grid glyphs are not drawn, see {@link ContainerLook#hideArt}), and for the player inventory the frames round the model and
 * the column of five menu slots. {@link ContainerLook} decides which screens; this only draws.
 */
public final class ContainerSkinDraw implements ContainerLook.Skin {

    /** A slot well is the item box grown by one pixel on every side. */
    private static final int WELL = 18;

    private static final int STEP = 18;

    /** How far the current tab stands above the others. */
    private static final int RAISE = 2;

    @Override
    public void panel(Screen screen, GuiGraphicsExtractor g) {
        GuiPainter p = new GuiPainter(g, Minecraft.getInstance().font);
        int x = Screens.left(screen), y = Screens.top(screen), w = Screens.width(screen), h = Screens.height(screen);
        p.fill(x, y, w, h, CoreTokens.BG);
        p.outline(x, y, w, h, CoreTokens.SLATE_EDGE);
        if (screen instanceof InventoryScreen) {
            int[] m = InventoryLayout.modelFrame();
            p.fill(x + m[0], y + m[1], m[2], m[3], ContainerTokens.WELL);
            p.outline(x + m[0], y + m[1], m[2], m[3], ContainerTokens.WELL_EDGE);
            int[] c = InventoryLayout.columnFrame();
            p.fill(x + c[0], y + c[1], c[2], c[3], CoreTokens.FIELD);
            p.outline(x + c[0], y + c[1], c[2], c[3], CoreTokens.SLATE_EDGE);
            line(p, x, y + InventoryLayout.separatorY(), w);
            return;
        }
        int sep = ContainerLook.playerSectionY(screen);
        if (sep > 0) line(p, x, y + sep, w);
        drLines(p, screen, x, y);
    }

    /** DR's windows: the line under each tab row (open under the raised tab) and the divider between the trade blocks. */
    private static void drLines(GuiPainter p, Screen screen, int x, int y) {
        DrContainerLayout l = ContainerLook.layout();
        if (!l.tabLine()
                || !(screen instanceof AbstractContainerScreen<?> c)
                || c.getMenu().slots.isEmpty()) return;
        Slot first = c.getMenu().slots.get(0);
        int left = x + first.x - 1;
        int width = DrContainerLayout.GRID_COLUMNS * STEP;
        for (int row : l.lineRows()) {
            int rowY = y
                    + first.y
                    + (row >= 2 && l.compactRows() ? row * STEP - DrContainerLayout.COMPACT_SHIFT : row * STEP)
                    + WELL
                    - 1;
            int open = l.lineOpenColumn(row);
            if (open < 0) {
                p.fill(left, rowY, width, 1, CoreTokens.SLATE_EDGE);
            } else {
                int from = left + open * STEP;
                p.fill(left, rowY, from - left, 1, CoreTokens.SLATE_EDGE);
                p.fill(from + STEP, rowY, left + width - from - STEP, 1, CoreTokens.SLATE_EDGE);
            }
        }
        if (l.tradeDivider()) {
            int firstRow = l.compactRows() ? 1 : 2;
            int dx = left + 4 * STEP + STEP / 2;
            p.fill(dx, y + first.y + firstRow * STEP - 1, 1, 4 * STEP, CoreTokens.SLATE_EDGE);
        }
    }

    private static void line(GuiPainter p, int x, int y, int w) {
        p.fill(x + 8, y, w - 16, 1, CoreTokens.SLATE_EDGE);
    }

    @Override
    public void well(GuiGraphicsExtractor g, int x, int y) {
        GuiPainter p = new GuiPainter(g, Minecraft.getInstance().font);
        p.fill(x - 1, y - 1, WELL, WELL, ContainerTokens.WELL);
        p.outline(x - 1, y - 1, WELL, WELL, ContainerTokens.WELL_EDGE);
    }

    @Override
    public void tab(GuiGraphicsExtractor g, int x, int y, boolean current, int rgb, String label) {
        GuiPainter p = new GuiPainter(g, Minecraft.getInstance().font);
        int raise = current ? RAISE : 0;
        int left = x - 1, top = y - 1 - raise;
        int h = WELL + raise + (current ? 1 : 0);
        ColourToken edge = CoreTokens.SLATE_EDGE;
        p.fill(left, top, WELL, h, current ? ContainerTokens.WELL : CoreTokens.FIELD);
        // Edge on three sides: top, left and right; the raised tab is open to the grid below it.
        p.fill(left, top, WELL, 1, edge);
        p.fill(left, top, 1, h, edge);
        p.fill(left + WELL - 1, top, 1, h, edge);
        if (!current) p.fill(left, top + h - 1, WELL, 1, edge);
        if (rgb != 0) {
            int argb = (rgb & 0xFFFFFF) | (0xFF << 24);
            g.fill(left + 1, top + 1, left + WELL - 1, top + 3, argb);
            if (label != null)
                ModText.text(g, Minecraft.getInstance().font, label, left + WELL / 2 - 2, top + 5, argb, false);
        }
    }

    @Override
    public void option(GuiGraphicsExtractor g, int x, int y) {
        GuiPainter p = new GuiPainter(g, Minecraft.getInstance().font);
        p.fill(x - 1, y - 1, WELL, WELL, CoreTokens.CHIP);
        p.outline(x - 1, y - 1, WELL, WELL, CoreTokens.SLATE_EDGE);
    }

    @Override
    public int labelColour() {
        return CoreTokens.TEXT.argb();
    }
}
