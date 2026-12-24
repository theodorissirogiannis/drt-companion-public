package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.ContainerLook;
import com.drtheory.companion.platform.dialog.DialogLook;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Restyled containers: the vanilla container background textures are replaced by the skin's panel, and vanilla's dark label colour
 * by the text colour. Every texture blit ends in {@code innerBlit}, every text draw in the {@code FormattedCharSequence} overload.
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsExtractorMixin {

    @Inject(
            method =
                    "innerBlit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIFFFFI)V",
            at = @At("HEAD"),
            cancellable = true)
    private void drt$restyleBackground(
            RenderPipeline pipeline,
            Identifier texture,
            int x0,
            int y0,
            int x1,
            int y1,
            float u0,
            float u1,
            float v0,
            float v1,
            int colour,
            CallbackInfo ci) {
        if (ContainerLook.replaceTexture((GuiGraphicsExtractor) (Object) this, texture)) ci.cancel();
    }

    @ModifyVariable(
            method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 2)
    private int drt$labelColour(int colour) {
        return ContainerLook.label(colour);
    }

    /** The title and every other text of a restyled screen: DR's frame and grid glyphs are marked hidden (see {@code FontGlyphMixin}). */
    @ModifyVariable(
            method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
            at = @At("HEAD"),
            argsOnly = true)
    private FormattedCharSequence drt$hideArt(FormattedCharSequence text) {
        return ContainerLook.hideArt(text);
    }

    /**
     * A server dialog's button and text field faces ({@code widget/button...}, {@code widget/text_field...}) are the skin's. The
     * six-argument overload (the text field's) calls this one, so this is the one place both pass.
     */
    @Inject(
            method =
                    "blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V",
            at = @At("HEAD"),
            cancellable = true)
    private void drt$dialogButton(
            RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int tint, CallbackInfo ci) {
        if (DialogLook.replaceSprite((GuiGraphicsExtractor) (Object) this, sprite, x, y, w, h)) ci.cancel();
    }
}
