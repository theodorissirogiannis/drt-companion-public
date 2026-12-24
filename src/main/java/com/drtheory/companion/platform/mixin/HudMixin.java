package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.GameHooks;
import com.drtheory.companion.platform.QolPolicy;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla draws the off-hand slot beside hotbar slot 1 whenever the off hand is not empty. DR keeps the crossbow there and
 * the mod has its own crossbow HUD, so while the off hand holds a crossbow (and the setting is on) vanilla sees an empty
 * off hand in {@code extractItemHotbar}: neither the slot sprite nor the item is drawn. Other off-hand items draw as usual.
 * The first sprite {@code extractCrosshair} blits is the crosshair itself (the attack indicator's sprites follow it): the
 * Quality of Life module may draw its target crosshair instead, which leaves the attack indicator alone.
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

    @WrapOperation(
            method = "extractCrosshair",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
                            ordinal = 0))
    private void drt$crosshair(
            GuiGraphicsExtractor g,
            RenderPipeline pipeline,
            Identifier sprite,
            int x,
            int y,
            int w,
            int h,
            Operation<Void> original) {
        if (!QolPolicy.paintCrosshair(g)) original.call(g, pipeline, sprite, x, y, w, h);
    }
}
