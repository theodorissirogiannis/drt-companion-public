package com.drtheory.companion.platform.item;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.DataPalettes;
import com.drtheory.companion.api.v0.ui.Painter;
import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.core.domain.SlotBox;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.text.Legacy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Slot glow shared by the QoL module (container slots) and the HUD icons (inventory, chests, bank, shops): the slot is filled with the item's TIER colour (translucent)
 * and outlined with its RARITY colour. Drawn before the item so the item stays on top. Colours are cached per stack.
 */
public final class SlotGlow {

    /** stack → {fill ARGB, outline ARGB}; weak so dropped stacks are forgotten. */
    private static final Map<ItemStack, ColourToken[]> CACHE = new WeakHashMap<>();

    /** The glow at any size: 16 for a container slot, smaller or larger for HUD icons. The caller checks its setting. */
    public static void drawSized(Painter p, ItemStack stack, int x, int y, int size) {
        if (stack == null || stack.isEmpty()) return;
        ColourToken[] c = CACHE.get(stack);
        if (c == null) {
            c = colours(stack);
            CACHE.put(stack, c);
        }
        int s = size;
        if (c[0] != null) p.fill(x, y, s, s, c[0]);
        if (c[1] != null) {
            ColourToken o = c[1];
            p.fill(x - 1, y - 1, s + 2, 1, o);
            p.fill(x - 1, y + s, s + 2, 1, o);
            p.fill(x - 1, y, 1, s, o);
            p.fill(x + s, y, 1, s, o);
        }
    }

    private static ColourToken[] colours(ItemStack stack) {
        int tier = DrItem.num(stack, DrTags.TIER, 0);
        String rarity = DrItem.rarity(stack);
        // Tier fill only for tiered materials / consumables (orbs, ores, scrolls…), not armour and weapons (user) —
        // the rarity outline stays on everything.
        String type = DrItem.str(stack, DrTags.TYPE);
        boolean gear = type != null && ItemKind.of(type) == ItemKind.GEAR;
        if (tier <= 0 && type != null) {
            Tier t = SlotBox.tier(type, lore(stack));
            if (t != Tier.NONE) tier = t.number();
        }
        if (rarity == null && type != null) {
            rarity = SlotBox.rarity(type, Strip.strip(Legacy.of(stack.getHoverName())), lore(stack));
        }
        ColourToken fill =
                tier > 0 && !gear ? DataPalettes.tierFill(Tier.of(tier).number()) : null;
        ColourToken outline = rarity != null ? DataPalettes.rarity(rarity) : null;
        return new ColourToken[] {fill, outline};
    }

    /** The stack's lore lines, clean of § codes. */
    private static List<String> lore(ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) return List.of();
        List<String> out = new ArrayList<>(lore.lines().size());
        for (Component line : lore.lines()) out.add(Strip.strip(Legacy.of(line)));
        return out;
    }

    private SlotGlow() {}
}
