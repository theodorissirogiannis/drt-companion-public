package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.GameHooks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Side panels beside a screen, drawn after the screen's content and before the deferred elements (item tooltips), so a
 * tooltip is never under a panel.
 */
@Mixin(Screen.class)
public abstract class ScreenMixin {

    @Inject(
            method = "extractRenderStateWithTooltipAndSubtitles",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements(IIF)V"))
    private void drt$panels(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        GameHooks.screenPanels((Screen) (Object) this, g, mouseX, mouseY, partialTick);
    }
}
