package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.api.v0.ui.UiAnchor;
import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.api.v0.ui.UiSurface;
import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.feature.shopping.prices.api.Prices;
import com.drtheory.companion.platform.Screens;
import com.drtheory.companion.ui.CoreTokens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/**
 * The matching slots of an open player shop, outlined and priced: a display-only frame layer over the container screen (a
 * {@link UiSurface#SCREEN_SIDE} contribution with a {@link UiAnchor#fill()} canvas), drawn above the items.
 */
final class ShopSlotLayer {

    static final Id ID = Id.of("shopping", "slots");
    /** The price on a flagged slot: small enough for "123k" in the 16 px of the slot. */
    private static final float PRICE_SCALE = 0.6F;

    private ShopSlotLayer() {}

    static UiContribution contribution() {
        return UiContribution.of(
                        ID,
                        UiSurface.SCREEN_SIDE,
                        UiAnchor.fill(),
                        1,
                        () -> ShoppingModule.enabled() && ShoppingModule.inShop()
                                ? new UiNode.Canvas(
                                        "shop-slots", UiNode.Canvas.FRAME, UiNode.Canvas.FRAME, (p, w, h, pt) -> {
                                            Screen s =
                                                    Minecraft.getInstance().gui.screen();
                                            if (s != null) draw(p, s);
                                        })
                                : null)
                .onScreens(ShoppingModule::dock);
    }

    /** Outlines the hits of the open shop's visit on {@code s}. */
    static void draw(Painter p, Screen s) {
        ShopVisit v = ShoppingModule.visit();
        if (v == null || !(s instanceof AbstractContainerScreen<?> acs)) return;
        AbstractContainerMenu m = acs.getMenu();
        int left = Screens.left(s), top = Screens.top(s);
        for (ShopHits.Hit h : v.hits()) {
            if (h.slot() >= m.slots.size()) continue;
            Slot sl = m.getSlot(h.slot());
            int sx = left + sl.x - 1, sy = top + sl.y - 1;
            p.fill(sx + 1, sy + 1, 16, 16, ShoppingTokens.GOLD_FILL);
            p.outline(sx, sy, 18, 18, ShoppingTokens.GOLD);
            if (ShopSettings.FLAG_PRICES.get() && h.item().hasPrice()) {
                Component price =
                        Component.literal("§a" + ShopStats.shortGems(h.item().price()));
                int w = (int) Math.ceil(p.width(price) * PRICE_SCALE);
                int[] r = Prices.labelRect(sx, sy, w);
                p.fill(r[0], r[1], r[2], r[3], CoreTokens.SCRIM_75);
                p.pushScale(r[0], r[1], PRICE_SCALE);
                p.text(price, r[0], r[1], CoreTokens.TEXT);
                p.popScale();
            }
        }
    }
}
