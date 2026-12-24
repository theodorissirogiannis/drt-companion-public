package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.ContainerLook;
import com.mojang.blaze3d.font.GlyphInfo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A glyph whose style carries {@link ContainerLook#HIDDEN_GLYPH} (DR's container frame, see {@link ContainerLook#hideArt}) keeps its
 * advance but draws nothing. The text is prepared after {@code GuiGraphicsExtractor.text} returns, so the marker travels in the
 * style; {@code Font.getGlyph(int, Style)} is what the text builder and the width measure both ask, and the builder takes the advance
 * from {@code info()} and adds a glyph only when {@code createGlyph} returns non-null.
 */
@Mixin(Font.class)
public abstract class FontGlyphMixin {

    @Inject(
            method = "getGlyph(ILnet/minecraft/network/chat/Style;)Lnet/minecraft/client/gui/font/glyphs/BakedGlyph;",
            at = @At("RETURN"),
            cancellable = true)
    private void drt$hideGlyph(int codePoint, Style style, CallbackInfoReturnable<BakedGlyph> cir) {
        if (ContainerLook.HIDDEN_GLYPH.equals(style.getInsertion()))
            cir.setReturnValue(new Invisible(cir.getReturnValue().info()));
    }

    /** A glyph with the original's metrics and no shape. */
    private record Invisible(GlyphInfo info) implements BakedGlyph {
        @Override
        public TextRenderable.Styled createGlyph(
                float x, float y, int colour, int shadow, Style style, float bold, float shadowOffset) {
            return null;
        }
    }
}
