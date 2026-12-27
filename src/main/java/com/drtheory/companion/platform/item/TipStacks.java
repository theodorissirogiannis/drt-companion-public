package com.drtheory.companion.platform.item;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** A display-only stack whose game tooltip is the given name and lore in the given tooltip frame (an item shown on the wiki). */
public final class TipStacks {

    private TipStacks() {}

    /** The stack of {@code iconId} named {@code name} with {@code lore} lines (legacy colour codes) in the tooltip frame {@code style} (null for none). */
    public static ItemStack of(String iconId, String name, List<String> lore, String style) {
        ItemStack st = ItemIcons.of(iconId).copy();
        st.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        List<Component> lines = new ArrayList<>();
        for (String s : lore) lines.add(Component.literal(s));
        st.set(DataComponents.LORE, new ItemLore(lines));
        Identifier frame = style == null ? null : Identifier.tryParse(style);
        if (frame != null) st.set(DataComponents.TOOLTIP_STYLE, frame);
        st.set(DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY);
        return st;
    }
}
