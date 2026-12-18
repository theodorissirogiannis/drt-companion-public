package com.drtheory.companion.feature.hud;

import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.core.domain.Rarity;
import com.drtheory.companion.core.domain.SlotBox;
import com.drtheory.companion.core.domain.Tier;
import com.drtheory.companion.core.text.Strip;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import com.drtheory.companion.platform.text.Legacy;
import com.drtheory.companion.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Container slot overlay (inventory, chests, bank, shops): the slot is filled with the item's TIER colour (translucent)
 * and outlined with its RARITY colour. Drawn before the item so the item stays on top. Colours are cached per stack.
 */
public final class SlotOverlay {

    private static final int NONE = 0;
    /** stack → {fill ARGB, outline ARGB}; weak so dropped stacks are forgotten. */
    private static final Map<ItemStack, int[]> CACHE = new WeakHashMap<>();

    public static void draw(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        drawSized(g, stack, x, y, 16);
    }

    /** Same glow for HUD icons of any size (action bar slots, armour durability column). */
    public static void drawSized(GuiGraphicsExtractor g, ItemStack stack, int x, int y, int size) {
        if (!Settings.SLOT_OVERLAY.get() || stack == null || stack.isEmpty()) return;
        int[] c = CACHE.get(stack);
        if (c == null) {
            c = colours(stack);
            CACHE.put(stack, c);
        }
        int s = size;
        if (c[0] != NONE) g.fill(x, y, x + s, y + s, c[0]);
        if (c[1] != NONE) {
            int o = c[1];
            g.fill(x - 1, y - 1, x + s + 1, y, o);
            g.fill(x - 1, y + s, x + s + 1, y + s + 1, o);
            g.fill(x - 1, y, x, y + s, o);
            g.fill(x + s, y, x + s + 1, y + s, o);
        }
    }

    private static int[] colours(ItemStack stack) {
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
        int fill = tier > 0 && !gear ? (0x50 << 24) | (Theme.tierText(Tier.of(tier)) & 0xFFFFFF) : NONE;
        int outline = rarity != null ? 0xFF000000 | (Theme.rarity(Rarity.parse(rarity)) & 0xFFFFFF) : NONE;
        return new int[] {fill, outline};
    }

    /** The stack's lore lines, clean of § codes. */
    private static List<String> lore(ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) return List.of();
        List<String> out = new ArrayList<>(lore.lines().size());
        for (Component line : lore.lines()) out.add(Strip.strip(Legacy.of(line)));
        return out;
    }

    private SlotOverlay() {}
}
