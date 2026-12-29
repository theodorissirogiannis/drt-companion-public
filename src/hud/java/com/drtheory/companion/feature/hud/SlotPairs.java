package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.HudPhase;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.id.Id;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

/**
 * Slots 8-9 (and 6-7 when detached) as columns of bigger slots right of the frame row, each its own Move HUD element and an
 * anchored contribution: the first sits on the hotbar's top centre, the second right of it (so it closes up when 6-7 are
 * not detached), and the potion and crossbow trackers right of that.
 */
final class SlotPairs {

    static final Id ID_67 = Id.of("hud", "slots67");
    static final Id ID_89 = Id.of("hud", "slots89");

    /** The canvas border around a pair of slots, and the room 6-7 leave left of 8-9. */
    private static final int BORDER = 1, GAP = 6;

    /** Height of a pair's canvas. */
    static final int COL_H = 2 * ActionBar.BIG + 4;

    /** From the slot row's top up to the frame row's bottom (quest row 20 + 2 + 8 of air). */
    static final int FRAME_GAP = 30;

    static List<UiContribution> contributions() {
        UiAnchor first = new UiAnchor(
                UiAnchor.Edge.TOP_LEFT,
                UnitFrame.FRAME_OFFSET + UnitFrame.FRAME_W + 10 - BORDER,
                -(FRAME_GAP + COL_H + BORDER),
                null,
                new UiAnchor.Relative(VanillaPart.HOTBAR, UiAnchor.Edge.TOP));
        UiAnchor second =
                new UiAnchor(UiAnchor.Edge.TOP_LEFT, 0, 0, null, new UiAnchor.Relative(ID_67, UiAnchor.Edge.TOP_RIGHT));
        return List.of(
                UiContribution.of(ID_67, UiSurface.OVERLAY, first, 30, () -> model(5, true))
                        .visibleWhen(HudSettings.RESTYLE_HOTBAR)
                        .underScreens()
                        .inPhase(HudPhase.FRAME),
                UiContribution.of(ID_89, UiSurface.OVERLAY, second, 31, () -> model(7, false))
                        .visibleWhen(HudSettings.RESTYLE_HOTBAR)
                        .underScreens()
                        .inPhase(HudPhase.FRAME));
    }

    /** An anchor 5 px right of the 8-9 pair's right edge, {@code dy} below its slots' top. */
    static UiAnchor beside(Id pair, int dy) {
        return new UiAnchor(
                UiAnchor.Edge.TOP_LEFT, 5, BORDER + dy, null, new UiAnchor.Relative(pair, UiAnchor.Edge.TOP_RIGHT));
    }

    private static UiNode model(int first, boolean detachedOnly) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        String key = first == 5 ? "slots67" : "slots89";
        if (p == null || p.isSpectator()) return null;
        if (detachedOnly && !HudSettings.DETACH_67.get()) return null;
        // 6-7 keep GAP px free on their right: the room between the two pairs, which 8-9 close up when 6-7 are away.
        int w = ActionBar.BIG + 2 + (detachedOnly ? GAP : 0);
        return new UiNode.Canvas(key, w, COL_H + 2, (g, cw, ch, pt) -> draw(g, mc, p.getInventory(), first));
    }

    /** The pair of slots {@code first}, {@code first + 1} from the painter's origin, one pixel in. */
    private static void draw(Painter g, Minecraft mc, Inventory inv, int first) {
        int sel = inv.getSelectedSlot();
        for (int i = first; i < first + 2; i++) {
            int sy = BORDER + (i - first) * (ActionBar.BIG + 4);
            ActionBar.slot(g, mc, BORDER, sy, ActionBar.BIG, inv.getItem(i), i == sel);
            HudDraw.label(g, "§7" + HudKeys.label(mc.options.keyHotbarSlots[i]), BORDER + 1, sy + 1, 0.55F, true);
        }
    }

    private SlotPairs() {}
}
