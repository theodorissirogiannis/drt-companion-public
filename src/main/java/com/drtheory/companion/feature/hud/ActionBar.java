package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.Settings;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * WoW-style action bar at the bottom of the screen, replacing the vanilla hotbar element
 * (HudElementRegistry.replaceElement(HOTBAR)): 9 lean translucent slots with key numbers and the off-hand (shield) slot
 * to their left (right for left-handed players). Also owns the bottom layout: quest row above the slots, frame row
 * above that.
 */
public final class ActionBar {

    static final int SLOT = 18, GAP = 2;
    private static final int BG = 0x70101318, BORDER = 0x90000000, EDGE = 0x40FFFFFF, SELECTED = 0xFFFACC15;

    public static boolean on() {
        return Settings.RESTYLE_HOTBAR.get();
    }

    // ---- bottom layout, bottom → top: slot row, quest row, frame row (HP / EXP + armour left, named elites right).

    /** Top of the slot row (vanilla hotbar top when the action bar is off). */
    static int top(GuiGraphicsExtractor g) {
        return on() ? g.guiHeight() - SLOT - 3 : g.guiHeight() - 22;
    }

    /** Top of the quest row, right above the 1–9 slots. */
    static int questTop(GuiGraphicsExtractor g) {
        return top(g) - 2 - 20;
    }

    /** Top of the frame row (HP / EXP / hunger frame, named elites, armour column centred on it). */
    static int frameTop(GuiGraphicsExtractor g) {
        return questTop(g) - 8 - EnergyHud.FRAME_H; // a little air above the quest card
    }

    /** How far vanilla's held-item name / action-bar text / air bubbles move up to clear the frame row. */
    public static int vanillaLift(GuiGraphicsExtractor g) {
        return (g.guiHeight() - 59) - (frameTop(g) - 12);
    }

    /** Slots 1–7 in the row (1–5 when 6–7 are detached); 8–9 always sit apart as a vertical pair of bigger slots. */
    static final int BIG = 24;

    static int rowSlots() {
        return Settings.DETACH_67.get() ? 5 : 7;
    }

    static int rowWidth() {
        return rowSlots() * SLOT + (rowSlots() - 1) * GAP;
    }

    public static void render(GuiGraphicsExtractor g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || p.isSpectator()) return;
        Inventory inv = p.getInventory();
        int y = top(g), x0 = g.guiWidth() / 2 - rowWidth() / 2;
        int sel = inv.getSelectedSlot();
        for (int k = 0; k < rowSlots(); k++) {
            int i = k, x = x0 + k * (SLOT + GAP);
            slot(g, mc, x, y, SLOT, inv.getItem(i), i == sel);
            EnergyHud.label(g, mc.font, "§7" + (i + 1), x + 1, y + 1, 0.5F, true);
        }
        ItemStack off = p.getOffhandItem();
        if (!off.isEmpty()) {
            int ox = mc.options.mainHand().get() == HumanoidArm.RIGHT ? x0 - GAP * 2 - SLOT : x0 + rowWidth() + GAP * 2;
            slot(g, mc, ox, y, SLOT, off, false);
        }
        // 8–9 (and 6–7 when detached): columns of bigger slots right of the frame row, each its own Move HUD element.
        int cx = g.guiWidth() / 2, colX = cx + EnergyHud.FRAME_OFFSET + EnergyHud.FRAME_W + 10;
        int colH = 2 * BIG + 4, colY = frameTop(g) + EnergyHud.FRAME_H - colH;
        if (Settings.DETACH_67.get()) {
            pair(g, mc, inv, sel, "slots67", 5, colX, colY);
            colX += BIG + 8;
        }
        pair(g, mc, inv, sel, "slots89", 7, colX, colY);
    }

    /** Screen position just right of slot 8 (top of the 8–9 pair, after its Move HUD offset) — the potion tracker. */
    static int[] slot8(GuiGraphicsExtractor g) {
        int cx = g.guiWidth() / 2,
                colX = cx + EnergyHud.FRAME_OFFSET + EnergyHud.FRAME_W + 10 + (Settings.DETACH_67.get() ? BIG + 8 : 0);
        int colY = frameTop(g) + EnergyHud.FRAME_H - (2 * BIG + 4);
        HudPos.El e = HudPos.get("slots89");
        return new int[] {colX + BIG + 6 + (e != null ? e.dx() : 0), colY + (e != null ? e.dy() : 0)};
    }

    /** Two stacked big slots (first, first + 1) as one movable element. */
    private static void pair(
            GuiGraphicsExtractor g, Minecraft mc, Inventory inv, int sel, String id, int first, int colX, int colY) {
        int colH = 2 * BIG + 4;
        HudPos.push(g, id);
        for (int i = first; i < first + 2; i++) {
            int sy = colY + (i - first) * (BIG + 4);
            slot(g, mc, colX, sy, BIG, inv.getItem(i), i == sel);
            EnergyHud.label(g, mc.font, "§7" + (i + 1), colX + 1, sy + 1, 0.55F, true);
        }
        HudPos.pop(g);
        HudPos.bounds(id, colX - 1, colY - 1, BIG + 2, colH + 2);
    }

    private static void slot(
            GuiGraphicsExtractor g, Minecraft mc, int x, int y, int size, ItemStack st, boolean selected) {
        g.fill(x - 1, y - 1, x + size + 1, y + size + 1, selected ? SELECTED : BORDER);
        g.fill(x, y, x + size, y + size, BG);
        g.fill(x, y, x + size, y + 1, EDGE);
        if (st.isEmpty()) return;
        // The item is 16 px; bigger slots draw it scaled up, centred.
        float sc = (size - 2) / 16F;
        g.pose().pushMatrix();
        g.pose().translate(x + 1, y + 1);
        g.pose().scale(sc, sc);
        SlotOverlay.drawSized(g, st, 0, 0, 16);
        g.item(st, 0, 0);
        g.itemDecorations(mc.font, st, 0, 0);
        g.pose().popMatrix();
    }

    private ActionBar() {}
}
