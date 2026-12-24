package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.GameHooks;
import com.drtheory.companion.platform.text.LegacyText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Item tooltips for the DRT / EXP chat sections. Set at the end of ChatScreen.extractRenderState so Screen's
 * extractDeferredElements draws it the same frame (Fabric's afterExtract runs after that and the tooltip was lost). Also the
 * channel tag ("<gl>") at the left of the input: the input box moves right by the tag's width and the tag is drawn there; the typed
 * text is untouched, so nothing extra is sent.
 */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {

    private static final int TAG_X = 4;
    private static final int TAG_GAP = 3;

    @Shadow
    protected EditBox input;

    /** How far the input box is moved right of where vanilla put it. */
    private int drt$shift;

    /** A new input box (first open, resize) is where vanilla put it. */
    @Inject(method = "init", at = @At("TAIL"))
    private void drt$resetShift(CallbackInfo ci) {
        drt$shift = 0;
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void drt$placeInput(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        GameHooks.run("chatInput", () -> {
            if (input == null) return;
            Component tag = LegacyText.of(GameHooks.chatInputTag(input.getValue()));
            int shift =
                    tag.getString().isEmpty() ? 0 : Minecraft.getInstance().font.width(tag) + TAG_GAP;
            if (shift == drt$shift) return;
            input.setX(input.getX() - drt$shift + shift);
            input.setWidth(input.getWidth() + drt$shift - shift);
            drt$shift = shift;
        });
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void drt$feedTooltip(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        GameHooks.chatTooltip(g, Minecraft.getInstance().font, mx, my);
        GameHooks.run("chatInput", () -> {
            if (input == null || drt$shift == 0) return;
            Component tag = LegacyText.of(GameHooks.chatInputTag(input.getValue()));
            int y = input.getY() + (input.getHeight() - 8) / 2;
            g.text(Minecraft.getInstance().font, tag, TAG_X, y, 0xFFFFFFFF, true);
        });
    }
}
