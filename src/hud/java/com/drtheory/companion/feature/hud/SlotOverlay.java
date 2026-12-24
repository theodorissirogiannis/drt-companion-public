package com.drtheory.companion.feature.hud;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.platform.item.SlotGlow;
import net.minecraft.world.item.ItemStack;

/**
 * The tier fill and rarity outline behind the items the HUD draws itself (action bar slots, armour column, weapon
 * icon), under the HUD setting {@code hud.slotOverlay}. The container slot glow is the QoL module's.
 */
public final class SlotOverlay {

    /** The glow for HUD icons of any size, when the HUD setting is on. */
    public static void drawSized(Painter p, ItemStack stack, int x, int y, int size) {
        if (!HudSettings.SLOT_OVERLAY.get()) return;
        SlotGlow.drawSized(p, stack, x, y, size);
    }

    private SlotOverlay() {}
}
