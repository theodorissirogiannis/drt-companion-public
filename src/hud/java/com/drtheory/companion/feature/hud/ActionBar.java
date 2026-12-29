package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.ui.CoreTokens;
import net.minecraft.client.Minecraft;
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

    public static boolean on() {
        return HudSettings.RESTYLE_HOTBAR.get();
    }

    // ---- bottom layout, bottom → top: slot row, quest row, frame row (HP / EXP + armour left, named elites right).

    /** Top of the slot row (vanilla hotbar top when the action bar is off). */
    static int top(int guiHeight) {
        return on() ? guiHeight - SLOT - 3 : guiHeight - 22;
    }

    /** The slot row's bounds {@code {x, y, w, h}}: the DRT row while the action bar layout is on, vanilla's hotbar otherwise. */
    public static int[] hotbar(int guiWidth, int guiHeight) {
        if (!on()) return new int[] {guiWidth / 2 - 91, guiHeight - 22, 182, 22};
        return new int[] {guiWidth / 2 - rowWidth() / 2, top(guiHeight), rowWidth(), SLOT};
    }

    /** Top of the quest row, right above the 1-9 slots. */
    static int questTop(int guiHeight) {
        return top(guiHeight) - 2 - 20;
    }

    /** Top of the frame row (HP / EXP / hunger frame, named elites, armour column centred on it). */
    static int frameTop(int guiHeight) {
        return questTop(guiHeight) - 8 - UnitFrame.FRAME_H; // a little air above the quest card
    }

    /** How far vanilla's held-item name / action-bar text / air bubbles move up to clear the frame row. */
    public static int vanillaLift(int guiHeight) {
        return (guiHeight - 59) - (frameTop(guiHeight) - 12);
    }

    /** Slots 1–7 in the row (1–5 when 6–7 are detached); 8–9 always sit apart as a vertical pair of bigger slots. */
    static final int BIG = 24;

    static int rowSlots() {
        return HudSettings.DETACH_67.get() ? 5 : 7;
    }

    static int rowWidth() {
        return rowSlots() * SLOT + (rowSlots() - 1) * GAP;
    }

    /** The contribution's id. */
    static final Id ID = Id.of("hud", "action_bar");

    /**
     * The slot row as a fixed full-frame OVERLAY contribution, first of the frame phase (the vanilla hotbar's place): drawn
     * only while the DRT layout replaces the vanilla hotbar.
     */
    static UiContribution contribution() {
        return UiContribution.of(
                        ID,
                        UiSurface.OVERLAY,
                        UiAnchor.fill(),
                        0,
                        () -> HudSettings.RESTYLE_HOTBAR.get()
                                ? new UiNode.Canvas(
                                        "action-bar",
                                        UiNode.Canvas.FRAME,
                                        UiNode.Canvas.FRAME,
                                        (p, w, h, pt) -> render(p))
                                : null)
                .asFixed()
                .underScreens()
                .inPhase(HudPhase.FRAME);
    }

    public static void render(Painter g) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || p.isSpectator()) return;
        Inventory inv = p.getInventory();
        int y = top(g.frameHeight()), x0 = g.frameWidth() / 2 - rowWidth() / 2;
        int sel = inv.getSelectedSlot();
        for (int k = 0; k < rowSlots(); k++) {
            int i = k, x = x0 + k * (SLOT + GAP);
            slot(g, mc, x, y, SLOT, inv.getItem(i), i == sel);
            HudDraw.label(g, "§7" + HudKeys.label(mc.options.keyHotbarSlots[i]), x + 1, y + 1, 0.5F, true);
        }
        ItemStack off = p.getOffhandItem();
        if (!off.isEmpty()) {
            int ox = mc.options.mainHand().get() == HumanoidArm.RIGHT ? x0 - GAP * 2 - SLOT : x0 + rowWidth() + GAP * 2;
            slot(g, mc, ox, y, SLOT, off, false);
        }
    }

    static void slot(Painter g, Minecraft mc, int x, int y, int size, ItemStack st, boolean selected) {
        g.fill(x - 1, y - 1, size + 2, size + 2, selected ? CoreTokens.YELLOW : HudTokens.SLOT_BORDER);
        g.fill(x, y, size, size, HudTokens.PANEL);
        g.fill(x, y, size, 1, HudTokens.SLOT_EDGE);
        if (st.isEmpty()) return;
        // The item is 16 px; bigger slots draw it scaled up, centred.
        float sc = (size - 2) / 16F;
        g.pushPose();
        g.translate(x + 1, y + 1);
        g.scale(sc, sc);
        SlotOverlay.drawSized(g, st, 0, 0, 16);
        g.stack(st, 0, 0);
        ManaTint.artifact(g, st, 0, 0);
        g.itemDecorations(st, 0, 0);
        g.popPose();
    }

    private ActionBar() {}
}
