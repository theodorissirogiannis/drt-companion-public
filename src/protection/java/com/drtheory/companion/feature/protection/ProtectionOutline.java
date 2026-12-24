package com.drtheory.companion.feature.protection;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.item.DrawnSlot;
import com.drtheory.companion.ui.CoreTokens;
import net.minecraft.world.item.ItemStack;

/** The barrier-red outline and tint of a slot holding a protected item, as a SLOT contribution drawn after the HUD's tier fill. */
final class ProtectionOutline {

    static final Id ID = Id.of("protection", "slot_outline");
    /** After the HUD slot overlay (order 10), so the outline sits on top. */
    static final int ORDER = 20;

    private static final ColourToken RED = CoreTokens.RED_STRONG;
    private static final ColourToken TINT = CoreTokens.RED_STRONG.withAlphaByte(0x30);

    static UiContribution contribution() {
        UiAnchor corner = UiAnchor.to(VanillaPart.SCREEN, UiAnchor.Edge.TOP_LEFT, UiAnchor.Edge.TOP_LEFT, -1, -1);
        return UiContribution.slot(
                ID,
                ORDER,
                corner,
                slot -> new UiNode.Canvas("slot", 18, 18, (p, w, h, pt) -> draw(p, DrawnSlot.stack(), 1, 1)));
    }

    /** The outline around the 16 x 16 slot at {@code (x, y)}; nothing when the module is off or the stack is not protected. */
    static void draw(Painter p, ItemStack st, int x, int y) {
        if (!ProtectionModule.enabled() || st.isEmpty() || !ProtectionStore.isProtected(st)) return;
        p.fill(x - 1, y - 1, 18, 1, RED);
        p.fill(x - 1, y + 16, 18, 1, RED);
        p.fill(x - 1, y, 1, 16, RED);
        p.fill(x + 16, y, 1, 16, RED);
        p.fill(x, y, 16, 16, TINT);
    }

    private ProtectionOutline() {}
}
