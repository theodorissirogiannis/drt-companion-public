package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.core.chat.ChatLimits;
import com.drtheory.companion.core.config.Settings;
import com.drtheory.companion.core.domain.ChatBox;
import com.drtheory.companion.platform.GameHooks;
import com.drtheory.companion.platform.text.ChatStamps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Movable / resizable vanilla chat (HUD settings → Move HUD → "Chat"). 26.3 draws and hit-tests the chat in one call
 * that gets the mouse position, so the same offset + scale is applied to the drawing (pose) and, inverted, to the
 * mouse — hovering and clicking chat links keeps working where the chat was moved.
 * <p>
 * Also raises vanilla's 100-line limit (the messages in {@code addMessageToQueue} and the wrapped display lines in
 * {@code addMessageToDisplayQueue}) to {@link ChatLimits#KEPT} while the Chats module is on, so the restored history can be
 * scrolled back through.
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {

    private static final String RENDER =
            "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V";

    @Inject(method = RENDER, at = @At("HEAD"))
    private void drt$push(
            GuiGraphicsExtractor g,
            Font font,
            int tick,
            int mx,
            int my,
            ChatComponent.DisplayMode mode,
            boolean b,
            CallbackInfo ci) {
        GameHooks.pushChat(() -> {
            Minecraft mc = Minecraft.getInstance();
            ChatBox.Box box = ChatBox.of(
                    g.guiHeight(),
                    mc.options.chatScale().get(),
                    ChatComponent.getWidth(mc.options.chatWidth().get()),
                    ((ChatComponent) (Object) this).getLinesPerPage(),
                    mc.options.chatLineSpacing().get());
            GameHooks.chatFrame().push(g, box.x(), box.y(), box.w(), box.h());
        });
    }

    @ModifyVariable(method = RENDER, at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private int drt$mouseX(int mx) {
        return GameHooks.chatMouseX(mx);
    }

    @ModifyVariable(method = RENDER, at = @At("HEAD"), ordinal = 2, argsOnly = true)
    private int drt$mouseY(int my) {
        return GameHooks.chatMouseY(my);
    }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void drt$pop(
            GuiGraphicsExtractor g,
            Font font,
            int tick,
            int mx,
            int my,
            ChatComponent.DisplayMode mode,
            boolean b,
            CallbackInfo ci) {
        GameHooks.popChat(g);
    }

    /** Every line the chat takes (system, player, client) gets the time prefix in front; see {@link ChatStamps}. */
    @ModifyVariable(method = "addMessage", at = @At("HEAD"), argsOnly = true)
    private Component drt$stamp(Component message) {
        return GameHooks.call("chatStamp", () -> ChatStamps.stamp(message), () -> message);
    }

    @ModifyConstant(method = "addMessageToQueue", constant = @Constant(intValue = ChatLimits.VANILLA))
    private int drt$messageLimit(int vanilla) {
        return GameHooks.call("chatLimit", () -> ChatLimits.chat(Settings.MODULE_CHATS.get()), () -> vanilla);
    }

    @ModifyConstant(method = "addMessageToDisplayQueue", constant = @Constant(intValue = ChatLimits.VANILLA))
    private int drt$displayLimit(int vanilla) {
        return GameHooks.call("chatLimit", () -> ChatLimits.chat(Settings.MODULE_CHATS.get()), () -> vanilla);
    }
}
