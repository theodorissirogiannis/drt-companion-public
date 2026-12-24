package com.drtheory.companion.feature.qol;

import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.VanillaPart;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.platform.item.DrawnSlot;
import com.drtheory.companion.platform.item.SlotGlow;

/**
 * The slot glow of every container slot (inventory, chests, bank, shops): the slot is filled with the item's tier
 * colour and outlined with its rarity colour, behind the item. Visible with {@code qol.slotGlow}.
 */
final class SlotGlowSlot {

    /** The contribution's id. */
    static final Id ID = Id.of("qol", "slot_glow");

    /** First of the slot contributions (order 10); the protection outline draws after it. */
    static UiContribution contribution() {
        UiAnchor corner = UiAnchor.to(VanillaPart.SCREEN, UiAnchor.Edge.TOP_LEFT, UiAnchor.Edge.TOP_LEFT, -1, -1);
        return UiContribution.slot(
                        ID,
                        10,
                        corner,
                        slot -> new UiNode.Canvas(
                                "slot", 18, 18, (p, w, h, pt) -> SlotGlow.drawSized(p, DrawnSlot.stack(), 1, 1, 16)))
                .visibleWhen(QolSettings.SLOT_GLOW);
    }

    private SlotGlowSlot() {}
}
