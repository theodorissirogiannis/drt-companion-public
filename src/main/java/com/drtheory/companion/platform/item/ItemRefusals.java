package com.drtheory.companion.platform.item;

import com.drtheory.companion.api.v0.ServiceRef;
import com.drtheory.companion.core.config.Settings;
import java.util.function.BooleanSupplier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * What the item modules ask before they act on an item: the {@link ItemRefusal} the protection module provides. It fails
 * closed. With the player's Protection switch off nothing is refused. With it on, the provider decides; when the
 * provider is not there because the module is known but did not come up (crashed, not satisfied), every item is refused,
 * so a broken protection never lets an orb or an augment through. When no protection module exists at all (a core-only
 * build) nothing is refused.
 */
public final class ItemRefusals {

    /** Said while the provider is missing. */
    public static final String UNAVAILABLE = "§cProtection is not running — item refused";

    private static @Nullable ServiceRef<ItemRefusal> provider;
    private static BooleanSupplier moduleKnown = () -> false;

    private ItemRefusals() {}

    /** The composition root, once: where the provider is found, and whether a protection module exists (it does not come up on its own). */
    public static synchronized void bind(ServiceRef<ItemRefusal> ref, BooleanSupplier known) {
        provider = ref;
        moduleKnown = known;
    }

    private static @Nullable ItemRefusal provider() {
        ServiceRef<ItemRefusal> p = provider;
        return p == null ? null : p.find();
    }

    /** Whether the modules must not act on {@code st}. */
    public static boolean refuses(ItemStack st) {
        if (!Settings.MODULE_PROTECTION.get()) return false;
        ItemRefusal r = provider();
        return r == null ? moduleKnown.getAsBoolean() : r.refuses(st);
    }

    /** Why {@link #refuses} says yes, for the module's status line. */
    public static String reason() {
        ItemRefusal r = provider();
        return r == null ? UNAVAILABLE : r.reason();
    }
}
