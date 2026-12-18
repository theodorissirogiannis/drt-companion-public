package com.drtheory.companion.platform.item;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The vanilla item behind a DR piece (copper_sword ...) or ore block (deepslate_coal_ore ...), for its icon (a barrier when it names none). */
public final class ItemIcons {

    private static final Map<String, ItemStack> ICONS = new HashMap<>();

    public static ItemStack of(String id) {
        return ICONS.computeIfAbsent(id == null ? "" : id, k -> {
            Identifier rid = Identifier.tryParse(k);
            if (rid == null) return new ItemStack(Items.BARRIER);
            return BuiltInRegistries.ITEM.getOptional(rid).map(ItemStack::new).orElse(new ItemStack(Items.BARRIER));
        });
    }

    private ItemIcons() {}
}
