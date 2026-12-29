package com.drtheory.companion.feature.hud.status;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Bakery buff → the food that gives it, from DR's "Food and Potions" vendor (captured 2026-11-28): the first stat of the
 * buff text picks the food; the enchanted version's value (e.g. 30% vs 20%) makes the icon glint.
 *   20% / 30% STR MULTIPLIER (+SHATTER) cooked beef · INT (+CLEAVE) mutton · VIT (+CRUSHING) porkchop · DEX (+EXECUTE) rabbit
 *   +3% / +5% LIFE STEAL beetroot soup · +20% / +30% PASSIVE MOVEMENT SPEED cookie · 40% / 60% HP REGEN golden apple
 *   +3/s / +5/s ENERGY REGEN golden carrot · +6 / +9 PIERCING melon · +3% / +5% vs. MONSTERS mushroom stew
 *   +2% / +3% BLOCK (+DODGE) pumpkin pie · +3% / +5% vs. PLAYERS rabbit stew
 */
final class FoodIcons {

    private static final Object[][] FOODS = {
        {"STR MULTIPLIER", Items.COOKED_BEEF, "30%"}, {"INT MULTIPLIER", Items.COOKED_MUTTON, "30%"},
        {"VIT MULTIPLIER", Items.COOKED_PORKCHOP, "30%"}, {"DEX MULTIPLIER", Items.COOKED_RABBIT, "30%"},
        {"LIFE STEAL", Items.BEETROOT_SOUP, "+5%"}, {"PASSIVE MOVEMENT SPEED", Items.COOKIE, "+30%"},
        {"HP REGEN", Items.GOLDEN_APPLE, "60%"}, {"ENERGY REGEN", Items.GOLDEN_CARROT, "+5/s"},
        {"PIERCING", Items.MELON_SLICE, "+9"}, {"vs. MONSTERS", Items.MUSHROOM_STEW, "+5%"},
        {"BLOCK", Items.PUMPKIN_PIE, "+3%"}, {"vs. PLAYERS", Items.RABBIT_STEW, "+5%"}
    };
    private static final Map<String, ItemStack> CACHE = new HashMap<>();

    /** The food for a buff text ("30% INT MULTIPLIER, +3% CLEAVE"), or bread when it isn't one of DR's foods. */
    static ItemStack of(String buff) {
        return CACHE.computeIfAbsent(buff == null ? "" : buff, b -> {
            String first = b.split(",")[0].trim();
            for (Object[] f : FOODS) {
                if (!first.contains((String) f[0])) continue;
                ItemStack st = new ItemStack((Item) f[1]);
                if (first.startsWith((String) f[2])) st.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                return st;
            }
            return new ItemStack(Items.BREAD);
        });
    }

    private FoodIcons() {}
}
