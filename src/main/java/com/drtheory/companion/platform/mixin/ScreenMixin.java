package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.ContainerLook;
import com.drtheory.companion.platform.GameHooks;
import com.drtheory.companion.platform.dialog.DialogCards;
import com.drtheory.companion.platform.dialog.DialogPresets;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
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

    /**
     * A container screen's frame spans the whole of this method: vanilla blits the container texture in
     * {@code extractBackground}, which runs before {@code extractRenderState}.
     */
    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"))
    private void drt$frameStart(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if ((Object) this instanceof AbstractContainerScreen<?>) ContainerLook.begin((Screen) (Object) this);
    }

    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("RETURN"))
    private void drt$frameEnd(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if ((Object) this instanceof AbstractContainerScreen<?>) ContainerLook.end();
    }

    @Inject(
            method = "extractRenderStateWithTooltipAndSubtitles",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements(IIF)V"))
    private void drt$panels(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        GameHooks.dialogSkin((Screen) (Object) this, false, g, mouseX, mouseY, partialTick);
        GameHooks.screenPanels((Screen) (Object) this, g, mouseX, mouseY, partialTick);
    }

    /** A server dialog's backdrop (its framed panel and the moved buttons), drawn before the widgets of the same stratum. */
    @Inject(
            method = "extractRenderStateWithTooltipAndSubtitles",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"))
    private void drt$dialogBackdrop(
            GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        Screen self = (Screen) (Object) this;
        if (self instanceof DialogScreen<?>) {
            DialogPresets.sync(self, b -> ((ScreenInvoker) (Object) this).drt$addRenderableWidget(b));
            DialogPresets.keepZeros(self);
            DialogCards.sync(self, b -> ((ScreenInvoker) (Object) this).drt$addRenderableWidget(b));
        }
        GameHooks.dialogSkin(self, true, g, mouseX, mouseY, partialTick);
    }
}
