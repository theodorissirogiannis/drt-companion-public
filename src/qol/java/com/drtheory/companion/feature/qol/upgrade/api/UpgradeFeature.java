package com.drtheory.companion.feature.qol.upgrade.api;

import com.drtheory.companion.api.v0.ui.UiContribution;
import com.drtheory.companion.feature.qol.upgrade.UpgradePreview;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The Shift upgrade preview as the rest of qol sees it: the tooltip hook, the gear read from an item and the screen layer. */
public final class UpgradeFeature {

    /** The tooltip of {@code stack}: adds the upgrade preview while Shift is held. */
    public static void onTooltip(ItemStack stack, List<Component> lines, boolean shiftDown) {
        UpgradePreview.onTooltip(stack, lines, shiftDown);
    }

    /** The gear {@code stack} is, from its lore {@code text}; null when it is not upgradable gear. */
    public static UpgradeModel.Gear gear(ItemStack stack, List<String> text) {
        return UpgradePreview.gear(stack, text);
    }

    /** The preview's screen layer. */
    public static UiContribution contribution() {
        return UpgradePreview.contribution();
    }

    private UpgradeFeature() {}
}
