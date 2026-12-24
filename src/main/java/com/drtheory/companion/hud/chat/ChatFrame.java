package com.drtheory.companion.hud.chat;

import com.drtheory.companion.platform.GameHooks;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The vanilla chat as a movable, scalable HUD element ({@code chat} in the host's layout); the chat mixin reaches it through {@link GameHooks}. */
public final class ChatFrame implements GameHooks.ChatFrame {

    public static final ChatFrame INSTANCE = new ChatFrame();

    @Override
    public void push(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        ChatPlace.bounds("chat", x, y, w, h);
        ChatPlace.push(g, "chat");
    }

    @Override
    public int mouseX(int mouseX) {
        return (int) Math.round(ChatPlace.unX("chat", mouseX));
    }

    @Override
    public int mouseY(int mouseY) {
        return (int) Math.round(ChatPlace.unY("chat", mouseY));
    }

    @Override
    public void pop(GuiGraphicsExtractor g) {
        ChatPlace.pop(g);
    }

    private ChatFrame() {}
}
