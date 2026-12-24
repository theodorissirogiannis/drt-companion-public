package com.drtheory.companion.feature.protection;

import com.drtheory.companion.platform.item.ItemRefusal;
import net.minecraft.world.item.ItemStack;

/**
 * The modules' own check before they start on an item, provided as the {@link ItemRefusal} service: a protected one is
 * refused, and so is every item while the item lock is on (their clicks would be cancelled by the guard mid-run). The
 * player's Protection switch and the case that this service is not there are handled by {@code ItemRefusals}.
 */
public final class ProtectionGate implements ItemRefusal {

    /** The one instance the module provides. */
    public static final ProtectionGate INSTANCE = new ProtectionGate();

    @Override
    public boolean refuses(ItemStack st) {
        return ItemLock.on() || ProtectionStore.isProtected(st);
    }

    /** Why {@link #refuses} says yes, for the module's status line. */
    @Override
    public String reason() {
        return ItemLock.on() ? "§c" + ItemLock.MESSAGE : "§cProtected — unprotect it first";
    }

    private ProtectionGate() {}
}
