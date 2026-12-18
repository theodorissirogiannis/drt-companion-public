package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.GameHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla draws the off-hand slot beside hotbar slot 1 whenever the off hand is not empty. DR keeps the crossbow there and
 * the mod has its own crossbow HUD, so while the off hand holds a crossbow (and the setting is on) vanilla sees an empty
 * off hand in {@code extractItemHotbar}: neither the slot sprite nor the item is drawn. Other off-hand items draw as usual.
 */
@Mixin(Hud.class)
public abstract class HudMixin {

    @WrapOperation(
            method = "extractItemHotbar",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/entity/player/Player;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack drt$offhand(Player player, Operation<ItemStack> original) {
        ItemStack off = original.call(player);
        return GameHooks.hidesOffhand(off) ? ItemStack.EMPTY : off;
    }
}
