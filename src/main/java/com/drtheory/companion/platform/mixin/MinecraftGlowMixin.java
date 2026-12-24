package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.GameHooks;
import com.drtheory.companion.platform.QolPolicy;
import com.drtheory.companion.platform.item.DrItem;
import com.drtheory.companion.platform.item.DrTags;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Spear fishing aid: while you hold a fishing spear (trident, dr:type FISHING_SPEAR) or rod, every fish entity gets
 * the vanilla glowing outline (white — fish have no team colour) so they are easy to see and aim at. Client-side
 * only: nothing is sent to the server.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftGlowMixin {

    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void drt$fishGlow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        GameHooks.run("fishGlow", () -> {
            if (!QolPolicy.fishGlow() || !(entity instanceof AbstractFish)) return;
            Minecraft mc = (Minecraft) (Object) this;
            if (mc.player == null) return;
            String type = DrItem.str(mc.player.getMainHandItem(), DrTags.TYPE);
            if ("FISHING_SPEAR".equals(type) || "FISHING_ROD".equals(type)) cir.setReturnValue(true);
        });
    }
}
