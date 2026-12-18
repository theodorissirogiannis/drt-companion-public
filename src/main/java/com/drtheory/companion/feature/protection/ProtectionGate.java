package com.drtheory.companion.feature.protection;

import com.drtheory.companion.core.config.Settings;
import net.minecraft.world.item.ItemStack;

/**
 * The modules' own check before they start on an item: a protected one is refused, and so is every item while the item lock is on
 * (their clicks would be cancelled by the guard mid-run).
 */
public final class ProtectionGate {

    public static boolean refuses(ItemStack st) {
        return Settings.MODULE_PROTECTION.get() && (ItemLock.on() || ProtectionStore.isProtected(st));
    }

    /** Why {@link #refuses} says no, for the module's status line. */
    public static String reason() {
        return ItemLock.on() ? "§c" + ItemLock.MESSAGE : "§cProtected — unprotect it first";
    }

    private ProtectionGate() {}
}
